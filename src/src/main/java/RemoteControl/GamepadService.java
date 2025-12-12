package RemoteControl;

import net.java.games.input.Component;
import net.java.games.input.Controller;
import net.java.games.input.ControllerEnvironment;
import utils.MqttCustomClient;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Service to poll a connected gamepad/joystick for input and translate
 * component data into MQTT vehicle control commands.
 * <p>
 * It uses the JInput library to interface with input devices.
 * </p>
 */
public class GamepadService {

    static {
        /**
         * Static initializer block responsible for extracting the correct JInput native library
         * based on the operating system.
         * <p>
         * This solves the {@code UnsatisfiedLinkError} by ensuring the native library is available
         * in a temporary directory and setting the correct system property for JInput to find it.
         * </p>
         */
        try {

            String osName        = System.getProperty("os.name").toLowerCase();
            String nativeLibName = null;

            if (osName.contains("win")) {
                nativeLibName = "jinput-dx8_64.dll";
            } else if (osName.contains("mac")) {
                nativeLibName = "libjinput-osx.jnilib";
            } else if (osName.contains("nux") || osName.contains("nix")) {
                nativeLibName = "libjinput-linux64.so";
            }

            if (nativeLibName != null) {
                Path tempDir = Files.createTempDirectory("jinput-natives");
                tempDir.toFile().deleteOnExit();

                // Look for the file in the classpath
                try (InputStream is = GamepadService.class.getResourceAsStream("/" + nativeLibName)) {
                    if (is != null) {
                        Path tempFile = tempDir.resolve(nativeLibName);
                        Files.copy(is, tempFile, StandardCopyOption.REPLACE_EXISTING);
                        // Tell JInput where to find it
                        System.setProperty("net.java.games.input.librarypath", tempDir.toAbsolutePath().toString());
                        System.out.println(">>> [JInput] Native library extracted to: " + tempFile);
                    } else {
                        System.out.println(">>> [JInput] Warning: Could not find " + nativeLibName + " in JAR.");
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private final MqttCustomClient client;
    private final String simpleID;
    private boolean running           = true;
    private int lastSpeed             = 0;
    private boolean laneChangeReady   = true;

    /**
     * Delay in milliseconds between each poll of the gamepad.
     * 20ms corresponds to a polling rate of 50 Hz (50 times per second).
     */
    private static final int POLLING_DELAY_MS = 20;

    /**
     * Maximum speed in mm/s to be applied when the joystick is at 100% (-1.0).
     * <p>
     * Decreasing this value makes acceleration more gradual (less sensitive).
     * For example, 500 mm/s instead of 900 mm/s for better granularity.
     * </p>
     */
    private static final int SPEED_MAX_MMM_PER_S = 500;

    /**
     * Raw input value threshold for the speed axis (Y).
     * Inputs closer to 0 than this value are treated as 0 (Dead Zone).
     * This filters out joystick noise (e.g., if the stick doesn't center perfectly).
     */
    private static final float SPEED_DEAD_ZONE = 0.1f;

    /**
     * Minimum difference in target speed required to send a new MQTT command.
     * This prevents spamming the MQTT broker with tiny speed changes while driving steadily.
     */
    private static final int SPEED_CHANGE_THRESHOLD = 10;

    /**
     * Raw input value threshold below which the lane change system resets its cooldown.
     * If the stick is in this zone, a new lane change command can be triggered.
     */
    private static final float STEER_RESET_THRESHOLD = 0.5f;

    /**
     * Raw input value threshold required to trigger a lane change (left or right).
     * Must be higher than {@code STEER_RESET_THRESHOLD} to ensure a deliberate action.
     */
    private static final float STEER_ACTIVATION_THRESHOLD = 0.8f;

    /**
     * Constructs a {@code GamepadService} instance.
     *
     * @param client The MQTT client wrapper used for communication.
     */
    public GamepadService(MqttCustomClient client) {
        this.client   = client;
        this.simpleID = client.getSimpleID();
    }

    /**
     * Starts the main gamepad polling loop in a new {@link java.lang.Thread#ofVirtual() Virtual Thread}.
     */
    public void start() {
        Thread.ofVirtual().start(this::gamepadLoop);
    }

    /**
     * The main loop that continuously polls the controller for input data.
     * <p>
     * Implements robust logic to handle controller disconnection and attempts a periodic
     * reconnection if the controller is lost while the application is running.
     * Console logging for reconnection attempts is throttled to prevent output flooding.
     * </p>
     */
    private void gamepadLoop() {
        // Initial search: We want to see logs if it fails immediately
        Controller controller = findController(true);

        if (controller == null) {
            System.out.println(">>> [JInput] No Gamepad found. Controller support disabled. Will attempt periodic reconnection.");
        }

        int reconnectMessageCounter = 0;
        final int RECONNECT_MESSAGE_INTERVAL = 20;

        while (running && client.client.isConnected()) {

            // Robustness: Attempt to reconnect if controller is null/disconnected.
            if (controller == null) {
                // Determine if we should print logs this iteration
                boolean shouldLog = (reconnectMessageCounter % RECONNECT_MESSAGE_INTERVAL == 0);

                if (shouldLog) {
                    System.out.println(">>> [JInput] No Gamepad found. Trying again...");
                }
                reconnectMessageCounter++;

                try { Thread.sleep(2000); } catch (InterruptedException e) { break; }

                controller = findController(shouldLog);

                if (controller == null) continue; // Still not found, keep waiting.

                reconnectMessageCounter = 0;
                System.out.println(">>> [JInput] Gamepad Connected: " + controller.getName());
            }

            if (!controller.poll()) {
                System.out.println(">>> [JInput] Controller disconnected! Trying to re-find...");
                controller = null; // Next loop iteration will trigger reconnection logic.
                continue;
            }

            processInput(controller);
            try { Thread.sleep(POLLING_DELAY_MS); } catch (InterruptedException e) { break; } // Use constant for delay
        }
        this.running = false; // Mark service as stopped if loop breaks
    }

    /**
     * Scans the system environment for connected input devices and attempts to find a suitable controller.
     * It filters controllers based on type (GAMEPAD, STICK) or name keywords.
     *
     * @return The first suitable {@link Controller} found, or {@code null} if none is found.
     */
    private Controller findController(boolean debug) {
        if (debug) System.out.println("--- DEBUG: SCANNING DEVICES ---");

        try {
            Controller[] controllers = ControllerEnvironment.getDefaultEnvironment().getControllers();

            if (controllers.length == 0 && debug) {
                System.out.println(">>> [JInput] Found 0 devices. (Driver issue?)");
            }

            for (Controller c : controllers) {
                // Only print if debug is true
                if (debug) System.out.println("Found: '" + c.getName() + "' [Type: " + c.getType() + "]");

                // FIX: The check must happen OUTSIDE the 'if(debug)' block!
                if (c.getType() == Controller.Type.GAMEPAD ||
                        c.getType() == Controller.Type.STICK ||
                        c.getName().toLowerCase().contains("sony") ||
                        c.getName().toLowerCase().contains("wireless") ||
                        c.getName().toLowerCase().contains("js") ||
                        (c.getType() == Controller.Type.UNKNOWN && c.getComponents().length > 5)) {

                    if (debug) System.out.println(">>> MATCH FOUND! Selecting: " + c.getName());
                    return c;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        if (debug) System.out.println("--- END SCAN ---");
        return null;
    }

    /**
     * Processes the polled input data from the controller's components.
     * Extracts speed (Y-axis) and steering (RX/Z-axis) input values, and checks for the
     * emergency stop button (Button.A).
     * <p>
     * **Optimization:** If the emergency stop button is pressed, the method immediately
     * sends the command and returns, skipping the rest of the input processing to minimize latency.
     * </p>
     *
     * @param controller The currently polled {@link Controller}.
     */
    private void processInput(Controller controller) {
        float speedInput = 0;
        float steerInput = 0;

        for (Component comp : controller.getComponents()) {
            if (comp.getIdentifier() == Component.Identifier.Axis.Y) {
                speedInput = comp.getPollData();
            }
            if (comp.getIdentifier() == Component.Identifier.Axis.RX ||
                    comp.getIdentifier() == Component.Identifier.Axis.Z) {
                steerInput = comp.getPollData();
            }
            if (comp.getIdentifier() == Component.Identifier.Button.A) {
                if (comp.getPollData() == 1.0f) {
                    RemoteControl.setSpeed(0, 2000, simpleID, client);
                    System.out.println(">>> GAMEPAD: EMERGENCY STOP");
                    // Optimization: Early exit for critical command
                    return;
                }
            }
        }
        handleSpeed(speedInput);
        handleLaneChange(steerInput);
    }

    /**
     * Translates raw vertical axis input into a vehicle speed command.
     * Sends a speed command via MQTT only if the change in speed exceeds a threshold.
     * Uses {@code SPEED_DEAD_ZONE}, {@code SPEED_MAX_MMM_PER_S}, and {@code SPEED_CHANGE_THRESHOLD}
     * for filtered and progressive control.
     *
     * @param input The raw float value from the vertical axis (e.g., -1.0 to 1.0).
     */
    private void handleSpeed(float input) {
        if (Math.abs(input) < SPEED_DEAD_ZONE) input = 0;
        int targetSpeed = (int) (-input * SPEED_MAX_MMM_PER_S);
        if (Math.abs(targetSpeed - lastSpeed) > SPEED_CHANGE_THRESHOLD) {
            lastSpeed = targetSpeed;
            RemoteControl.setSpeed(targetSpeed, 900, simpleID, client);
        }
    }

    /**
     * Translates raw horizontal axis input (steering) into a lane change command.
     * Triggers a left or right lane change command based on {@code STEER_ACTIVATION_THRESHOLD}
     * and manages the cooldown using {@code laneChangeReady} and {@code STEER_RESET_THRESHOLD}.
     *
     * @param input The raw float value from the horizontal axis (e.g., -1.0 to 1.0).
     */
    private void handleLaneChange(float input) {
        if (Math.abs(input) < STEER_RESET_THRESHOLD) {
            laneChangeReady = true;
            return;
        }
        if (laneChangeReady) {
            if (input < -STEER_ACTIVATION_THRESHOLD) {
                System.out.println(">>> Gamepad: Lane Left");
                RemoteControl.laneChange(300, 300, -15, 0, simpleID, client);
                laneChangeReady = false;
            } else if (input > STEER_ACTIVATION_THRESHOLD) {
                System.out.println(">>> Gamepad: Lane Right");
                RemoteControl.laneChange(300, 300, 15, 0, simpleID, client);
                laneChangeReady = false;
            }
        }
    }
}