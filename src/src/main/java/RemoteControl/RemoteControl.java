package RemoteControl;

import java.util.HashSet;
import java.util.Set;

public class RemoteControl {
    // --- SPEED METHODS ---

    // For one specific vehicle to set the speed
    public static void setSpeed(int velocity, int acceleration, String simpleID, MqttCustomClient client) {
        String speedTopic = "RemoteControl/" + simpleID + "/E/vehicles/speed/";
        String speedMessage = "{ \"velocity\": " + velocity + ", \"acceleration\": " + acceleration + " }";
        publish(client, speedTopic, speedMessage, 1, false);
    }

    // --- LANE CHANGE METHODS ---

    // Method that permits to change the lane (for a specific vehicle)
    public static void laneChange(int velocity, int acceleration, int offset, int offsetFromCenter, String simpleID, MqttCustomClient client) {
        String laneTopic = "RemoteControl/" + simpleID + "/E/vehicles/laneChange/";
        String laneMessage = String.format(
                "{ \"velocity\": %d, \"acceleration\": %d, \"offset\": %d, \"offsetFromCenter\": %d }",
                velocity, acceleration, offset, offsetFromCenter
        );
        publish(client, laneTopic, laneMessage, 1, false);
    }

    // --- LIGHTS METHODS ---

    // Control the lights for a specific vehicle
    public static void lightsControl(String lightID, String effect, int start, int end, int frequency, String simpleID, MqttCustomClient client) {
        String lightTopic = "RemoteControl/" + simpleID + "/E/vehicles/lights/";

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
        publish(client, lightTopic, lightMessage, 1, false);
    }

    // --- HELPER & SUBSCRIPTION METHODS ---

    // Helper method needed by the static methods
    private static void publish(MqttCustomClient client, String topic, String content, int qos, boolean retained) {
        client.publish(topic, content, qos, retained);
    }
}