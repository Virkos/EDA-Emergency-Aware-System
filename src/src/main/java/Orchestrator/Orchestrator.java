package Orchestrator;

import utils.MqttCustomClient;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;

import java.util.HashSet;
import java.util.Scanner;
import java.util.Set;

/**
 * The Orchestrator service responsible for managing the connection, discovery,
 * and configuration of vehicles and Emergency Services via MQTT.
 * <p>
 * This class acts as the central manager (Orchestration Pattern). It does not process
 * control data itself but "wires" independent components together by sending configuration
 * commands.
 * </p>
 * <p>
 * <strong>DUISE Topic Compliance:</strong>
 * <ul>
 * <li>Remote Control Output: <code>RemoteControl/U/{GroupId}/E/vehicles/#</code></li>
 * <li>Emergency Service Input (Config): <code>EmergencyService/U/{GroupId}/I</code></li>
 * <li>Emergency Service Output: <code>EmergencyService/U/{GroupId}/E/vehicles/#</code></li>
 * <li>Vehicle Input: <code>Anki/Vehicles/U/{VehicleId}/I</code></li>
 * </ul>
 * </p>
 */
public class Orchestrator implements MqttCallback {

    public final String CLIENT_TYPE = "Orchestrator";
    public final String CLIENT_ID = "Manager";

    private final Set<String> initializedVehicles = new HashSet<>();
    // Track the currently selected target for this session. Null = Broadcast.
    private String currentTarget = null;
    private MqttCustomClient client;

    /**
     * Constructs a new Orchestrator instance.
     * Initializes the MQTT client wrapper and subscribes to the topic for
     * Anki vehicle discovery events.
     */
    public Orchestrator() {
        try {
            // Initialize the MQTT client using the project's wrapper.
            // We provide a unique ID to avoid collisions if multiple managers ran (unlikely but safe).
            this.client = new MqttCustomClient(CLIENT_TYPE, CLIENT_ID);
            this.client.client.setCallback(this);

            // Subscribe to vehicle discovery events
            this.client.client.subscribe("Anki/Hosts/+/+/E/vehicle/discovered/#", 1);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public void disconnected(MqttDisconnectResponse disconnectResponse) {
        System.out.println("Mqtt Disconnected: " + disconnectResponse.getReasonString());
    }

    @Override
    public void mqttErrorOccurred(MqttException exception) {
        System.out.println("Mqtt Error: " + exception.getMessage());
    }

    /**
     * Callback method triggered when a message arrives from the MQTT broker.
     * <p>
     * This method specifically listens for the vehicle discovery event topic
     * and adds the discovered vehicle's ID to the {@code initializedVehicles} set.
     * </p>
     *
     * @param topic   The topic name on which the message was published.
     * @param message The actual message payload.
     * @throws Exception If an error occurs during message processing.
     */
    @Override
    public void messageArrived(String topic, MqttMessage message) throws Exception {
        // Parse vehicle ID from topic: Anki/Hosts/<MAC>/<MODEL>/E/vehicle/discovered/<VEHICLE_ID>
        if (topic.contains("/E/vehicle/discovered/")) {
            String[] parts = topic.split("/");
            if (parts.length > 0) {
                String vehicleId = parts[parts.length - 1];
                if (!initializedVehicles.contains(vehicleId)) {
                    initializedVehicles.add(vehicleId);
                    System.out.println(" [!] Discovered Vehicle: " + vehicleId);
                }
            }
        }
    }

    @Override
    public void deliveryComplete(IMqttToken token) {
        // Not needed for this logic
    }

    /**
     * Callback method triggered when the connection to the broker is fully established or re-established.
     * <p>
     * Re-subscribes to the vehicle discovery topic to ensure continuous monitoring.
     * </p>
     *
     * @param reconnect True if the connection was the result of an automatic reconnect.
     * @param serverURI The URI of the server connected to.
     */
    @Override
    public void connectComplete(boolean reconnect, String serverURI) {
        System.out.println("Connected to: " + serverURI);
        try {
            // Re-subscribe on reconnect
            this.client.client.subscribe("Anki/Hosts/+/+/E/vehicle/discovered/#", 1);
        } catch (MqttException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void authPacketArrived(int reasonCode, MqttProperties properties) {
    }

    // --- 1. DISCOVERY ---
    /**
     * Publishes a message to the `Anki/Hosts/U/I` topic to trigger Anki host discovery.
     */
    public void discover() {
        String topic = "Anki/Hosts/U/I";
        String payload = "{\"type\": \"discover\", \"payload\": { \"value\": true }}";
        send(topic, payload);
    }

    // --- 2. CONNECTION ---
    /**
     * Sends an MQTT command to connect to a specific vehicle or all vehicles (broadcast).
     * Updates the {@code currentTarget} field to track the selected mode.
     *
     * @param vehicleID The ID of the vehicle to connect to. If {@code null} or blank, it connects to all (broadcast).
     */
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

    /**
     * Sends an MQTT command to disconnect the currently targeted vehicle(s).
     * If a specific target is set, it sends a disconnect command to that vehicle;
     * otherwise, it sends a broadcast disconnect to all vehicles.
     */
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
    /**
     * Configures the specific EmergencyService mediator (identified by groupId) to subscribe
     * to remote control traffic from that same group.
     * <p>
     * <strong>Pattern:</strong>
     * Config Topic: <code>EmergencyService/U/{GroupId}/I</code><br>
     * Target Topic: <code>RemoteControl/U/{GroupId}/E/vehicles/#</code>
     * </p>
     * * @param groupId The unique ID of the service group (e.g., "Group1").
     */
    public void subscribeEmergencyToRemoteTopic(String groupId) {
        // Send config to the specific service Intent topic
        String configTopic = "EmergencyService/U/" + groupId + "/I";

        // Tell the service to listen to the Remote Control events for this group
        // Note: We used /U/ in RemoteControl.java, so we match it here.
        String payload = "topic: RemoteControl/U/" + groupId + "/E/vehicles/# subscribe: true";

        send(configTopic, payload);
        System.out.println("Orchestrator: Wired EmergencyService (" + groupId + ") -> RemoteControl/U/" + groupId);
    }

    // --- 4. CONFIGURE VEHICLES ---
    /**
     * Configures the specific vehicle to subscribe to the output topics of the
     * designated EmergencyService group.
     * <p>
     * This redirects all control commands to flow through the EmergencyService mediator.
     * </p>
     * * @param vehicleId The ID of the vehicle to configure.
     * @param groupId   The ID of the service group (e.g., "Group1") that will control this vehicle.
     */
    public void subscribeVehicleToEmergencyStopTopic(String vehicleId, String groupId) {
        // Target the specific vehicle's Intent topic
        String vehicleTarget = "Anki/Vehicles/U/" + vehicleId + "/I/";

        // The Service outputs all commands (normal and panic) to these topics:
        // EmergencyService/U/{groupId}/E/vehicles/...

        // 1. Speed Subscription (Normal + Panic)
        sendSubscription(vehicleTarget, "speedSubscription", "EmergencyService/U/" + groupId + "/E/vehicles/speed/");
        sendSubscription(vehicleTarget, "speedSubscription", "EmergencyService/U/" + groupId + "/E/vehicles/panic");

        // 2. Lane Change Subscription
        sendSubscription(vehicleTarget, "laneSubscription", "EmergencyService/U/" + groupId + "/E/vehicles/laneChange/");

        // 3. Lights Subscription
        sendSubscription(vehicleTarget, "lightsSubscription", "EmergencyService/U/" + groupId + "/E/vehicles/lights/");
        sendSubscription(vehicleTarget, "lightsSubscription", "EmergencyService/U/" + groupId + "/E/vehicles/lights");

        System.out.println("Orchestrator: Wired Vehicle " + vehicleId + " -> EmergencyService Output (" + groupId + ")");
    }

    /**
     * Helper method to format and send a JSON subscription payload to the Anki Gateway.
     *
     * @param topic The target topic for the Anki Gateway.
     * @param type The type of subscription command (e.g., "speedSubscription").
     * @param topicToSubscribe The MQTT topic filter the vehicle should subscribe to.
     */
    private void sendSubscription(String topic, String type, String topicToSubscribe) {
        String payload = String.format(
                "{ \"type\": \"%s\", \"payload\": { \"topic\": \"%s\", \"subscribe\": true } }",
                type, topicToSubscribe
        );
        send(topic, payload);
    }

    /**
     * Helper method to publish a message via the MQTT client.
     *
     * @param topic The destination topic.
     * @param payload The content of the message.
     */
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

    public Set<String> getInitializedVehicles() {
        return initializedVehicles;
    }

    // --- MAIN ENTRY POINT ---
    /**
     * Main entry point for the Orchestrator application (CLI mode).
     * Initializes the Orchestrator, displays a menu of commands, and processes user input
     * to perform discovery, connection, and deployment/wiring tasks.
     *
     * @param args Command line arguments (not used).
     */
    public static void main(String[] args) {
        Orchestrator orchestrator = new Orchestrator();
        // Wait a moment for potential discovery on startup
        try { Thread.sleep(1000); } catch (InterruptedException e) {}

        Scanner scanner = new Scanner(System.in);

        System.out.println("==========================================");
        System.out.println("      H Y P E R D R I V E   S E T U P     ");
        System.out.println("==========================================");
        System.out.println("Available commands:");
        System.out.println("  1. discover   -> Find Anki hosts");
        System.out.println("  2. connect    -> Connect vehicle(s) (Selection step)");
        System.out.println("  3. deploy     -> Wire specific Vehicle to specific Service Group");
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
                    System.out.println("Known Vehicles: " + orchestrator.getInitializedVehicles());
                }
                case "connect", "2" -> {
                    System.out.println("Known Vehicles: " + orchestrator.getInitializedVehicles());
                    System.out.print("Enter Vehicle ID (leave blank for Broadcast): ");
                    vehicleID = scanner.nextLine().trim();
                    orchestrator.connectVehicles(vehicleID);
                }
                case "deploy", "3" -> {
                    System.out.println("--- Deployment Configuration ---");
                    System.out.println("Known Vehicles: " + orchestrator.getInitializedVehicles());

                    System.out.print("Enter Target Vehicle ID: ");
                    String vId = scanner.nextLine().trim();

                    System.out.print("Enter Service Group ID (e.g., Group1): ");
                    String gId = scanner.nextLine().trim();

                    if (!vId.isEmpty() && !gId.isEmpty()) {
                        // 1. Configure the Service to listen to the Remote (Group X)
                        orchestrator.subscribeEmergencyToRemoteTopic(gId);
                        // 2. Configure the Vehicle to listen to the Service (Group X)
                        orchestrator.subscribeVehicleToEmergencyStopTopic(vId, gId);
                    } else {
                        System.out.println("Error: Deployment failed. Vehicle ID and Group ID are required.");
                    }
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