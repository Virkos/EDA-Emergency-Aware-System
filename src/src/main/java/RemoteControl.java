import java.nio.charset.StandardCharsets;
import org.eclipse.paho.mqttv5.client.*;
import org.eclipse.paho.mqttv5.common.MqttMessage;

public class RemoteControl {

    // This class is now just static helper methods (a "utility class")

    public static void setupSubscription(IMqttAsyncClient client) throws Exception {
        System.out.println("Sending subscription intents...");
        discover(client);
        Thread.sleep(100);
        connectSubscription(client);
        Thread.sleep(100);
        lightsSubscription(client);
        Thread.sleep(100);
        laneSubscription(client);
        Thread.sleep(100);
        speedSubscription(client);
        Thread.sleep(100);
        panicLightsSubscription(client);
    }

    public static void discover(IMqttAsyncClient client) throws Exception {
        String discoverMessage = "{\"type\": \"discoverSubscription\", \"payload\": {\"topic\": \"RemoteControl/+/E/hosts/discover\", \"subscribe\": true}}";
        publish(client, "Anki/Hosts/U/I", discoverMessage, 1, false);
    }

    public static void connectSubscription(IMqttAsyncClient client) throws Exception {
        String connectMessage = "{\"type\":\"connectSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/connect/#\",\"subscribe\":true}}";
        publish(client, "Anki/Vehicles/U/I", connectMessage, 1, false);
    }

    // --- SPEED METHODS ---

    // For one specific vehicle to set the speed
    public static void setSpeed(String vehicleID, int velocity, int acceleration, String simpleID, IMqttAsyncClient client) throws Exception {
        String speedTopic = "RemoteControl/" + simpleID + "/E/vehicles/speed/" + vehicleID;
        String speedMessage = "{ \"velocity\": " + velocity + ", \"acceleration\": " + acceleration + " }";
        publish(client, speedTopic, speedMessage, 1, false);
    }

    // For ALL vehicles to set the speed
    public static void setSpeed(int velocity, int acceleration, String simpleID, IMqttAsyncClient client) throws Exception {
        String speedTopic = "RemoteControl/" + simpleID + "/E/vehicles/speed";
        String speedMessage = "{ \"velocity\": " + velocity + ", \"acceleration\": " + acceleration + " }";
        publish(client, speedTopic, speedMessage, 1, false);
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
    public static void laneChange(int velocity, int acceleration, int offset, int offsetFromCenter, String simpleID, IMqttAsyncClient client) throws Exception {
        String laneTopic = "RemoteControl/" + simpleID + "/E/vehicles/laneChange";
        String laneMessage = String.format(
                "{ \"velocity\": %d, \"acceleration\": %d, \"offset\": %d, \"offsetFromCenter\": %d }",
                velocity, acceleration, offset, offsetFromCenter
        );
        publish(client, laneTopic, laneMessage, 1, false);
    }

    // --- LIGHTS METHODS ---

    // Control the lights for a specific vehicle
    public static void lightsControl(String vehicleID, String lightID, String effect, int start, int end, int frequency, String simpleID, IMqttAsyncClient client) throws Exception {
        String lightTopic = "RemoteControl/" + simpleID + "/E/vehicles/lights/" + vehicleID;
        String lightEffect = String.format(
                "{ \"effect\": \"%s\", \"start\": %d, \"end\": %d, \"frequency\": %d }",
                effect, start, end, frequency
        );
        String lightMessage = String.format(
                "{ \"timestamp\": %d, \"value\": { \"%s\": %s } }",
                System.nanoTime(), lightID, lightEffect
        );
        publish(client, lightTopic, lightMessage, 1, false);
    }

    // Control the lights for ALL vehicles
    public static void lightsControl(String lightID, String effect, int start, int end, int frequency, String simpleID, IMqttAsyncClient client) throws Exception {
        String lightTopic = "RemoteControl/" + simpleID + "/E/vehicles/lights";
        String lightEffect = String.format(
                "{ \"effect\": \"%s\", \"start\": %d, \"end\": %d, \"frequency\": %d }",
                effect, start, end, frequency
        );
        String lightMessage = String.format(
                "{ \"timestamp\": %d, \"value\": { \"%s\": %s } }",
                System.nanoTime(), lightID, lightEffect
        );
        publish(client, lightTopic, lightMessage, 1, false);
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

    public static void speedSubscription(IMqttAsyncClient client) throws Exception {
        String speedMessage = "{\"type\":\"speedSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/speed/#\",\"subscribe\":true}}";
        publish(client, "Anki/Vehicles/U/I", speedMessage, 1, false);
    }
    public static void lightsSubscription(IMqttAsyncClient client) throws Exception {
        String lightMessage = "{\"type\":\"lightsSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/lights/#\",\"subscribe\":true}}";
        publish(client, "Anki/Vehicles/U/I", lightMessage, 1, false);
    }
    public static void laneSubscription(IMqttAsyncClient client) throws Exception {
        String laneMessage = "{\"type\":\"laneSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/laneChange/#\",\"subscribe\":true}}";
        publish(client, "Anki/Vehicles/U/I", laneMessage, 1, false);
    }
    public static void panicLightsSubscription(IMqttAsyncClient client) throws Exception {
        String panicMessage = "{\"type\":\"lightsSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/panic/#\",\"subscribe\":true}}";
        publish(client,"Anki/Vehicles/U/I", panicMessage, 1, false);
    }
}