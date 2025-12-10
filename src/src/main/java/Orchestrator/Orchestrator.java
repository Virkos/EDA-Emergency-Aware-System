package Orchestrator;

import com.fasterxml.jackson.databind.ObjectMapper;
import utils.MqttCustomClient;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;

import java.util.Map;
import java.util.Scanner;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class Orchestrator implements MqttCallback {

    public final String CLIENT_TYPE = "Orchestrator";
    public final String CLIENT_ID = "Manager";

    private final Set<String> discoveredVehicles = ConcurrentHashMap.newKeySet();
    private String currentTarget = null;
    private MqttCustomClient client;

    private final ObjectMapper mapper = new ObjectMapper();

    // Helper Record for Configuration Payloads
    private record ConfigPayload(String type, Object payload) {}

    // Inner record for the specific subscription details
    private record SubscriptionDetails(String topic, boolean subscribe) {}

    public Orchestrator() {
        try {
            this.client = new MqttCustomClient(CLIENT_TYPE, CLIENT_ID);
            this.client.client.setCallback(this);
            this.client.client.subscribe("Anki/Hosts/+/+/E/vehicle/discovered/#", 1);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // --- MQTT CALLBACKS ---
    @Override
    public void disconnected(MqttDisconnectResponse disconnectResponse) {
        System.out.println("Mqtt Disconnected: " + disconnectResponse.getReasonString());
    }

    @Override
    public void mqttErrorOccurred(MqttException exception) {
        System.out.println("Mqtt Error: " + exception.getMessage());
    }

    @Override
    public void messageArrived(String topic, MqttMessage message) throws Exception {
        if (topic.contains("/E/vehicle/discovered/")) {
            String[] parts = topic.split("/");
            if (parts.length > 0) {
                String vehicleId = parts[parts.length - 1];
                if (!discoveredVehicles.contains(vehicleId)) {
                    discoveredVehicles.add(vehicleId);
                    System.out.println(" [!] Discovered Vehicle: " + vehicleId);
                }
            }
        }
    }

    @Override
    public void deliveryComplete(IMqttToken token) {}

    @Override
    public void connectComplete(boolean reconnect, String serverURI) {
        System.out.println("Connected to: " + serverURI);
        try {
            this.client.client.subscribe("Anki/Hosts/+/+/E/vehicle/discovered/#", 1);
        } catch (MqttException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void authPacketArrived(int reasonCode, MqttProperties properties) {}


    // --- 1. DISCOVERY ---
    public void discover() {
        String topic = "Anki/Hosts/U/I";
        String payload = "{\"type\": \"discover\", \"payload\": { \"value\": true }}";
        send(topic, payload);
    }

    // --- 2. CONNECTION ---
    public void connectVehicles(String vehicleID) {
        this.currentTarget = (vehicleID != null && !vehicleID.isBlank()) ? vehicleID : null;
        String topic;
        if (this.currentTarget != null) {
            topic = "Anki/Vehicles/U/" + this.currentTarget + "/I/";
            System.out.println("Connecting to SPECIFIC vehicle: " + this.currentTarget);
        } else {
            topic = "Anki/Vehicles/U/I/";
            System.out.println("Connecting to ALL vehicles (Broadcast)");
        }
        String payload = "{\"type\": \"connect\", \"payload\": { \"value\": true }}";
        send(topic, payload);
    }

    public void disconnectTarget() {
        if (this.currentTarget != null) {
            System.out.println("Disconnecting specific vehicle: " + this.currentTarget);
            String topic = "Anki/Vehicles/U/" + this.currentTarget + "/I/";
            String payload = "{\"type\": \"connect\", \"payload\": { \"value\": false }}";
            send(topic, payload);
        } else {
            System.out.println("Disconnecting ALL vehicles (Broadcast)...");
            String topic = "Anki/Vehicles/U/I/";
            String payload = "{\"type\": \"connect\", \"payload\": { \"value\": false }}";
            send(topic, payload);
        }
    }

    // --- 3. CONFIGURE EMERGENCY SERVICE ---
    public void subscribeEmergencyToRemoteTopic(String groupId) {
        String configTopic = "EmergencyService/U/" + groupId + "/I";
        try {
            // reuse the helper records
            SubscriptionDetails details = new SubscriptionDetails("RemoteControl/U/" + groupId + "/E/vehicles/#", true);
            ConfigPayload config = new ConfigPayload("config", details);

            send(configTopic, mapper.writeValueAsString(config));
            System.out.println("Orchestrator: Wired EmergencyService (" + groupId + ") -> RemoteControl/U/" + groupId);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // --- 4. CONFIGURE VEHICLES ---
    public void subscribeVehicleToEmergencyStopTopic(String vehicleId, String groupId) {
        String vehicleTarget = "Anki/Vehicles/U/" + vehicleId + "/I/";
        sendSubscription(vehicleTarget, "speedSubscription", "EmergencyService/U/" + groupId + "/E/vehicles/speed/");
        sendSubscription(vehicleTarget, "speedSubscription", "EmergencyService/U/" + groupId + "/E/vehicles/panic");
        sendSubscription(vehicleTarget, "laneSubscription", "EmergencyService/U/" + groupId + "/E/vehicles/laneChange/");
        sendSubscription(vehicleTarget, "lightsSubscription", "EmergencyService/U/" + groupId + "/E/vehicles/lights/");
        sendSubscription(vehicleTarget, "lightsSubscription", "EmergencyService/U/" + groupId + "/E/vehicles/lights");
        System.out.println("Orchestrator: Wired Vehicle " + vehicleId + " -> EmergencyService Output (" + groupId + ")");
    }

    // --- 5. CONFIGURE MINE SERVICE ---
    public void configureMineService(String vehicleId1, String vehicleId2) {
        String topic = "MineService/I/";

        try {
            // Create a simple map for the group config
            Map<String, String> groups = Map.of(
                    "Group1", vehicleId1,
                    "Group2", vehicleId2
            );

            // Wrap it
            ConfigPayload message = new ConfigPayload("config", groups);

            // Serialize
            String jsonPayload = mapper.writeValueAsString(message);

            send(topic, jsonPayload);
            System.out.println("Orchestrator: Configured MineService with G1=" + vehicleId1 + ", G2=" + vehicleId2);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // --- HELPERS ---
    private void sendSubscription(String targetTopic, String type, String topicToSubscribe) {
        try {
            SubscriptionDetails details = new SubscriptionDetails(topicToSubscribe, true);

            // Use the 'type' passed in (e.g., "speedSubscription", "lightsSubscription")
            ConfigPayload message = new ConfigPayload(type, details);

            String jsonPayload = mapper.writeValueAsString(message);

            send(targetTopic, jsonPayload);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void send(String topic, String payload) {
        try {
            if (client != null) {
                client.publish(topic, payload, 1, false);
                System.out.println(">>> Sent to " + topic + ": " + payload);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public Set<String> getDiscoveredVehicles() {
        return discoveredVehicles;
    }

    // --- MAIN ENTRY POINT ---
    public static void main(String[] args) {
        Orchestrator orchestrator = new Orchestrator();
        try { Thread.sleep(1000); } catch (InterruptedException e) {}

        Scanner scanner = new Scanner(System.in);

        System.out.println("==========================================");
        System.out.println("      H Y P E R D R I V E   S E T U P     ");
        System.out.println("==========================================");
        System.out.println("Available commands:");
        System.out.println("  1. discover   -> Find Anki hosts");
        System.out.println("  2. connect    -> Connect vehicle(s) (Selection step)");
        System.out.println("  3. deploy     -> Wire Group 1 & 2 + Mine Service");
        System.out.println("  4. exit       -> Quit");
        System.out.print("\nCommand > ");

        while (scanner.hasNextLine()) {
            String line = scanner.nextLine().trim();
            String vehicleID;

            if (line.isEmpty()) {
                System.out.print("Command > ");
                continue;
            }

            switch (line.toLowerCase()) {
                case "discover", "1" -> {
                    orchestrator.discover();
                    try { Thread.sleep(500); } catch (InterruptedException e) {}
                    System.out.println("Known Vehicles: " + orchestrator.getDiscoveredVehicles());
                }
                case "connect", "2" -> {
                    System.out.println("Known Vehicles: " + orchestrator.getDiscoveredVehicles());
                    System.out.print("Enter Vehicle ID (leave blank for Broadcast): ");
                    vehicleID = scanner.nextLine().trim();
                    orchestrator.connectVehicles(vehicleID);
                }
                case "deploy", "3" -> {
                    System.out.println("--- Dual-Group Deployment ---");
                    System.out.println("Known Vehicles: " + orchestrator.getDiscoveredVehicles());

                    // --- STEP 1: Deploy Group 1 ---
                    System.out.print("Enter Vehicle ID for GROUP 1: ");
                    String vId1 = scanner.nextLine().trim();
                    if (vId1.isEmpty()) {
                        System.out.println("Aborted: ID required for Group 1.");
                        break;
                    }
                    String gId1 = "Group1"; // Hardcoded
                    orchestrator.subscribeEmergencyToRemoteTopic(gId1);
                    orchestrator.subscribeVehicleToEmergencyStopTopic(vId1, gId1);
                    System.out.println(">>> Group 1 Deployed.");

                    // --- STEP 2: Deploy Group 2 ---
                    System.out.print("Enter Vehicle ID for GROUP 2: ");
                    String vId2 = scanner.nextLine().trim();
                    if (vId2.isEmpty()) {
                        System.out.println("Aborted: ID required for Group 2.");
                        break;
                    }
                    String gId2 = "Group2"; // Hardcoded
                    orchestrator.subscribeEmergencyToRemoteTopic(gId2);
                    orchestrator.subscribeVehicleToEmergencyStopTopic(vId2, gId2);
                    System.out.println(">>> Group 2 Deployed.");

                    // --- STEP 3: Configure Mine Service ---
                    System.out.println(">>> Configuring Mine Service...");
                    orchestrator.configureMineService(vId1, vId2);
                }
                case "exit", "4" -> {
                    System.out.println("Exiting...");
                    orchestrator.disconnectTarget();
                    try { Thread.sleep(500); } catch (InterruptedException ignored) {}

                    if (orchestrator.client != null) orchestrator.client.shutdown();
                    System.exit(0);
                }
                default -> System.out.println("Unknown command. Try: discover, connect, deploy, exit");
            }
            System.out.print("\nCommand > ");
        }
    }
}