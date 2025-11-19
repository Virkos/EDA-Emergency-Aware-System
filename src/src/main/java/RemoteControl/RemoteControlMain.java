package RemoteControl;

import java.util.Scanner;

/**
 * Entry point for the Remote Control MQTT CLI application.
 * <p>
 * This class initializes the {@link MqttCustomClient} and runs an interactive
 * command-line loop.
 * </p>
 */
public class RemoteControlMain {

    /**
     * Main execution loop.
     *
     * @param args Command line arguments.
     */
    public static void main(String[] args) {
        MqttCustomClient client = null;
        try {
            client = new MqttCustomClient("RemoteControl");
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
                        // Java 14+ Switch syntax for cleaner logic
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
                                    // Custom: "lights <lightID> <effect> <start> <end> <frequency>"
                                    String lightID = parts[1];
                                    String effect = parts[2];
                                    int start = Integer.parseInt(parts[3]);
                                    int end = Integer.parseInt(parts[4]);
                                    int frequency = Integer.parseInt(parts[5]);
                                    System.out.println("Sending CUSTOM LIGHTS...");
                                    RemoteControl.lightsControl(lightID, effect, start, end, frequency, simpleID, client);

                                } else if (parts.length == 2) {
                                    // Preset: "lights <presetName>"
                                    String preset = parts[1].toLowerCase();
                                    System.out.println("Sending PRESET " + preset);
                                    applyLightPreset(preset, simpleID, client);

                                } else {
                                    // Help
                                    System.out.println("--- Lights Command Usage ---");
                                    System.out.println("  lights <presetName>");
                                    System.out.println("  lights <lightID> <effect> <start> <end> <frequency>");
                                    System.out.println("  Presets: off, steady, police, pulse");
                                }
                            }
                            default -> {
                                System.out.println("--- Unknown Command ---");
                                System.out.println("Examples:");
                                System.out.println("  stop");
                                System.out.println("  speed <velocity>");
                                System.out.println("  lane <vel> <acc> <offset>");
                                System.out.println("  debug <on|off>");
                                System.out.println("  exit");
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
     * Helper method to apply predefined light presets.
     *
     * @param preset       The name of the preset (e.g., "off", "steady", "police", "pulse").
     * @param simpleID     The client's simpleID.
     * @param customClient The MqttCustomClient instance.
     */
    private static void applyLightPreset(String preset, String simpleID, MqttCustomClient customClient) {
        // Classic switch is fine here, or could use enhanced switch for brevity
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
            default -> {
                System.out.println(">>> Unknown preset: " + preset);
                System.out.println(">>> Available presets: off, steady, police, pulse");
            }
        }
    }
}