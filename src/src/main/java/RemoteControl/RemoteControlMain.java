package RemoteControl;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;
import utils.MqttCustomClient;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;

import java.util.Scanner;

/**
 * Dual-mode Entry point for the Remote Control application.
 * <p>
 * This class serves as the main application launch point, supporting both a
 * JavaFX GUI mode and a Command Line Interface (CLI) mode. It handles MQTT client
 * initialization and application shutdown.
 * </p>
 * <p>
 * Usage:
 * <ul>
 * <li>GUI Mode (Default): Run without arguments.</li>
 * <li>CLI Mode: Run with argument "no-gui".</li>
 * </ul>
 * </p>
 */
public class RemoteControlMain extends Application {

    // --- JAVA FX ENTRY POINT (GUI MODE) ---

    private MqttCustomClient guiClient;

    /**
     * The main entry point for the JavaFX GUI application.
     * <p>
     * Initializes the MQTT client, starts the {@link GamepadService}, loads the FXML view,
     * injects the client into the controller, sets up the stage, and configures keyboard shortcuts.
     * </p>
     *
     * @param stage The primary stage for this application.
     */
    @Override
    public void start(Stage stage) {
        String groupId = getParameters().getNamed().getOrDefault("group", "Group1");

        // 1. Create a simple "Loading" Scene
        Label statusLabel = new Label("Connecting to Broker...");
        statusLabel.setStyle("-fx-font-size: 14px; -fx-text-fill: #333;");

        ProgressIndicator spinner = new ProgressIndicator(); // A nice spinning circle

        VBox loadingRoot = new VBox(20, spinner, statusLabel);
        loadingRoot.setAlignment(Pos.CENTER);
        loadingRoot.setStyle("-fx-background-color: white;"); // Clean look

        Scene loadingScene = new Scene(loadingRoot, 300, 200);

        // 2. Show the window IMMEDIATELY (so the user sees the message)
        stage.setTitle("Hyperdrive Remote - Initializing");
        stage.setScene(loadingScene);
        stage.show();

        // 3. Run the blocking connection in a BACKGROUND thread
        Thread.ofVirtual().start(() -> {
            try {
                // This BLOCKS the background thread, not the UI
                guiClient = new MqttCustomClient("RemoteControl-GUI", groupId);
                new GamepadService(guiClient).start();

                // 4. Connection Successful: Switch to Main View on the UI Thread
                Platform.runLater(() -> {
                    try {
                        launchMainView(stage, guiClient);
                    } catch (Exception e) {
                        e.printStackTrace();
                        statusLabel.setText("Error loading Interface: " + e.getMessage());
                        statusLabel.setStyle("-fx-text-fill: red;");
                    }
                });

            } catch (Exception e) {
                e.printStackTrace();
                // 5. Connection Failed: Show error on the Loading Screen
                Platform.runLater(() -> {
                    spinner.setVisible(false); // Hide spinner
                    statusLabel.setText("Connection Failed:\n" + e.getMessage());
                    statusLabel.setStyle("-fx-text-fill: red; -fx-text-alignment: center;");
                });
            }
        });
    }

    /**
     * Helper method to load the main application once connection is secured.
     * This contains your original Steps 2-6.
     */
    private void launchMainView(Stage stage, MqttCustomClient client) throws Exception {
        // 2. Load FXML
        FXMLLoader fxmlLoader = new FXMLLoader(RemoteControlMain.class.getResource("/main-view.fxml"));
        Scene scene = new Scene(fxmlLoader.load());

        // 3. Inject Client into Controller
        RemoteControlGUI controller = fxmlLoader.getController();
        controller.setMqttClient(client);

        // 4. Setup Main Window
        stage.setTitle("Hyperdrive Remote - " + client.getSimpleID());
        stage.setScene(scene);

        // Resize slightly to fit the new content if needed
        stage.sizeToScene();
        stage.centerOnScreen();

        // 5. Keyboard Shortcuts
        scene.setOnKeyPressed(event -> {
            switch (event.getCode()) {
                case A, LEFT -> controller.handleLaneLeft();
                case D, RIGHT -> controller.handleLaneRight();
                case W, UP -> controller.increaseSpeed();
                case S, DOWN -> controller.decreaseSpeed();
                case ENTER, SPACE, E -> controller.handleUpdateSpeed();
            }
        });

        // 6. Handle Clean Shutdown
        stage.setOnCloseRequest(event -> {
            System.out.println("Closing GUI...");
            if (client != null) client.shutdown();
            Platform.exit();
            System.exit(0);
        });
    }

    // --- MAIN ENTRY POINT (THE SWITCH) ---

    /**
     * The static main method that serves as the overall application entry point.
     * <p>
     * Checks command line arguments to determine whether to launch the JavaFX GUI mode
     * or the Command Line Interface (CLI) mode.
     * </p>
     *
     * @param args Command line arguments.
     */
    public static void main(String[] args) {
        boolean noGui = false;
        String group = "Group1";

        // Manually parse args to decide mode before JavaFX launches
        for (String arg : args) {
            if (arg.equalsIgnoreCase("no-gui")) {
                noGui = true;
            } else if (arg.startsWith("--group=")) {
                group = arg.substring(8);
            }
        }

        if (noGui) {
            System.out.println(">>> Starting in CLI Mode (No GUI) - " + group + " <<<");
            runConsoleMode(group);
        } else {
            System.out.println(">>> Starting in GUI Mode - " + group + " <<<");
            // launch(args) passes the raw args to JavaFX, which handles "--key=val" parsing for start()
            launch(args);
        }
    }

    // --- CLI MODE LOGIC ---

    /**
     * Executes the Remote Control in a Command Line Interface (CLI) mode.
     * <p>
     * Initializes an MQTT client and enters a loop to process text commands (e.g., speed, stop, lane, lights)
     * from the standard input, translating them into MQTT control messages.
     * </p>
     */
    private static void runConsoleMode(String groupId) {
        MqttCustomClient client = null;
        try {
            client = new MqttCustomClient("RemoteControl-CLI", groupId);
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
                                    RemoteControl.applyLightPreset(preset, simpleID, client);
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
}