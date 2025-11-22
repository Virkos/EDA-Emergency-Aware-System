package Orchestrator;

import RemoteControl.MqttCustomClient;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;

import java.util.HashSet;
import java.util.Scanner;
import java.util.Set;

public class Orchestrator implements MqttCallback {

    public final String CLIENT_ID = "Orchestrator";
    private final Set<String> initializedVehicles = new HashSet<>();
    private MqttCustomClient client;

    public Orchestrator() {
        try {
            // Initialize the MQTT client using the project's wrapper
            this.client = new MqttCustomClient(CLIENT_ID);
            this.client.client.setCallback(this);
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
    public void discover() {
        String topic = "Anki/Hosts/U/I";
        String payload = "{\"type\": \"discover\", \"payload\": { \"value\": true }}";
        send(topic, payload);
    }

    // --- 2. CONNECTION ---
    public void connectVehicles() {
        // Connect all vehicles
        String topic = "Anki/Vehicles/U/I/";
        String payload = "{\"type\": \"connect\", \"payload\": { \"value\": true }}";
        send(topic, payload);
    }

    // --- 3. CONFIGURE EMERGENCY SERVICE ---
    // Sub to RemoteControl/# so that it mediates all traffic
    public void subscribeEmergencyToRemoteTopic() {
        // The EmergencyService listens on "EmergencyService/U/I" for configuration.
        // We tell it to listen to ALL RemoteControl traffic targeting vehicles.
        // Note: EmergencyService expects simple text "key: value" format, not JSON.

        String configTopic = "EmergencyService/U/I";
        // Wildcard subscription to 'GroupD' remote control events
        String payload = "topic: RemoteControl/GroupD/E/vehicles/# subscribe: true";

        send(configTopic, payload);
        System.out.println("Orchestrator: Wired EmergencyService -> RemoteControl/GroupD");
    }

    // --- 4. CONFIGURE VEHICLES ---
    public void subscribeVehicleToEmergencyStopTopic(String vehicleID) {
        // We tell ALL vehicles to listen to the output of the EmergencyService.
        // The EmergencyService relays messages to: EmergencyService/RemoteControl/...
        // The Panic Button publishes to: EmergencyService/PanicButton/...

        String vehicleTarget = "Anki/Vehicles/U/I/"; // Broadcast to all vehicles
        if(vehicleID != null || !vehicleID.isEmpty()) {
            vehicleTarget = "Anki/Vehicles/U/"+ vehicleID + "/" + "I/";
        }

        // 1. Speed Subscription (Normal + Panic)
        // Normal traffic mediated by service
        sendSubscription(vehicleTarget, "speedSubscription", "EmergencyService/RemoteControl/GroupD/E/vehicles/speed/");
        // Panic signal (acts as 0 speed)
        sendSubscription(vehicleTarget, "speedSubscription", "EmergencyService/PanicButton/E/vehicles/panic");

        // 2. Lane Change Subscription
        sendSubscription(vehicleTarget, "laneSubscription", "EmergencyService/RemoteControl/GroupD/E/vehicles/laneChange/");

        // 3. Lights Subscription (Normal + Panic)
        sendSubscription(vehicleTarget, "lightsSubscription", "EmergencyService/RemoteControl/GroupD/E/vehicles/lights/");
        sendSubscription(vehicleTarget, "lightsSubscription", "EmergencyService/PanicButton/E/vehicles/lights");

        System.out.println("Orchestrator: Wired Vehicles -> EmergencyService Output");
    }

    // Helper to format the JSON subscription payload for Anki Gateway
    private void sendSubscription(String topic, String type, String topicToSubscribe) {
        String payload = String.format(
                "{ \"type\": \"%s\", \"payload\": { \"topic\": \"%s\", \"subscribe\": true } }",
                type, topicToSubscribe
        );
        send(topic, payload);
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

    // --- UNUSED / FUTURE METHODS ---
    public void connectToVehicle(String vehicleID) {
        String topic = "Anki/Vehicles/U/" + vehicleID + "/I/";
        String payload = "{\"type\": \"connect\", \"payload\": { \"value\": true }}";
        send(topic, payload);
    }

    public void selectBroadcastMode() {}

    public Set<String> getInitializedVehicles() {
        return initializedVehicles; }

    // --- MAIN ENTRY POINT ---
    public static void main(String[] args) {
        Orchestrator orchestrator = new Orchestrator();
        orchestrator.getInitializedVehicles().forEach(System.out::println);
        Scanner scanner = new Scanner(System.in);

        System.out.println("==========================================");
        System.out.println("      H Y P E R D R I V E   S E T U P     ");
        System.out.println("==========================================");
        System.out.println("Available commands:");
        System.out.println("  1. discover   -> Find Anki hosts");
        System.out.println("  2. connect    -> Connect all vehicles");
        System.out.println("  3. deploy     -> Wire Emergency Service & Vehicles (The 'Magic' Step)");
        System.out.println("  4. exit       -> Quit");
        System.out.print("\nCommand > ");

        while (scanner.hasNextLine()) {
            String line = scanner.nextLine().trim();
            String vehicleID;
            if (line.isEmpty()) continue;

            switch (line.toLowerCase()) {
                case "discover", "1" -> {
                    orchestrator.discover();
                    orchestrator.getInitializedVehicles().forEach(System.out::println);
                }
                case "connect", "2" -> orchestrator.connectVehicles();
                case "deploy", "3" -> {
                    System.out.println("Please enter vehicle ID (leave blank for broadcast)");
                    vehicleID = scanner.nextLine();
                    orchestrator.subscribeEmergencyToRemoteTopic();
                    orchestrator.subscribeVehicleToEmergencyStopTopic(vehicleID);
                }
                case "exit", "4" -> {
                    System.out.println("Exiting...");
                    if (orchestrator.client != null) orchestrator.client.shutdown();
                    System.exit(0);
                }
                default -> System.out.println("Unknown command. Try: discover, connect, deploy, exit");
            }
            System.out.print("\nCommand > ");
        }
    }
}