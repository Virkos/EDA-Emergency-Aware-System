package RemoteControl;

import javafx.application.Platform;
import net.java.games.input.Component;
import net.java.games.input.Controller;
import net.java.games.input.ControllerEnvironment;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Service to poll a connected gamepad/joystick for input and translate
 * component data into actions on the RemoteControlGUI.
 */
public class GamepadService {

    static {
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

                try (InputStream is = GamepadService.class.getResourceAsStream("/" + nativeLibName)) {
                    if (is != null) {
                        Path tempFile = tempDir.resolve(nativeLibName);
                        Files.copy(is, tempFile, StandardCopyOption.REPLACE_EXISTING);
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

    private final RemoteControlGUI gui;
    private boolean running           = true;
    private int lastSpeed             = 0;
    private boolean laneChangeReady   = true;
    private float lastPov             = 0.0f;

    private static final int POLLING_DELAY_MS = 20;
    private static final int SPEED_MAX_MMM_PER_S = 500;
    private static final float SPEED_DEAD_ZONE = 0.1f;
    private static final int SPEED_CHANGE_THRESHOLD = 10;

    /**
     * Constructs a {@code GamepadService} instance.
     * @param gui The GUI controller to control.
     */
    public GamepadService(RemoteControlGUI gui) {
        this.gui = gui;
    }

    /**
     * Starts the main gamepad polling loop in a Virtual Thread.
     */
    public void start() {
        Thread.ofVirtual().start(this::gamepadLoop);
    }

    /**
     * Continuously polls the controller.
     * Handles controller disconnection and attempts periodic reconnection.
     */
    private void gamepadLoop() {
        Controller controller = findController(true);

        if (controller == null) {
            System.out.println(">>> [JInput] No Gamepad found. Controller support disabled. Will attempt periodic reconnection.");
        }

        int reconnectMessageCounter = 0;
        final int RECONNECT_MESSAGE_INTERVAL = 20;

        while (running) {
            boolean isConnected = (gui.getClient() != null && gui.getClient().client.isConnected());
            if (!isConnected) {
                try { Thread.sleep(1000); } catch (InterruptedException e) { break; }
                continue;
            }

            if (controller == null) {
                boolean shouldLog = (reconnectMessageCounter % RECONNECT_MESSAGE_INTERVAL == 0);
                if (shouldLog) {
                    System.out.println(">>> [JInput] No Gamepad found. Trying again...");
                }
                reconnectMessageCounter++;

                try { Thread.sleep(2000); } catch (InterruptedException e) { break; }

                controller = findController(shouldLog);
                if (controller == null) continue;

                reconnectMessageCounter = 0;
                System.out.println(">>> [JInput] Gamepad Connected: " + controller.getName());
            }

            if (!controller.poll()) {
                System.out.println(">>> [JInput] Controller disconnected! Trying to re-find...");
                controller = null;
                continue;
            }

            processInput(controller);
            try { Thread.sleep(POLLING_DELAY_MS); } catch (InterruptedException e) { break; }
        }
        this.running = false;
    }

    /**
     * Scans for a suitable controller (Gamepad or Stick).
     * @param debug Whether to print debug information during the scan.
     * @return The found Controller, or null.
     */
    private Controller findController(boolean debug) {
        if (debug) System.out.println("--- DEBUG: SCANNING DEVICES ---");
        try {
            Controller[] controllers = ControllerEnvironment.getDefaultEnvironment().getControllers();
            if (controllers.length == 0 && debug) {
                System.out.println(">>> [JInput] Found 0 devices.");
            }
            for (Controller c : controllers) {
                if (debug) System.out.println("Found: '" + c.getName() + "' [Type: " + c.getType() + "]");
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

    private void processInput(Controller controller) {
        float speedInput = 0;
        float triggerInput = 0;
        boolean btnSteerLeft = false;
        boolean btnSteerRight = false;
        float povInput = 0.0f;

        for (Component comp : controller.getComponents()) {
            Component.Identifier id = comp.getIdentifier();
            float val = comp.getPollData();

            if (id == Component.Identifier.Axis.Y) {
                speedInput = val;
            }

            if (id == Component.Identifier.Axis.Z || id == Component.Identifier.Axis.RZ) {
                if (val > -0.9f) {
                    float normalized = (val + 1.0f) / 2.0f;
                    if (normalized > 0.1f) triggerInput = normalized;
                }
            }

            if (id instanceof Component.Identifier.Button) {
                Component.Identifier.Button btn = (Component.Identifier.Button) id;
                if (btn == Component.Identifier.Button.Y && val == 1.0f) {
                    btnSteerLeft = true;
                }
                if (btn == Component.Identifier.Button.B && val == 1.0f) {
                    btnSteerRight = true;
                }
                if (btn == Component.Identifier.Button.A && val == 1.0f) {
                    Platform.runLater(gui::triggerEmergencyStop);
                    return;
                }
            } else if (id == Component.Identifier.Axis.POV) {
                povInput = val;
            }
        }

        handleSpeed(speedInput, triggerInput);
        handleSteering(btnSteerLeft, btnSteerRight);
        handleLights(povInput);
    }

    private void handleSpeed(float stickInput, float triggerInput) {
        float finalInput;
        if (triggerInput > 0.0f) {
            finalInput = -triggerInput;
        } else {
            if (Math.abs(stickInput) < SPEED_DEAD_ZONE) finalInput = 0;
            else finalInput = stickInput;
        }

        int targetSpeed = (int) (-finalInput * SPEED_MAX_MMM_PER_S);

        if (Math.abs(targetSpeed - lastSpeed) > SPEED_CHANGE_THRESHOLD) {
            lastSpeed = targetSpeed;
            Platform.runLater(() -> gui.setSpeedFromGamepad(targetSpeed));
        }
    }

    private void handleSteering(boolean left, boolean right) {
        if (!left && !right) {
            laneChangeReady = true;
            return;
        }

        if (laneChangeReady) {
            if (left) {
                System.out.println(">>> Gamepad (X): Lane Left");
                Platform.runLater(gui::handleLaneLeft);
                laneChangeReady = false;
            } else if (right) {
                System.out.println(">>> Gamepad (B): Lane Right");
                Platform.runLater(gui::handleLaneRight);
                laneChangeReady = false;
            }
        }
    }

    private void handleLights(float pov) {
        if (Math.abs(pov - lastPov) < 0.001f) return;
        lastPov = pov;

        if (Math.abs(pov - 0.25f) < 0.01f) {
            System.out.println(">>> Gamepad (UP): Lights Steady");
            Platform.runLater(gui::handleLightsSteady);
        } else if (Math.abs(pov - 0.75f) < 0.01f) {
            System.out.println(">>> Gamepad (DOWN): Lights Off");
            Platform.runLater(gui::handleLightsOff);
        } else if (Math.abs(pov - 0.50f) < 0.01f) {
            System.out.println(">>> Gamepad (RIGHT): Lights Pulse");
            Platform.runLater(gui::handleLightsPulse);
        } else if (Math.abs(pov - 1.00f) < 0.01f) {
            System.out.println(">>> Gamepad (LEFT): Lights Police");
            Platform.runLater(gui::handleLightsPolice);
        }
    }
}