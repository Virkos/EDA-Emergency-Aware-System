package RemoteControl;

import com.fasterxml.jackson.databind.ObjectMapper;
import utils.MqttCustomClient;
import java.util.StringJoiner;

/**
 * Utility class for constructing and publishing MQTT commands.
 * <p>
 * UPDATED: Now supports "Batched" commands to send multiple light signals
 * in a single MQTT payload, preventing race conditions.
 * </p>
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

    // --- 1. BASIC COMMANDS ---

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

    // --- 2. LIGHTS (BATCHING SUPPORT) ---

    /**
     * Applies a predefined light preset by sending a SINGLE batched JSON payload.
     * This moves the logic out of the GUI/CLI and into the core logic.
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
                    // High frequency strobe for police effect
                    .add("frontRed", "strobe", 0, 15, 200)
                    .add("engineBlue", "strobe", 0, 15, 200);

            case "pulse" -> batch
                    .add("engineGreen", "fade", 0, 15, 100);

            default -> {
                System.out.println("Unknown preset: " + preset);
                return;
            }
        }

        // Send the combined payload once
        String topic = "RemoteControl/U/" + simpleID + "/E/vehicles/lights/";
        publish(client, topic, batch.buildJson());
    }

    /**
     * Legacy method for single light control (kept for CLI custom commands).
     */
    public static void lightsControl(String lightID, String effect, int start, int end, int frequency, String simpleID, MqttCustomClient client) {
        BatchBuilder batch = new BatchBuilder();
        batch.add(lightID, effect, start, end, frequency);
        publish(client, "RemoteControl/U/" + simpleID + "/E/vehicles/lights/", batch.buildJson());
    }

    // --- 3. HELPER CLASS FOR BATCHING ---

    private static class BatchBuilder {
        private final StringJoiner jsonElements = new StringJoiner(", ");

        public BatchBuilder add(String lightId, String effect, int start, int end, int freq) {
            String element = String.format(
                    "\"%s\": { \"effect\": \"%s\", \"start\": %d, \"end\": %d, \"frequency\": %d }",
                    lightId, effect, start, end, freq
            );
            jsonElements.add(element);
            return this;
        }

        public String buildJson() {
            return "{" + jsonElements.toString() + "}";
        }
    }

    private static void publish(MqttCustomClient client, String topic, String content) {
        if (client != null) {
            client.publish(topic, content, 1, false);
        }
    }
}