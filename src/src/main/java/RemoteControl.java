import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import org.eclipse.paho.mqttv5.client.*;
import org.eclipse.paho.mqttv5.common.MqttMessage;

public class RemoteControl {

    /**
     * Connects and Subscribes a newly discovered vehicle.
     * This is the new all-in-one setup.
     */
    public static void setupVehicle(IMqttAsyncClient client, String vehicleId) throws Exception {
        // 1. Send the command to CONNECT to this specific vehicle
        System.out.println("Sending CONNECT command to: " + vehicleId);
        String connectMessage = "{ \"type\": \"connect\", \"payload\": { \"value\": true } }";
        String topic = String.format("Anki/Vehicles/U/%s/I/remote", vehicleId);
        publish(client, topic, connectMessage, 1, false);

        // 2. Set up all subscriptions for that vehicle
        setupVehicleSubscriptions(client, vehicleId,true);
    }


    /**
     * Sets up all subscriptions for a SPECIFIC vehicle.
     * Call this for each vehicle that is discovered.
     */
    public static void setupVehicleSubscriptions(IMqttAsyncClient client, String vehicleId,boolean subscribe) throws Exception {
        System.out.println("Sending VEHICLE subscriptions for: " + vehicleId);

        // Subscribe to SPECIFIC topics ONLY
        lightsSubscription(client, vehicleId, subscribe);
        laneSubscription(client, vehicleId, subscribe);
        speedSubscription(client, vehicleId, subscribe);
        panicLightsSubscription(client, vehicleId, subscribe);

        // We DO NOT subscribe to broadcast topics.
    }

    public static void disconnectVehicle(MqttCustomClient client, String vehicleId) throws Exception {
        System.out.println("Disconnecting: " + vehicleId);
        setupVehicleSubscriptions(client.client,vehicleId,false);
        String disconnectMessage = "{ \"type\": \"connect\", \"payload\": { \"value\": false } }";
        String topic = String.format("Anki/Vehicles/U/%s/I/remote", vehicleId);
        publish(client.client, topic, disconnectMessage, 1, false);
        client.removeInitializedVehicle(vehicleId);
    }

    public static void disconnectAllVehicles(MqttCustomClient client) throws Exception {
        client.setConnectionMode(0);
        System.out.println("Disconnecting all vehicles, auto-connect may have ben disabled");
        Set<String> vehiclesToDisconnect = new HashSet<>(client.getInitializedVehicles());
        for (String vehicleId : vehiclesToDisconnect) {
            disconnectVehicle(client, vehicleId);
        }
    }

    // --- SPEED METHODS ---

    // For one specific vehicle to set the speed
    public static void setSpeed(String vehicleID, int velocity, int acceleration, String simpleID, IMqttAsyncClient client) throws Exception {
        String speedTopic = "RemoteControl/" + simpleID + "/E/vehicles/speed/" + vehicleID;
        String speedMessage = "{ \"velocity\": " + velocity + ", \"acceleration\": " + acceleration + " }";
        publish(client, speedTopic, speedMessage, 1, false);
    }

    // For ALL vehicles to set the speed
    public static void setSpeed(int velocity, int acceleration, String simpleID, MqttCustomClient client) throws Exception {
        Set<String> activeVehicles = client.getInitializedVehicles();
        for (String vehicleId : activeVehicles) {
            setSpeed(vehicleId, velocity, acceleration, simpleID, client.client);
        }
    }

    // --- LANE CHANGE METHODS ---

    // Method that permits to change the lane (for a specific vehicle)
    public static void laneChange(String vehicleID, int velocity, int acceleration, int offset, int offsetFromCenter, String simpleID, IMqttAsyncClient client) throws Exception {
        String laneTopic = "RemoteControl/" + simpleID + "/E/vehicles/laneChange/" + vehicleID;
        String laneMessage = String.format(
                "{ \"velocity\": %d, \"acceleration\": %d, \"offset\": %d, \"offsetFromCenter\": %d }",
                velocity, acceleration, offset, offsetFromCenter
        );
        publish(client, laneTopic, laneMessage, 1, false);
    }

    // Method that permits to change the lane (for ALL vehicles)
    public static void laneChange(int velocity, int acceleration, int offset, int offsetFromCenter, String simpleID, MqttCustomClient client) throws Exception {
        Set<String> activeVehicles = client.getInitializedVehicles();
        for (String vehicleId : activeVehicles) {
            laneChange(vehicleId, velocity, acceleration, offset, offsetFromCenter, simpleID, client.client);
        }
    }

    // --- LIGHTS METHODS ---

    // Control the lights for a specific vehicle
    public static void lightsControl(String vehicleID, String lightID, String effect, int start, int end, int frequency, String simpleID, MqttCustomClient client) throws Exception {
        String lightTopic = "RemoteControl/" + simpleID + "/E/vehicles/lights/" + vehicleID;

        // This part defines the {<LightEffect>} object
        String lightEffect = String.format(
                "{ \"effect\": \"%s\", \"start\": %d, \"end\": %d, \"frequency\": %d }",
                effect, start, end, frequency
        );
        // Creates the final payload as: { "lightID": {<LightEffect>} }
        // e.g. { "frontGreen": { "effect": "steady", "start": 0, ... } }
        String lightMessage = String.format(
                "{ \"%s\": %s }",
                lightID, lightEffect
        );
        publish(client.client, lightTopic, lightMessage, 1, false);
    }

    // Control the lights for ALL vehicles
    public static void lightsControl(String lightID, String effect, int start, int end, int frequency, String simpleID, MqttCustomClient client) throws Exception {
        Set<String> activeVehicles = client.getInitializedVehicles();
        for (String vehicleId : activeVehicles) {
            lightsControl(vehicleId,lightID,effect,start,end,frequency,simpleID,client);
        }
    }

    // --- HELPER & SUBSCRIPTION METHODS ---

    // Helper method needed by the static methods
    private static void publish(IMqttAsyncClient client, String topic, String content, int qos, boolean retained) throws Exception {
        MqttMessage message = new MqttMessage(content.getBytes(StandardCharsets.UTF_8));
        message.setQos(qos);
        message.setRetained(retained);
        client.publish(topic, message);
        System.out.println("PUBLISH -> " + topic + " | " + content);
    }

    public static void speedSubscription(IMqttAsyncClient client, String vehicleId, boolean subscribe) throws Exception {
        String speedMessage = "{\"type\":\"speedSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/speed/" + vehicleId + "\",\"subscribe\":" + subscribe + "}}";
        String topic = String.format("Anki/Vehicles/U/%s/I/remote", vehicleId);
        publish(client, topic, speedMessage, 1, false);
    }

    public static void speedSubscription(IMqttAsyncClient client, boolean subscribe) throws Exception {
        String speedMessage = "{\"type\":\"speedSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/speed\",\"subscribe\":" + subscribe + "}}";
        publish(client, "Anki/Vehicles/U/I", speedMessage, 1, false);
    }

    public static void lightsSubscription(IMqttAsyncClient client, String vehicleId, boolean subscribe) throws Exception {
        String lightMessage = "{\"type\":\"lightsSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/lights/" + vehicleId + "\",\"subscribe\":" + subscribe + "}}";
        String topic = String.format("Anki/Vehicles/U/%s/I/remote", vehicleId);
        publish(client, topic, lightMessage, 1, false);
    }

    public static void lightsSubscription(IMqttAsyncClient client, boolean subscribe) throws Exception {
        String lightMessage = "{\"type\":\"lightsSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/lights\",\"subscribe\":" + subscribe + "}}";
        publish(client, "Anki/Vehicles/U/I", lightMessage, 1, false);
    }

    public static void laneSubscription(IMqttAsyncClient client, String vehicleId, boolean subscribe) throws Exception {
        String laneMessage = "{\"type\":\"laneSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/laneChange/" + vehicleId + "\",\"subscribe\":" + subscribe + "}}";
        String topic = String.format("Anki/Vehicles/U/%s/I/remote", vehicleId);
        publish(client, topic, laneMessage, 1, false);
    }

    public static void laneSubscription(IMqttAsyncClient client, boolean subscribe) throws Exception {
        String laneMessage = "{\"type\":\"laneSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/laneChange\",\"subscribe\":" + subscribe + "}}";
        publish(client, "Anki/Vehicles/U/I", laneMessage, 1, false);
    }

    public static void panicLightsSubscription(IMqttAsyncClient client, String vehicleId, boolean subscribe) throws Exception {
        String panicMessage = "{\"type\":\"lightsSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/panic/" + vehicleId + "\",\"subscribe\":" + subscribe + "}}";
        String topic = String.format("Anki/Vehicles/U/%s/I/remote", vehicleId);
        publish(client, topic, panicMessage, 1, false);
    }

    public static void panicLightsSubscription(IMqttAsyncClient client, boolean subscribe) throws Exception {
        String panicMessage = "{\"type\":\"lightsSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/panic\",\"subscribe\":" + subscribe + "}}";
        publish(client, "Anki/Vehicles/U/I", panicMessage, 1, false);
    }
}