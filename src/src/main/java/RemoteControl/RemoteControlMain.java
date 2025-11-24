package RemoteControl;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;
import utils.MqttCustomClient;

import java.util.Scanner;

/**
 * Dual-mode Entry point for the Remote Control application.
 * <p>
 * Usage:
 * 1. GUI Mode (Default): Run without arguments.
 * 2. CLI Mode: Run with argument "no-gui".
 * </p>
 */
public class RemoteControlMain extends Application {

    // --- JAVA FX ENTRY POINT (GUI MODE) ---

    private MqttCustomClient guiClient;

    @Override
    public void start(Stage stage) {
        try {
            // 1. Connect to MQTT
            guiClient = new MqttCustomClient("RemoteControl-GUI");

            new GamepadService(guiClient).start();

            // 2. Load FXML
            FXMLLoader fxmlLoader = new FXMLLoader(RemoteControlMain.class.getResource("/main-view.fxml"));
            Scene scene = new Scene(fxmlLoader.load());

            // 3. Inject Client into Controller
            RemoteControlGUI controller = fxmlLoader.getController();
            controller.setMqttClient(guiClient);

            // 4. Setup Window
            stage.setTitle("Hyperdrive Remote - " + guiClient.getSimpleID());
            stage.setScene(scene);

            // 5. Keyboard Shortcuts (Optional but recommended)
            scene.setOnKeyPressed(event -> {
                switch (event.getCode()) {
                    case A -> controller.handleLaneLeft();
                    case D -> controller.handleLaneRight();
                    case W, UP -> controller.increaseSpeed();
                    case S, DOWN -> controller.decreaseSpeed();
                    case ENTER, SPACE -> controller.handleUpdateSpeed();
                }
            });

            // 6. Handle Clean Shutdown
            stage.setOnCloseRequest(event -> {
                System.out.println("Closing GUI...");
                if (guiClient != null) guiClient.shutdown();
                Platform.exit();
                System.exit(0);
            });

            stage.show();

        } catch (Exception e) {
            e.printStackTrace();
            System.err.println("GUI Init Failed: " + e.getMessage());
            System.exit(1);
        }
    }

    // --- MAIN ENTRY POINT (THE SWITCH) ---

    public static void main(String[] args) {
        // Check for "no-gui" argument
        if (args.length > 0 && args[0].equalsIgnoreCase("no-gui")) {
            System.out.println(">>> Starting in CLI Mode (No GUI) <<<");
            runConsoleMode();
        } else {
            System.out.println(">>> Starting in GUI Mode <<<");
            launch(args);
        }
    }

    // --- CLI MODE LOGIC (Original Code) ---

    private static void runConsoleMode() {
        MqttCustomClient client = null;
        try {
            client = new MqttCustomClient("RemoteControl-CLI");
            var simpleID = client.getSimpleID();
            System.out.println("Type 'speed 500', 'stop', 'lane 300 0 -20', or 'exit'\n");

            try (Scanner scanner = new Scanner(System.in)) {
                while (true) {
                    String line = scanner.nextLine();
                    if (line == null || line.equalsIgnoreCase("exit")) {
                        break;
                    }

                    String[] parts = line.split(" ");
                    String command = parts[0].toLowerCase();

                    try {
                        switch (command) {
                            case "stop" -> {
                                System.out.println("Sending BROADCAST STOP...");
                                RemoteControl.setSpeed(0, 2000, simpleID, client);
                            }
                            case "debug" -> {
                                if (parts.length == 2) {
                                    if (parts[1].equalsIgnoreCase("on")) {
                                        client.showDebug = true;
                                        System.out.println(">>> Debug messages ON");
                                    } else if (parts[1].equalsIgnoreCase("off")) {
                                        client.showDebug = false;
                                        System.out.println(">>> Debug messages OFF");
                                    } else {
                                        System.out.println("Usage: debug <on|off>");
                                    }
                                }
                            }
                            case "speed" -> {
                                if (parts.length == 2) {
                                    int velocity = Integer.parseInt(parts[1]);
                                    System.out.println("Sending BROADCAST SPEED " + velocity);
                                    RemoteControl.setSpeed(velocity, 300, simpleID, client);
                                }
                            }
                            case "lane" -> {
                                if (parts.length == 4) {
                                    int vel = Integer.parseInt(parts[1]);
                                    int acc = Integer.parseInt(parts[2]);
                                    int offset = Integer.parseInt(parts[3]);
                                    System.out.println("Sending BROADCAST LANE CHANGE...");
                                    RemoteControl.laneChange(vel, acc, offset, 0, simpleID, client);
                                }
                            }
                            case "lights" -> {
                                if (parts.length == 6) {
                                    String lightID = parts[1];
                                    String effect = parts[2];
                                    int start = Integer.parseInt(parts[3]);
                                    int end = Integer.parseInt(parts[4]);
                                    int frequency = Integer.parseInt(parts[5]);
                                    System.out.println("Sending CUSTOM LIGHTS...");
                                    RemoteControl.lightsControl(lightID, effect, start, end, frequency, simpleID, client);

                                } else if (parts.length == 2) {
                                    String preset = parts[1].toLowerCase();
                                    System.out.println("Sending PRESET " + preset);
                                    applyLightPreset(preset, simpleID, client);
                                } else {
                                    System.out.println("--- Lights Command Usage ---");
                                    System.out.println("  lights <presetName>");
                                    System.out.println("  lights <lightID> <effect> <start> <end> <frequency>");
                                }
                            }
                            default -> {
                                System.out.println("--- Unknown Command ---");
                                System.out.println("Examples: stop, speed <vel>, lane <vel> <acc> <offset>, debug <on|off>, exit");
                            }
                        }
                    } catch (NumberFormatException e) {
                        System.err.println("Command failed: Invalid number. " + e.getMessage());
                    } catch (Exception e) {
                        System.err.println("Command failed: " + e.getMessage());
                        e.printStackTrace();
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("Application failed to start: " + e.getMessage());
            e.printStackTrace();
        } finally {
            if (client != null) {
                client.shutdown();
            }
        }
    }

    /**
     * Helper method for CLI light presets
     */
    private static void applyLightPreset(String preset, String simpleID, MqttCustomClient customClient) {
        switch (preset) {
            case "off" -> {
                RemoteControl.lightsControl("frontRed", "off", 0, 0, 0, simpleID, customClient);
                RemoteControl.lightsControl("frontGreen", "off", 0, 0, 0, simpleID, customClient);
                RemoteControl.lightsControl("tail", "off", 0, 0, 0, simpleID, customClient);
                RemoteControl.lightsControl("engineRed", "off", 0, 0, 0, simpleID, customClient);
                RemoteControl.lightsControl("engineGreen", "off", 0, 0, 0, simpleID, customClient);
                RemoteControl.lightsControl("engineBlue", "off", 0, 0, 0, simpleID, customClient);
            }
            case "steady" -> {
                RemoteControl.lightsControl("tail", "steady", 15, 15, 0, simpleID, customClient);
                RemoteControl.lightsControl("engineRed", "steady", 15, 15, 0, simpleID, customClient);
            }
            case "police" -> {
                RemoteControl.lightsControl("frontGreen", "off", 0, 0, 0, simpleID, customClient);
                RemoteControl.lightsControl("tail", "off", 0, 0, 0, simpleID, customClient);
                RemoteControl.lightsControl("engineRed", "off", 0, 0, 0, simpleID, customClient);
                RemoteControl.lightsControl("engineGreen", "off", 0, 0, 0, simpleID, customClient);
                RemoteControl.lightsControl("frontRed", "strobe", 0, 15, 200, simpleID, customClient);
                RemoteControl.lightsControl("engineBlue", "strobe", 0, 15, 200, simpleID, customClient);
            }
            case "pulse" -> RemoteControl.lightsControl("engineGreen", "fade", 0, 15, 100, simpleID, customClient);
            default -> System.out.println(">>> Unknown preset: " + preset);
        }
    }
}