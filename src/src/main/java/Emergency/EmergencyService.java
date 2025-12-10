package Emergency;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import utils.MqttCustomClient;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;

import java.nio.charset.StandardCharsets;

/**
 * Service responsible for mediating communication between the Remote Control and Vehicles.
 * <p>
 * UPDATED: Now uses Jackson for JSON parsing to match the Orchestrator's protocol.
 * </p>
 */
public class EmergencyService implements MqttCallback {
    // The Intent topic where we receive configuration from the Orchestrator
    private final String configIntentTopic;
    private final String groupId;
    private final String emergencyGuiEventTopic;

    // Jackson Mapper for JSON
    private final ObjectMapper mapper = new ObjectMapper();

    // Record to map the JSON payload: {"topic": "...", "subscribe": true}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EmergencyConfig(String topic, boolean subscribe) {}

    public final MqttCustomClient client;
    private boolean isEmergencyActive = false;

    public EmergencyService(String groupId) throws MqttException, InterruptedException {
        this.groupId = groupId;
        this.configIntentTopic = "EmergencyService/U/" + groupId + "/I";
        this.emergencyGuiEventTopic = "EmergencyGUI/U/" + groupId + "/E/";
        this.client = new MqttCustomClient("EmergencyService", groupId);
        this.client.client.setCallback(this);
    }

    public void startService() {
        try {
            this.subscribe(configIntentTopic, 1);
            this.subscribe(emergencyGuiEventTopic, 1);
            System.out.println("Service started.");
            System.out.println("Waiting for configuration on: " + configIntentTopic);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void subscribeToRemoteControlEvents(String topicToListen) throws MqttException {
        client.client.subscribe(topicToListen, 1);
        System.out.println("Configuration Applied: Now mediating topic " + topicToListen);
    }

    public void unSubscribeFromRemoteControlEvents(String topicToListen) throws MqttException {
        client.client.unsubscribe(topicToListen);
        System.out.println("Unsubscribed from topic " + topicToListen);
    }

    @Override
    public void messageArrived(String topic, MqttMessage message) {
        String payloadStr = new String(message.getPayload(), StandardCharsets.UTF_8);

        try {
            // CASE 1: Configuration Message (Dynamic Topic)
            if (topic.equals(configIntentTopic)) {
                // Parse the wrapper: {"type": "config", "payload": { ... }}
                JsonNode root = mapper.readTree(payloadStr);
                String type = root.path("type").asText();

                if ("config".equals(type)) {
                    // Extract the inner payload into our Record
                    EmergencyConfig config = mapper.treeToValue(root.path("payload"), EmergencyConfig.class);

                    if (config != null) {
                        if (config.subscribe()) {
                            subscribeToRemoteControlEvents(config.topic());
                        } else {
                            unSubscribeFromRemoteControlEvents(config.topic());
                        }
                    }
                } else {
                    System.err.println("Ignored unknown config type: " + type);
                }
            }
            // CASE 2: Panic Button
            else if (topic.equals(emergencyGuiEventTopic)) {
                setEmergency(Boolean.parseBoolean(payloadStr));
            }
            // CASE 3: Remote Control Events (Mediation)
            else {
                processRemoteControlMessage(topic, payloadStr);
            }
        } catch (Exception e) {
            System.err.println("Error processing message on " + topic + ": " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Core logic for processing incoming remote control messages.
     * Mediation: Renames the topic prefix from "RemoteControl" to "EmergencyService".
     */
    public void processRemoteControlMessage(String receivedTopic, String payload) {
        if (isEmergencyActive) {
            System.out.println("EmergencyService : message blocked");
        } else {
            // Decoupled Logic: Replace the first word (whatever it is) with "EmergencyService"
            // e.g. "RemoteControl/..." -> "EmergencyService/..."
            String mediationTopic = receivedTopic.replaceFirst("^[^/]+", "EmergencyService");
            try {
                this.publish(mediationTopic, payload, 1, false);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
    }

    public void setEmergency(boolean isEmergencyActive) {
        this.isEmergencyActive = isEmergencyActive;
        if (client == null) {
            System.out.println("Error: No MQTT Connection!");
            return;
        }
        if (isEmergencyActive) {
            String topic = "EmergencyService/U/" + groupId + "/E/vehicles/panic";
            String payload = "{\"velocity\": 0, \"acceleration\": 2000}";

            String lightTopic = "EmergencyService/U/" + groupId + "/E/vehicles/lights";
            String lightPayload = "{ \"tail\": { \"effect\": \"steady\", \"start\": 15, \"end\": 15, \"frequency\": 0 } }";
            try {
                client.publish(topic, payload, 1, false);
                client.publish(lightTopic, lightPayload, 1, false);
                System.out.println(">>> Panic signal sent : " + topic);
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            String lightTopic = "EmergencyService/U/" + groupId + "/E/vehicles/lights";
            String lightPayload = "{ \"tail\": { \"effect\": \"fade\", \"start\": 15, \"end\": 0, \"frequency\": 0 } }";
            try {
                client.publish(lightTopic, lightPayload, 1, false);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    // --- Helpers & Boilerplate ---
    public void publish(String topic, String content, int qos, boolean retained) {
        this.client.publish(topic, content, qos, retained);
    }
    public void subscribe(String topic, int qos) throws Exception {
        client.client.subscribe(topic, qos);
    }
    @Override public void connectComplete(boolean reconnect, String serverURI) {
        System.out.println("EmergencyService connected. Reconnect=" + reconnect);
        try {
            this.publish("EmergencyService/U/" + groupId + "/S/online", "{\"value\":\"true\"}", 1, true);
        } catch (Exception e) { e.printStackTrace(); }
    }
    @Override public void disconnected(MqttDisconnectResponse r) { System.out.println("Disconnected: " + r.getReasonString()); }
    @Override public void mqttErrorOccurred(MqttException e) { System.out.println("MQTT Error: " + e.getMessage()); }
    @Override public void deliveryComplete(IMqttToken t) {}
    @Override public void authPacketArrived(int r, MqttProperties p) {}

    public static void main(String[] args) throws MqttException, InterruptedException {
        String targetGroup = "Group1";
        for (String arg : args) {
            if (arg.startsWith("--group=")) targetGroup = arg.substring(8);
        }
        System.out.println(">>> Launching EmergencyService for: " + targetGroup);
        new EmergencyService(targetGroup).startService();
        Thread.currentThread().join();
    }
}