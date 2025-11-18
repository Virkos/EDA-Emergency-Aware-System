package RemoteControl;

import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        MqttCustomClient client = null;
        try {
            // 1. Create and connect the client.
            client = new MqttCustomClient();

            // Get the non-static client and ID
            var simpleID = client.getSimpleID();

            // 2. Run the interactive command loop HERE
            try (Scanner scanner = new Scanner(System.in)) {
                while (true) {
                    String line = scanner.nextLine();
                    if (line == null || line.equalsIgnoreCase("exit")) {
                        break;
                    }

                    String[] parts = line.split(" ");
                    String command = parts[0].toLowerCase();

                    try {
                        if (command.equals("stop")) {
                            System.out.println("Sending BROADCAST STOP...");
                            // Calls the "all vehicles" speed method
                            RemoteControl.setSpeed(0, 2000, simpleID, client);

                        } else if (command.equals("debug") && parts.length == 2) {
                            if (parts[1].equalsIgnoreCase("on")) {
                                client.showDebug = true;
                                System.out.println(">>> Debug messages ON");
                            } else if (parts[1].equalsIgnoreCase("off")) {
                                client.showDebug = false;
                                System.out.println(">>> Debug messages OFF");
                            } else {
                                System.out.println("Usage: debug <on|off>");
                            }
                            //Speed: "speed <velocity>"
                        } else if (command.equals("speed") && parts.length == 2) {
                            int velocity = Integer.parseInt(parts[1]);
                            System.out.println("Sending BROADCAST SPEED " + velocity);
                            RemoteControl.setSpeed(velocity, 300, simpleID, client);

                            //Lane: "lane <vel> <acc> <offset>"
                        } else if (command.equals("lane") && parts.length == 4) {
                            int vel = Integer.parseInt(parts[1]);
                            int acc = Integer.parseInt(parts[2]);
                            int offset = Integer.parseInt(parts[3]);
                            System.out.println("Sending BROADCAST LANE CHANGE...");
                            RemoteControl.laneChange(vel, acc, offset, 0, simpleID, client);

                            // Custom: "lights <lightID> <effect> <start> <end> <frequency>" (6 parts)
                        } else if (command.equals("lights") && parts.length == 6) {
                            String lightID = parts[1];
                            String effect = parts[2];
                            int start = Integer.parseInt(parts[3]);
                            int end = Integer.parseInt(parts[4]);
                            int frequency = Integer.parseInt(parts[5]);

                            System.out.println("Sending BROADCAST CUSTOM LIGHTS...");
                            RemoteControl.lightsControl(lightID, effect, start, end, frequency, simpleID, client);

                            // Preset: "lights <presetName>" (2 parts)
                        } else if (command.equals("lights") && parts.length == 2) {
                            String preset = parts[1].toLowerCase();
                            System.out.println("Sending BROADCAST PRESET " + preset);
                            applyLightPreset(preset, simpleID, client); // false = broadcast

                        } else if (command.equals("lights")) {
                            // Catch-all for wrong 'lights' arguments
                            System.out.println("--- Lights Command Usage ---");
                            System.out.println("  lights <presetName>");
                            System.out.println("  lights <lightID> <effect> <start> <end> <frequency>");
                            System.out.println("  Presets: off, steady, police, pulse");

                        } else {
                            System.out.println("--- Unknown Command ---");
                            // --- UPDATE THIS HELP TEXT ---
                            System.out.println("Examples:");
                            System.out.println("  stop");
                            System.out.println("  speed <velocity>");
                            System.out.println("  lane <vel> <acc> <offset>");
                            System.out.println("  debug <on|off>");
                            System.out.println("  exit");
                            // -----------------------------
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
            // 3. Cleanly shut down the client
            if (client != null) {
                client.shutdown();
            }
        }
    }
    /**
     * Helper method to apply predefined light presets.
     * This method calls the appropriate RemoteControl.RemoteControl.lightsControl method
     * based on whether it's a specific vehicle or a broadcast.
     * * @param vehicleID      The ID of the vehicle (null for broadcast)
     *
     * @param preset       The name of the preset (e.g., "off", "police")
     * @param simpleID     The client's simpleID
     * @param customClient The RemoteControl.MqttCustomClient
     */
    private static void applyLightPreset(String preset, String simpleID,
                                         MqttCustomClient customClient) throws Exception {

        switch (preset) {
            case "off":
                // Turn all 6 lights off (Intensity 0 to 0)
                    RemoteControl.lightsControl("frontRed", "off", 0, 0, 0, simpleID, customClient);
                    RemoteControl.lightsControl("frontGreen", "off", 0, 0, 0, simpleID, customClient);
                    RemoteControl.lightsControl("tail", "off", 0, 0, 0, simpleID, customClient);
                    RemoteControl.lightsControl("engineRed", "off", 0, 0, 0, simpleID, customClient);
                    RemoteControl.lightsControl("engineGreen", "off", 0, 0, 0, simpleID, customClient);
                    RemoteControl.lightsControl("engineBlue", "off", 0, 0, 0, simpleID, customClient);
                break;

            case "steady":
                // Turn tail and engineRed lights on steady (Intensity 15 to 15)
                    RemoteControl.lightsControl("tail", "steady", 15, 15, 0, simpleID, customClient);
                    RemoteControl.lightsControl("engineRed", "steady", 15, 15, 0, simpleID, customClient);
                break;

            case "police":
                // Flash frontRed and engineBlue. Turn others off.
                    // Turn others off (Intensity 0 to 0)
                    RemoteControl.lightsControl("frontGreen", "off", 0, 0, 0, simpleID, customClient);
                    RemoteControl.lightsControl("tail", "off", 0, 0, 0, simpleID, customClient);
                    RemoteControl.lightsControl("engineRed", "off", 0, 0, 0, simpleID, customClient);
                    RemoteControl.lightsControl("engineGreen", "off", 0, 0, 0, simpleID, customClient);
                    // Set strobes (Intensity 0 to 15 animation)
                    RemoteControl.lightsControl("frontRed", "strobe", 0, 15, 200, simpleID, customClient);
                    RemoteControl.lightsControl("engineBlue", "strobe", 0, 15, 200, simpleID, customClient);
                break;

            case "pulse":
                // Pulse engineGreen (Intensity 0 to 15 animation)
                    RemoteControl.lightsControl("engineGreen", "fade", 0, 15, 100, simpleID, customClient);
                break;

            default:
                System.out.println(">>> Unknown preset: " + preset);
                System.out.println(">>> Available presets: off, steady, police, pulse");
                break;
        }
    }
}