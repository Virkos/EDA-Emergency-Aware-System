package Controller;

import utils.MqttCustomClient;

public class RemoteControl {

    public static void setSpeed(int velocity, int acceleration, String simpleID, MqttCustomClient client) {
        String speedTopic = "RemoteControl2/U/" + simpleID + "/E/vehicles/speed/";
        String speedMessage = "{ \"velocity\": " + velocity + ", \"acceleration\": " + acceleration + " }";
        publish(client, speedTopic, speedMessage, 1, false);
    }

    public static void laneChange(int velocity, int acceleration, int offset, int offsetFromCenter, String simpleID, MqttCustomClient client) {
        String laneTopic = "RemoteControl/U/" + simpleID + "/E/vehicles/laneChange/";
        String laneMessage = String.format(
                "{ \"velocity\": %d, \"acceleration\": %d, \"offset\": %d, \"offsetFromCenter\": %d }",
                velocity, acceleration, offset, offsetFromCenter
        );
        publish(client, laneTopic, laneMessage, 1, false);
    }

    public static void lightsControl(String lightID, String effect, int start, int end, int frequency, String simpleID, MqttCustomClient client) {
        String lightTopic = "RemoteControl/U/" + simpleID + "/E/vehicles/lights/";
        String lightEffect = String.format(
                "{ \"effect\": \"%s\", \"start\": %d, \"end\": %d, \"frequency\": %d }",
                effect, start, end, frequency
        );
        String lightMessage = String.format("{ \"%s\": %s }", lightID, lightEffect);
        publish(client, lightTopic, lightMessage, 1, false);
    }

    private static void publish(MqttCustomClient client, String topic, String content, int qos, boolean retained) {
        client.publish(topic, content, qos, retained);
    }
}