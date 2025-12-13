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
 * Service mediating communication between Remote Controls and Vehicles.
 * It acts as a safety layer, capable of blocking commands when an emergency state is active.
 */
public class EmergencyService implements MqttCallback {
    private final String configIntentTopic;
    private final String groupId;
    private final String emergencyGuiEventTopic;
    private final ObjectMapper mapper = new ObjectMapper();
    public final MqttCustomClient client;
    private boolean isEmergencyActive = false;

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EmergencyConfig(String topic, boolean subscribe) {}

    public EmergencyService(String groupId) throws MqttException, InterruptedException {
        this.groupId = groupId;
        this.configIntentTopic = "EmergencyService/U/" + groupId + "/I";
        this.emergencyGuiEventTopic = "EmergencyGUI/U/" + groupId + "/E/";
        this.client = new MqttCustomClient("EmergencyService", groupId);
        this.client.client.setCallback(this);
    }

    /**
     * Subscribes to configuration and GUI event topics.
     */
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

    /**
     * Subscribes to a specific remote control topic to begin mediation.
     *
     * @param topicToListen The MQTT topic to monitor.
     * @throws MqttException If subscription fails.
     */
    public void subscribeToRemoteControlEvents(String topicToListen) throws MqttException {
        client.client.subscribe(topicToListen, 1);
        System.out.println("Configuration Applied: Now mediating topic " + topicToListen);
    }

    /**
     * Unsubscribes from a remote control topic.
     *
     * @param topicToListen The MQTT topic to stop monitoring.
     * @throws MqttException If unsubscription fails.
     */
    public void unSubscribeFromRemoteControlEvents(String topicToListen) throws MqttException {
        client.client.unsubscribe(topicToListen);
        System.out.println("Unsubscribed from topic " + topicToListen);
    }

    @Override
    public void messageArrived(String topic, MqttMessage message) {
        String payloadStr = new String(message.getPayload(), StandardCharsets.UTF_8);

        try {
            if (topic.equals(configIntentTopic)) {
                handleConfigMessage(payloadStr);
            } else if (topic.equals(emergencyGuiEventTopic)) {
                setEmergency(Boolean.parseBoolean(payloadStr));
            } else {
                processRemoteControlMessage(topic, payloadStr);
            }
        } catch (Exception e) {
            System.err.println("Error processing message on " + topic + ": " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void handleConfigMessage(String payloadStr) throws Exception {
        JsonNode root = mapper.readTree(payloadStr);
        String type = root.path("type").asText();

        if ("config".equals(type)) {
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

    /**
     * Mediates a message from a Remote Control.
     * If emergency mode is active, the message is blocked.
     * Otherwise, the topic is rewritten to target the EmergencyService output (mediation).
     *
     * @param receivedTopic The original topic the message was received on.
     * @param payload       The message content.
     */
    public void processRemoteControlMessage(String receivedTopic, String payload) {
        if (isEmergencyActive) {
            System.out.println("EmergencyService : message blocked");
        } else {
            String mediationTopic = receivedTopic.replaceFirst("^[^/]+", "EmergencyService");
            try {
                this.publish(mediationTopic, payload, 1, false);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
    }

    /**
     * Activates or deactivates emergency mode.
     * When active, sends a panic stop command and steady lights to all vehicles in the group.
     *
     * @param isEmergencyActive True to activate, False to deactivate.
     */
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