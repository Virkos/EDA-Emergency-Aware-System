//package RemoteControl;
//
//import net.java.games.input.Component;
//import net.java.games.input.Controller;
//import net.java.games.input.ControllerEnvironment;
//import utils.MqttCustomClient;
//
//
//import java.io.InputStream;
//import java.nio.file.Files;
//import java.nio.file.Path;
//import java.nio.file.StandardCopyOption;
//
///**
// * Service to poll a connected gamepad/joystick for input and translate
// * component data into MQTT vehicle control commands.
// * <p>
// * It uses the JInput library to interface with input devices.
// * </p>
// */
//public class GamepadService {
//
//    // --- 1. NATIVE LIBRARY EXTRACTOR (Fixes UnsatisfiedLinkError) ---
//    static {
//        /**
//         * Static initializer block responsible for extracting the correct JInput native library
//         * based on the operating system.
//         * <p>
//         * This solves the {@code UnsatisfiedLinkError} by ensuring the native library is available
//         * in a temporary directory and setting the correct system property for JInput to find it.
//         * </p>
//         */
//        try {
//            // REMOVED the "jinput.useDefaultPlugin = false" line as it breaks Linux detection!
//
//            String osName = System.getProperty("os.name").toLowerCase();
//            String nativeLibName = null;
//
//            if (osName.contains("win")) {
//                nativeLibName = "jinput-dx8_64.dll";
//            } else if (osName.contains("mac")) {
//                nativeLibName = "libjinput-osx.jnilib";
//            } else if (osName.contains("nux") || osName.contains("nix")) {
//                nativeLibName = "libjinput-linux64.so";
//            }
//
//            if (nativeLibName != null) {
//                Path tempDir = Files.createTempDirectory("jinput-natives");
//                tempDir.toFile().deleteOnExit();
//
//                // Look for the file in the classpath
//                try (InputStream is = PS5Controller.class.getResourceAsStream("/" + nativeLibName)) {
//                    if (is != null) {
//                        Path tempFile = tempDir.resolve(nativeLibName);
//                        Files.copy(is, tempFile, StandardCopyOption.REPLACE_EXISTING);
//                        // Tell JInput where to find it
//                        System.setProperty("net.java.games.input.librarypath", tempDir.toAbsolutePath().toString());
//                        System.out.println(">>> [JInput] Native library extracted to: " + tempFile);
//                    } else {
//                        System.out.println(">>> [JInput] Warning: Could not find " + nativeLibName + " in JAR.");
//                    }
//                }
//            }
//        } catch (Exception e) {
//            e.printStackTrace();
//        }
//    }
//
//    private final MqttCustomClient client;
//    private final String simpleID;
//    private boolean running = true;
//    private int lastSpeed = 0;
//    private boolean laneChangeReady = true;
//
//    /**
//     * Constructs a {@code GamepadService} instance.
//     *
//     * @param client The MQTT client wrapper used for communication.
//     */
//    public GamepadService(MqttCustomClient client) {
//        this.client = client;
//        this.simpleID = client.getSimpleID();
//    }
//
//    /**
//     * Starts the main gamepad polling loop in a new {@link java.lang.Thread#ofVirtual() Virtual Thread}.
//     */
//    public void start() {
//        Thread.ofVirtual().start(this::gamepadLoop);
//    }
//
//    /**
//     * The main loop that continuously polls the controller for input data.
//     * If no controller is found or the client disconnects, the loop terminates.
//     */
//    private void gamepadLoop() {
//        Controller controller = findController();
//        if (controller == null) {
//            System.out.println(">>> [JInput] No Gamepad found. Controller support disabled.");
//            return;
//        }
//
//        System.out.println(">>> [JInput] Gamepad Connected: " + controller.getName());
//
//        while (running && client.client.isConnected()) {
//            if (!controller.poll()) {
//                System.out.println(">>> [JInput] Controller disconnected!");
//                break;
//            }
//            processInput(controller);
//            try { Thread.sleep(20); } catch (InterruptedException e) { break; }
//        }
//    }
//
//    /**
//     * Scans the system environment for connected input devices and attempts to find a suitable controller.
//     * It filters controllers based on type (GAMEPAD, STICK) or name keywords.
//     *
//     * @return The first suitable {@link Controller} found, or {@code null} if none is found.
//     */
//    private Controller findController() {
//        System.out.println("--- DEBUG: SCANNING DEVICES ---");
//        try {
//            Controller[] controllers = ControllerEnvironment.getDefaultEnvironment().getControllers();
//
//            if (controllers.length == 0) {
//                System.out.println(">>> [JInput] Found 0 devices. (Driver issue?)");
//            }
//
//            for (Controller c : controllers) {
//                System.out.println("Found: '" + c.getName() + "' [Type: " + c.getType() + "]");
//
//                // Relaxed Filter: Accept generic gamepads
//                if (c.getType() == Controller.Type.GAMEPAD ||
//                        c.getType() == Controller.Type.STICK ||
//                        c.getName().toLowerCase().contains("sony") ||
//                        c.getName().toLowerCase().contains("wireless") ||
//                        c.getName().toLowerCase().contains("js") ||
//                        (c.getType() == Controller.Type.UNKNOWN && c.getComponents().length > 5)) {
//
//                    System.out.println(">>> MATCH FOUND! Selecting: " + c.getName());
//                    return c;
//                }
//            }
//        } catch (Exception e) {
//            e.printStackTrace();
//        }
//        System.out.println("--- END SCAN ---");
//        return null;
//    }
//
//    /**
//     * Processes the polled input data from the controller's components.
//     * Extracts speed (Y-axis) and steering (RX/Z-axis) input values, and checks for the
//     * emergency stop button (Button.A).
//     *
//     * @param controller The currently polled {@link Controller}.
//     */
//    private void processInput(Controller controller) {
//        String groupID = client.getSimpleID().split("-")[1];
//        String emergencyGUITopic = "EmergencyGUI/U/I/" + groupID + "/E/";
//        String mineCommandTopic = "RemoteControl/U/I/" + simpleID + "/I/DropMine";
//
//        float triggerInput = 0;
//        float steerInput = 0;
//
//        for (Component comp : controller.getComponents()) {
//            if (comp.getIdentifier() == Component.Identifier.Axis.Z || comp.getIdentifier() == Component.Identifier.RX_ACCEL) {
//                triggerInput = comp.getPollData();
//            }
//            if (comp.getPollData() == 1.0f) {
//                if (comp.getIdentifier() == Component.Identifier.Button.Y) {
//                    client.publish(emergencyGUITopic, "true", 1, false);
//                    System.out.println("Triangle (PS5) or B (XBOBX) triggered : Emergency stop signal sent !");
//                }
//                if (comp.getIdentifier() == Component.Identifier.Button.B) {
//                    client.publish(mineCommandTopic, "true", 1, false);
//                    System.out.println("Circle (PS5) or A (XBOX) triggered : Mine was dropped !");
//                }
//            }
//            if (comp.getIdentifier() == Component.Identifier.Axis.RX ||
//                    comp.getIdentifier() == Component.Identifier.Axis.Z) {
//                steerInput = comp.getPollData();
//            }
//            if (comp.getIdentifier() == Component.Identifier.Button.A) {
//                if (comp.getPollData() == 1.0f) {
//                    RemoteControl.setSpeed(0, 2000, simpleID, client);
//                    System.out.println(">>> GAMEPAD: EMERGENCY STOP");
//                }
//            }
//        }
//        handleSpeed(triggerInput);
//        handleLaneChange(steerInput);
//    }
//
//    /**
//     * Translates raw vertical axis input into a vehicle speed command.
//     * Sends a speed command via MQTT only if the change in speed exceeds a threshold (10 mm/s).
//     *
//     * @param input The raw float value from the vertical axis (e.g., -1.0 to 1.0).
//     */
//    private void handleSpeed(float input) {
//        if (Math.abs(input) < 0.1) input = 0;
//        int targetSpeed = (int) (-input * 900);
//        if (Math.abs(targetSpeed - lastSpeed) > 10) {
//            lastSpeed = targetSpeed;
//            RemoteControl.setSpeed(targetSpeed, 900, simpleID, client);
//        }
//    }
//
//    /**
//     * Translates raw horizontal axis input (steering) into a lane change command.
//     * Triggers a left or right lane change command if the input exceeds a high threshold (0.8)
//     * and the {@code laneChangeReady} flag is true, which prevents continuous commands.
//     *
//     * @param input The raw float value from the horizontal axis (e.g., -1.0 to 1.0).
//     */
//    private void handleLaneChange(float input) {
//        if (Math.abs(input) < 0.5) {
//            laneChangeReady = true;
//            return;
//        }
//        if (laneChangeReady) {
//            if (input < -0.8) {
//                System.out.println(">>> Gamepad: Lane Left");
//                RemoteControl.laneChange(300, 300, -15, 0, simpleID, client);
//                laneChangeReady = false;
//            } else if (input > 0.8) {
//                System.out.println(">>> Gamepad: Lane Right");
//                RemoteControl.laneChange(300, 300, 15, 0, simpleID, client);
//                laneChangeReady = false;
//            }
//        }
//    }
//}