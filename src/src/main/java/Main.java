import java.util.Scanner;
import java.util.Set;

public class Main {
    public static void main(String[] args) {
        MqttCustomClient client = null;
        try {
            // 1. Create and connect the client.
            client = new MqttCustomClient();

            // Get the non-static client and ID
            var mqttClient = client.getClient();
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
                        } else if (command.equals("discover") && parts.length == 2) {
                            if (parts[1].equalsIgnoreCase("on") || parts[1].equalsIgnoreCase("start")) {
                                client.startDiscovery();
                            } else if (parts[1].equalsIgnoreCase("off") || parts[1].equalsIgnoreCase("stop")) {
                                client.stopDiscovery();
                            } else {
                                System.out.println("Usage: discover <on|off>");
                            }

                            // Handle 'connect specific <vehicleID>' (3 parts)
                        } else if (command.equals("connect") && parts.length == 3) {
                            if (parts[1].equalsIgnoreCase("specific")) {
                                String vehicleID = parts[2];
                                client.setConnectionMode(2, vehicleID); // 2 = SPECIFIC
                                System.out.println(">>> Set to connect specifically to: " + vehicleID);
                            } else {
                                // Unknown 3-part 'connect' command
                                System.out.println("Usage: connect specific <vehicleID>");
                            }

                            // Handle 'connect auto' and 'connect off' (2 parts)
                        } else if (command.equals("connect") && parts.length == 2) {
                            String mode = parts[1];
                            if (mode.equalsIgnoreCase("auto")) {
                                client.setConnectionMode(1); // 1 = ALL
                                System.out.println(">>> Vehicle auto-connect ON");
                                System.out.println(">>> (Make sure discovery is on: 'discover on')");
                            } else if (mode.equalsIgnoreCase("off")) {
                                client.setConnectionMode(0); // 0 = NONE
                                System.out.println(">>> Vehicle auto-connect OFF");
                            } else {
                                // Unknown 2-part 'connect' command
                                System.out.println("Usage: connect <auto|off> or connect specific <vehicleID>");
                            }

                        } else if (command.equals("connect")) {
                            // Catch 'connect' with wrong number of arguments
                            System.out.println("Usage: connect <auto|off> or connect specific <vehicleID>");

                        } else if (command.equals("disconnect") && parts.length == 2) {
                            String vehicleID = parts[1];
                            System.out.println("Sending DISCONNECT to " + vehicleID);
                            RemoteControl.disconnectVehicle(client, vehicleID);

                        } else if (command.equals("disconnect") && parts.length == 1) {
                            System.out.println("Sending DISCONNECT to ALL vehicles...");
                            RemoteControl.disconnectAllVehicles(client);

                        } else if (command.equals("ls")) {
                            Set<String> vehicles = client.getInitializedVehicles();
                            if (vehicles.isEmpty()) {
                                System.out.println(">>> No connected vehicles found.");
                            } else {
                                System.out.println("--- Connected Vehicles ---");
                                for (String vehicleId : vehicles) {
                                    System.out.println("  - " + vehicleId);
                                }
                                System.out.println("--------------------------");
                            }

                            // Specific Speed: "speed <vehicleID> <velocity>"
                        } else if (command.equals("speed") && parts.length == 3) {
                            String vehicleID = parts[1];
                            int velocity = Integer.parseInt(parts[2]);
                            System.out.println("Sending SPEED " + velocity + " to " + vehicleID);
                            RemoteControl.setSpeed(vehicleID, velocity, 300, simpleID, mqttClient);

                            // Broadcast Speed: "speed <velocity>"
                        } else if (command.equals("speed") && parts.length == 2) {
                            int velocity = Integer.parseInt(parts[1]);
                            System.out.println("Sending BROADCAST SPEED " + velocity);
                            RemoteControl.setSpeed(velocity, 300, simpleID, client);

                            // Specific Lane: "lane <vehicleID> <vel> <acc> <offset>"
                        } else if (command.equals("lane") && parts.length == 5) {
                            String vehicleID = parts[1];
                            int vel = Integer.parseInt(parts[2]);
                            int acc = Integer.parseInt(parts[3]);
                            int offset = Integer.parseInt(parts[4]);
                            System.out.println("Sending LANE CHANGE to " + vehicleID);
                            RemoteControl.laneChange(vehicleID, vel, acc, offset, 0, simpleID, mqttClient);

                            // Broadcast Lane: "lane <vel> <acc> <offset>"
                        } else if (command.equals("lane") && parts.length == 4) {
                            int vel = Integer.parseInt(parts[1]);
                            int acc = Integer.parseInt(parts[2]);
                            int offset = Integer.parseInt(parts[3]);
                            System.out.println("Sending BROADCAST LANE CHANGE...");
                            RemoteControl.laneChange(vel, acc, offset, 0, simpleID, client);

                        } else {
                            System.out.println("--- Unknown Command ---");
                            // --- UPDATE THIS HELP TEXT ---
                            System.out.println("Examples:");
                            System.out.println("  stop");
                            System.out.println("  speed <velocity>");
                            System.out.println("  speed <vehicleID> <velocity>");
                            System.out.println("  lane <vel> <acc> <offset>");
                            System.out.println("  lane <vehicleID> <vel> <acc> <offset>");
                            System.out.println("  debug <on|off>");
                            System.out.println("  discover <on|off>");
                            System.out.println("  ls");
                            System.out.println("  disconnect");
                            System.out.println("  disconnect <vehicleID>");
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
}