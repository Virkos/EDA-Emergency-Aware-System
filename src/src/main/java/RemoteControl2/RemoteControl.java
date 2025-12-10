//package RemoteControl2;
//
//import utils.MqttCustomClient;
//
///**
// * Utility class for constructing and publishing MQTT commands to control vehicles.
// * <p>
// * This class is stateless and provides static methods to format specific control messages
// * (Speed, Lane Change, Lights) into JSON payloads.
// * </p>
// */
//public class RemoteControl {
//
//    /**
//     * Sends a speed control command to a specific vehicle or broadcast target.
//     *
//     * @param velocity     The target speed in mm/s (I guess?).
//     * @param acceleration The acceleration in mm/s^2 (I guess?).
//     * @param simpleID     The unique identifier of the client (used in the topic path).
//     * @param client       The MQTT client instance used to publish the message.
//     */
//    public static void setSpeed(int velocity, int acceleration, String simpleID, MqttCustomClient client) {
//        String speedTopic = "RemoteControl2/U/" + simpleID + "/E/vehicles/speed/";
//        String speedMessage = "{ \"velocity\": " + velocity + ", \"acceleration\": " + acceleration + " }";
//        publish(client, speedTopic, speedMessage, 1, false);
//    }
//
//    /**
//     * Sends a lane change command to a specific vehicle.
//     *
//     * @param velocity         The speed during the lane change in mm/s.
//     * @param acceleration     The acceleration during the lane change in mm/s^2.
//     * @param offset           The lateral offset for the lane change (relative to current).
//     * @param offsetFromCenter The offset from the center of the lane (usually 0).
//     * @param simpleID         The unique identifier of the client.
//     * @param client           The MQTT client instance.
//     */
//    public static void laneChange(int velocity, int acceleration, int offset, int offsetFromCenter, String simpleID, MqttCustomClient client) {
//        String laneTopic = "RemoteControl2/U/" + simpleID + "/E/vehicles/laneChange/";
//        String laneMessage = String.format(
//                "{ \"velocity\": %d, \"acceleration\": %d, \"offset\": %d, \"offsetFromCenter\": %d }",
//                velocity, acceleration, offset, offsetFromCenter
//        );
//        publish(client, laneTopic, laneMessage, 1, false);
//    }
//
//    /**
//     * Controls the lights of a specific vehicle or broadcast group.
//     *
//     * @param lightID   The ID of the light to control (e.g., "frontRed", "tail").
//     * @param effect    The effect to apply (e.g., "steady", "flash", "strobe").
//     * @param start     The starting intensity (0-255).
//     * @param end       The ending intensity (0-255).
//     * @param frequency The frequency of the effect in milliseconds.
//     * @param simpleID  The unique identifier of the client.
//     * @param client    The MQTT client instance.
//     */
//    public static void lightsControl(String lightID, String effect, int start, int end, int frequency, String simpleID, MqttCustomClient client) {
//        String lightTopic = "RemoteControl2/U/" + simpleID + "/E/vehicles/lights/";
//        String lightEffect = String.format(
//                "{ \"effect\": \"%s\", \"start\": %d, \"end\": %d, \"frequency\": %d }",
//                effect, start, end, frequency
//        );
//        String lightMessage = String.format("{ \"%s\": %s }", lightID, lightEffect);
//        publish(client, lightTopic, lightMessage, 1, false);
//    }
//
//    private static void publish(MqttCustomClient client, String topic, String content, int qos, boolean retained) {
//        client.publish(topic, content, qos, retained);
//    }
//}