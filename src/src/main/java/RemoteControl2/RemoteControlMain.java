//package RemoteControl;
//
//import Controller.PS5Controller;
//import javafx.application.Application;
//import javafx.application.Platform;
//import javafx.fxml.FXMLLoader;
//import javafx.scene.Scene;
//import javafx.stage.Stage;
//import utils.MqttCustomClient;
//
//import java.util.Scanner;
//
///**
// * Dual-mode Entry point for the Remote Control application.
// * <p>
// * This class serves as the main application launch point, supporting both a
// * JavaFX GUI mode and a Command Line Interface (CLI) mode. It handles MQTT client
// * initialization and application shutdown.
// * </p>
// * <p>
// * Usage:
// * <ul>
// * <li>GUI Mode (Default): Run without arguments.</li>
// * <li>CLI Mode: Run with argument "no-gui".</li>
// * </ul>
// * </p>
// */
//public class RemoteControlMain extends Application {
//
//    // --- JAVA FX ENTRY POINT (GUI MODE) ---
//
//    private MqttCustomClient guiClient;
//
//    /**
//     * The main entry point for the JavaFX GUI application.
//     * <p>
//     * Initializes the MQTT client, starts the {@link PS5Controller}, loads the FXML view,
//     * injects the client into the controller, sets up the stage, and configures keyboard shortcuts.
//     * </p>
//     *
//     * @param stage The primary stage for this application.
//     */
//    @Override
//    public void start(Stage stage) {
//        String groupId = getParameters().getNamed().getOrDefault("group", "Group1");
//        try {
//            // 1. Connect to MQTT
//            guiClient = new MqttCustomClient("RemoteControl-GUI",groupId);
//
//            new PS5Controller(guiClient).start();
//
//            // 2. Load FXML
//            FXMLLoader fxmlLoader = new FXMLLoader(ControllerGUI.class.getResource("/main-view.fxml"));
//            Scene scene = new Scene(fxmlLoader.load());
//
//            // 3. Inject Client into Controller
//            RemoteControlGUI controller = fxmlLoader.getController();
//            controller.setMqttClient(guiClient);
//
//            // 4. Setup Window
//            stage.setTitle("Hyperdrive Remote - " + guiClient.getSimpleID());
//            stage.setScene(scene);
//
//            // 5. Keyboard Shortcuts (Optional but recommended)
//            scene.setOnKeyPressed(event -> {
//                switch (event.getCode()) {
//                    case A, LEFT -> controller.handleLaneLeft();
//                    case D, RIGHT -> controller.handleLaneRight();
//                    case W, UP -> controller.increaseSpeed();
//                    case S, DOWN -> controller.decreaseSpeed();
//                    case ENTER, SPACE, E -> controller.handleUpdateSpeed();
//                }
//            });
//
//            // 6. Handle Clean Shutdown
//            stage.setOnCloseRequest(event -> {
//                System.out.println("Closing GUI...");
//                if (guiClient != null) guiClient.shutdown();
//                Platform.exit();
//                System.exit(0);
//            });
//
//            stage.show();
//
//        } catch (Exception e) {
//            e.printStackTrace();
//            System.err.println("GUI Init Failed: " + e.getMessage());
//            System.exit(1);
//        }
//    }
//
//    // --- MAIN ENTRY POINT (THE SWITCH) ---
//
//    /**
//     * The static main method that serves as the overall application entry point.
//     * <p>
//     * Checks command line arguments to determine whether to launch the JavaFX GUI mode
//     * or the Command Line Interface (CLI) mode.
//     * </p>
//     *
//     * @param args Command line arguments.
//     */
//    public static void main(String[] args) {
//        // Check for "no-gui" argument
//        if (args.length > 0 && args[0].equalsIgnoreCase("no-gui")) {
//            System.out.println(">>> Starting in CLI Mode (No GUI) <<<");
//            runConsoleMode("Group1");
//        } else {
//            System.out.println(">>> Starting in GUI Mode <<<");
//            launch(args);
//        }
//    }
//
//    // --- CLI MODE LOGIC ---
//
//    /**
//     * Executes the Remote Control in a Command Line Interface (CLI) mode.
//     * <p>
//     * Initializes an MQTT client and enters a loop to process text commands (e.g., speed, stop, lane, lights)
//     * from the standard input, translating them into MQTT control messages.
//     * </p>
//     */
//    private static void runConsoleMode(String groupId) {
//        MqttCustomClient client = null;
//        try {
//            client = new MqttCustomClient("RemoteControl-CLI",groupId);
//            var simpleID = client.getSimpleID();
//            System.out.println("Type 'speed 500', 'stop', 'lane 300 0 -20', or 'exit'\n");
//
//            try (Scanner scanner = new Scanner(System.in)) {
//                while (true) {
//                    String line = scanner.nextLine();
//                    if (line == null || line.equalsIgnoreCase("exit")) {
//                        break;
//                    }
//
//                    String[] parts = line.split(" ");
//                    String command = parts[0].toLowerCase();
//
//                    try {
//                        switch (command) {
//                            case "stop" -> {
//                                System.out.println("Sending BROADCAST STOP...");
//                                RemoteControl.setSpeed(0, 2000, simpleID, client);
//                            }
//                            case "debug" -> {
//                                if (parts.length == 2) {
//                                    if (parts[1].equalsIgnoreCase("on")) {
//                                        client.showDebug = true;
//                                        System.out.println(">>> Debug messages ON");
//                                    } else if (parts[1].equalsIgnoreCase("off")) {
//                                        client.showDebug = false;
//                                        System.out.println(">>> Debug messages OFF");
//                                    } else {
//                                        System.out.println("Usage: debug <on|off>");
//                                    }
//                                }
//                            }
//                            case "speed" -> {
//                                if (parts.length == 2) {
//                                    int velocity = Integer.parseInt(parts[1]);
//                                    System.out.println("Sending BROADCAST SPEED " + velocity);
//                                    RemoteControl.setSpeed(velocity, 300, simpleID, client);
//                                }
//                            }
//                            case "lane" -> {
//                                if (parts.length == 4) {
//                                    int vel = Integer.parseInt(parts[1]);
//                                    int acc = Integer.parseInt(parts[2]);
//                                    int offset = Integer.parseInt(parts[3]);
//                                    System.out.println("Sending BROADCAST LANE CHANGE...");
//                                    RemoteControl.laneChange(vel, acc, offset, 0, simpleID, client);
//                                }
//                            }
//                            case "lights" -> {
//                                if (parts.length == 6) {
//                                    String lightID = parts[1];
//                                    String effect = parts[2];
//                                    int start = Integer.parseInt(parts[3]);
//                                    int end = Integer.parseInt(parts[4]);
//                                    int frequency = Integer.parseInt(parts[5]);
//                                    System.out.println("Sending CUSTOM LIGHTS...");
//                                    RemoteControl.lightsControl(lightID, effect, start, end, frequency, simpleID, client);
//
//                                } else if (parts.length == 2) {
//                                    String preset = parts[1].toLowerCase();
//                                    System.out.println("Sending PRESET " + preset);
//                                    applyLightPreset(preset, simpleID, client);
//                                } else {
//                                    System.out.println("--- Lights Command Usage ---");
//                                    System.out.println("  lights <presetName>");
//                                    System.out.println("  lights <lightID> <effect> <start> <end> <frequency>");
//                                }
//                            }
//                            default -> {
//                                System.out.println("--- Unknown Command ---");
//                                System.out.println("Examples: stop, speed <vel>, lane <vel> <acc> <offset>, debug <on|off>, exit");
//                            }
//                        }
//                    } catch (NumberFormatException e) {
//                        System.err.println("Command failed: Invalid number. " + e.getMessage());
//                    } catch (Exception e) {
//                        System.err.println("Command failed: " + e.getMessage());
//                        e.printStackTrace();
//                    }
//                }
//            }
//        } catch (Exception e) {
//            System.err.println("Application failed to start: " + e.getMessage());
//            e.printStackTrace();
//        } finally {
//            if (client != null) {
//                client.shutdown();
//            }
//        }
//    }
//
//    /**
//     * Helper method for CLI mode to apply predefined light configurations.
//     *
//     * @param preset The name of the light preset ("off", "steady", "police", "pulse").
//     * @param simpleID The unique client identifier.
//     * @param customClient The MQTT client instance.
//     */
//    private static void applyLightPreset(String preset, String simpleID, MqttCustomClient customClient) {
//        switch (preset) {
//            case "off" -> {
//                RemoteControl.lightsControl("frontRed", "off", 0, 0, 0, simpleID, customClient);
//                RemoteControl.lightsControl("frontGreen", "off", 0, 0, 0, simpleID, customClient);
//                RemoteControl.lightsControl("tail", "off", 0, 0, 0, simpleID, customClient);
//                RemoteControl.lightsControl("engineRed", "off", 0, 0, 0, simpleID, customClient);
//                RemoteControl.lightsControl("engineGreen", "off", 0, 0, 0, simpleID, customClient);
//                RemoteControl.lightsControl("engineBlue", "off", 0, 0, 0, simpleID, customClient);
//            }
//            case "steady" -> {
//                RemoteControl.lightsControl("tail", "steady", 15, 15, 0, simpleID, customClient);
//                RemoteControl.lightsControl("engineRed", "steady", 15, 15, 0, simpleID, customClient);
//            }
//            case "police" -> {
//                RemoteControl.lightsControl("frontGreen", "off", 0, 0, 0, simpleID, customClient);
//                RemoteControl.lightsControl("tail", "off", 0, 0, 0, simpleID, customClient);
//                RemoteControl.lightsControl("engineRed", "off", 0, 0, 0, simpleID, customClient);
//                RemoteControl.lightsControl("engineGreen", "off", 0, 0, 0, simpleID, customClient);
//                RemoteControl.lightsControl("frontRed", "strobe", 0, 15, 200, simpleID, customClient);
//                RemoteControl.lightsControl("engineBlue", "strobe", 0, 15, 200, simpleID, customClient);
//            }
//            case "pulse" -> RemoteControl.lightsControl("engineGreen", "fade", 0, 15, 100, simpleID, customClient);
//            default -> System.out.println(">>> Unknown preset: " + preset);
//        }
//    }
//}