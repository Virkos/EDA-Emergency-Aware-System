package RemoteControl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import utils.MqttCustomClient;

/**
 * Utility class for constructing and publishing MQTT commands to vehicles.
 * Supports speed, lane changes, and batched light configuration to prevent race conditions.
 */
public class RemoteControl {

    private static final ObjectMapper mapper = new ObjectMapper();

    private record SpeedPayload(int velocity, int acceleration) {}

    private record LaneChangePayload(
            int velocity,
            int acceleration,
            int offset,
            int offsetFromCenter
    ) {}

    /**
     * Publishes a speed command to the specified vehicle.
     *
     * @param velocity     Target speed in mm/s.
     * @param acceleration Acceleration in mm/s^2.
     * @param simpleID     The unique identifier of the source controller.
     * @param client       The MQTT client used to publish the message.
     */
    public static void setSpeed(int velocity, int acceleration, String simpleID, MqttCustomClient client) {
        String topic = "RemoteControl/U/" + simpleID + "/E/vehicles/speed/";
        try {
            SpeedPayload command = new SpeedPayload(velocity, acceleration);
            String payload = mapper.writeValueAsString(command);
            publish(client, topic, payload);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Publishes a lane change command.
     *
     * @param velocity         Speed during the maneuver.
     * @param acceleration     Acceleration during the maneuver.
     * @param offset           Lateral offset in mm (positive for right, negative for left).
     * @param offsetFromCenter Offset from the track center.
     * @param simpleID         The unique identifier of the source controller.
     * @param client           The MQTT client used to publish the message.
     */
    public static void laneChange(int velocity, int acceleration, int offset, int offsetFromCenter, String simpleID, MqttCustomClient client) {
        String topic = "RemoteControl/U/" + simpleID + "/E/vehicles/laneChange/";
        try {
            LaneChangePayload command = new LaneChangePayload(velocity, acceleration, offset, offsetFromCenter);
            String payload = mapper.writeValueAsString(command);
            publish(client, topic, payload);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Applies a predefined light configuration (e.g., "police", "steady") using a batched payload.
     *
     * @param preset   The name of the preset (off, steady, police, pulse).
     * @param simpleID The unique identifier of the source controller.
     * @param client   The MQTT client used to publish the message.
     */
    public static void applyLightPreset(String preset, String simpleID, MqttCustomClient client) {
        BatchBuilder batch = new BatchBuilder();

        switch (preset.toLowerCase()) {
            case "off" -> batch
                    .add("frontRed", "off", 0, 0, 0)
                    .add("frontGreen", "off", 0, 0, 0)
                    .add("tail", "off", 0, 0, 0)
                    .add("engineRed", "off", 0, 0, 0)
                    .add("engineGreen", "off", 0, 0, 0)
                    .add("engineBlue", "off", 0, 0, 0);

            case "steady" -> batch
                    .add("tail", "steady", 15, 15, 0)
                    .add("engineRed", "steady", 15, 15, 0);

            case "police" -> batch
                    .add("frontGreen", "off", 0, 0, 0)
                    .add("tail", "off", 0, 0, 0)
                    .add("engineRed", "off", 0, 0, 0)
                    .add("engineGreen", "off", 0, 0, 0)
                    .add("frontRed", "strobe", 0, 15, 200)
                    .add("engineBlue", "strobe", 0, 15, 200);

            case "pulse" -> batch
                    .add("engineGreen", "fade", 0, 15, 100);

            default -> {
                System.out.println("Unknown preset: " + preset);
                return;
            }
        }

        String topic = "RemoteControl/U/" + simpleID + "/E/vehicles/lights/";
        publish(client, topic, batch.buildJson());
    }

    /**
     * Controls a specific light directly.
     *
     * @param lightID   The target light (e.g., "tail", "engineRed").
     * @param effect    The effect type (steady, flash, strobe, etc.).
     * @param start     Start intensity.
     * @param end       End intensity.
     * @param frequency Frequency for blinking effects.
     * @param simpleID  The unique identifier of the source controller.
     * @param client    The MQTT client used to publish the message.
     */
    public static void lightsControl(String lightID, String effect, int start, int end, int frequency, String simpleID, MqttCustomClient client) {
        BatchBuilder batch = new BatchBuilder();
        batch.add(lightID, effect, start, end, frequency);
        publish(client, "RemoteControl/U/" + simpleID + "/E/vehicles/lights/", batch.buildJson());
    }

    /**
     * Helper class to construct JSON payloads containing multiple light commands.
     */
    private static class BatchBuilder {
        private final ObjectNode rootNode = mapper.createObjectNode();

        public BatchBuilder add(String lightId, String effect, int start, int end, int freq) {
            ObjectNode lightNode = mapper.createObjectNode();
            lightNode.put("effect", effect);
            lightNode.put("start", start);
            lightNode.put("end", end);
            lightNode.put("frequency", freq);
            rootNode.set(lightId, lightNode);
            return this;
        }

        public String buildJson() {
            try {
                return mapper.writeValueAsString(rootNode);
            } catch (Exception e) {
                return "{}";
            }
        }
    }

    private static void publish(MqttCustomClient client, String topic, String content) {
        if (client != null) {
            client.publish(topic, content, 1, false);
        }
    }
}