package Emergency;

import utils.MqttCustomClient;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Service responsible for mediating communication between the Remote Control and Vehicles
 * to enforce safety protocols.
 * <p>
 * This class acts as a Mediator in the Event-Driven Architecture. It intercepts commands
 * from the Remote Control, detects "panic" situations, and either relays standard commands
 * or enforces an emergency stop.
 * </p>
 * <p>
 * <strong>Architectural Note:</strong> This service purely transforms data.
 * It receives its configuration (which topic to listen to) dynamically via MQTT.
 * The wiring of vehicles (telling them to listen to this service) is handled by the Orchestrator.
 * </p>
 */
public class EmergencyService implements MqttCallback {
    // The Intent topic where we receive configuration from the Orchestrator
    private final String configIntentTopic;
    private final String groupId;
    private final String emergencyGuiEventTopic;

    public record Command(String topic, boolean isSubscribe) {}

    // Usage of the custom wrapper
    public final MqttCustomClient client;
    private boolean isEmergencyActive  = false;
    /**
     * Constructs a new EmergencyService.
     *
     */
    public EmergencyService(String groupId) throws MqttException, InterruptedException {
        this.groupId = groupId;
        this.configIntentTopic = "EmergencyService/U/"+ groupId + "/I";
        this.emergencyGuiEventTopic = "EmergencyGUI/U/"+ groupId + "/E/";
        this.client = new MqttCustomClient("EmergencyService",groupId);
        // We override the callback set in MqttCustomClient to handle logic here
        this.client.client.setCallback(this);
    }

    /**
     * Initializes the service lifecycle.
     * <p>
     * This method subscribes to the service's own Intent topic (`EmergencyService/U/I`).
     * It then waits for the Orchestrator (Xavier) to send the configuration message
     * containing the input topic to listen to.
     * </p>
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
     * Subscribes to the input event stream (Remote Control) dynamically.
     *
     * @param topicToListen The topic filter received from the Orchestrator.
     * @throws MqttException If the subscription fails.
     */
    public void subscribeToRemoteControlEvents(String topicToListen) throws MqttException {
        // Access the underlying Paho client to perform subscription
        client.client.subscribe(topicToListen, 1);
        System.out.println("Configuration Applied: Now mediating topic " + topicToListen);
    }
    public void unSubscribeFromRemoteControlEvents(String topicToListen) throws MqttException {
        client.client.unsubscribe(topicToListen);
        System.out.println("Unsubscribed from topic " + topicToListen);
    }

    /**
     * Callback method triggered when the connection to the broker is fully established.
     * <p>
     * Publishes the online status of the service to the <code>Emergency/S/online</code> topic.
     * </p>
     *
     * @param reconnect True if the connection was the result of an automatic reconnect.
     * @param serverURI The URI of the server connected to.
     */
    @Override
    public void connectComplete(boolean reconnect, String serverURI) {
        System.out.println("EmergencyService : connection complete. Reconnect=" + reconnect);
        try {
            String onlineStatusTopic = "EmergencyService/U/" + groupId + "/S/online";
            String onlinePayload = "{\"value\":\"true\"}";
            this.publish(onlineStatusTopic, onlinePayload, 1, true);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public void disconnected(MqttDisconnectResponse disconnectResponse) {
        System.out.println("Disconnected: " + disconnectResponse.getReasonString());
    }

    @Override
    public void mqttErrorOccurred(MqttException exception) {
        System.out.println("MQTT Error: " + exception.getMessage());
    }

    @Override
    public void deliveryComplete(IMqttToken token) {
    }

    @Override
    public void authPacketArrived(int reasonCode, MqttProperties properties) {
    }



    /**
     * Callback method triggered when a message arrives from the MQTT broker.
     * <p>
     * Handles two types of messages:
     * 1. Configuration Intents (on `EmergencyService/U/I`).
     * 2. Remote Control Events (on the configured input topic).
     * </p>
     *
     * @param topic   The topic name on which the message was published.
     * @param message The actual message payload.
     */
    @Override
    public void messageArrived(String topic, MqttMessage message) {
        String payload = new String(message.getPayload(), StandardCharsets.UTF_8);

        // CASE 1: Configuration Message (Dynamic Topic)
        if (topic.equals(configIntentTopic)) {
            Optional<Command> commandOpt = parsePayload(payload);

            commandOpt.ifPresentOrElse(cmd -> {
                        try {
                            if (cmd.isSubscribe()) {
                                // TRUE -> Subscribe
                                subscribeToRemoteControlEvents(cmd.topic());
                            } else {
                                // FALSE -> Unsubscribe
                                unSubscribeFromRemoteControlEvents(cmd.topic());
                            }
                        } catch (Exception e) {
                            System.err.println("Failed to update configuration: " + e.getMessage());
                        }
                    },
                    () -> System.err.println("Ignored invalid config payload: " + payload));
        } else if (topic.equals(emergencyGuiEventTopic)) {
            setEmergency(Boolean.parseBoolean(new String(message.getPayload(), StandardCharsets.UTF_8)));

        }
        // CASE 3: Remote Control Events
        else {
            processRemoteControlMessage(topic, payload);
        }
    }
    public static Optional<Command> parsePayload(String payload) {
        // Check for keyword existence first (fast check)
        if (!payload.contains("subscribe")) {
            return Optional.empty();
        }

        // Regex to extract values.
        // (?m) enables multiline mode.
        // We look for "topic:", capture the text, then "subscribe:", capture true/false.
        var pattern = Pattern.compile("(?m)topic:\\s*(.*?)\\s*subscribe:\\s*(true|false)");
        var matcher = pattern.matcher(payload);

        if (matcher.find()) {
            // Extract topic (group 1)
            String rawTopic = matcher.group(1).trim();

            // Handle the "null" string literal or actual text
            String topic = "null".equalsIgnoreCase(rawTopic) ? null : rawTopic;

            // Extract boolean (group 2) - parseBoolean is safe (returns false if not "true")
            boolean isSubscribe = Boolean.parseBoolean(matcher.group(2));

            return Optional.of(new Command(topic, isSubscribe));
        }

        return Optional.empty();
    }

    /**
     * Core logic for processing incoming remote control messages.
     * <p>
     * This method detects "panic" intents to trigger emergency mode. If emergency mode
     * is active, it blocks speed commands and forces a stop. If normal, it relays
     * the message to the mediated topic.
     * </p>
     *
     * @param receivedTopic The original topic of the incoming message.
     * @param payload       The content of the message.
     */
    public void processRemoteControlMessage(String receivedTopic, String payload) {
            if (isEmergencyActive){
                System.out.println("EmergencyService : message blocked");
            } else {
                // "^[^/]+" matches the start of the string up to the first slash
                String mediationTopic = receivedTopic.replaceFirst("^[^/]+", "EmergencyService");
                try {
                    this.publish(mediationTopic, payload, 1, false);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }

    }


    /**
     * Helper method to publish MQTT messages.
     * <p>
     * Delegates to the custom client wrapper to leverage Virtual Threads.
     * </p>
     *
     * @param topic    The topic to publish to.
     * @param content  The string content of the message.
     * @param qos      The Quality of Service level.
     * @param retained Whether the message should be retained by the broker.
     */
    public void publish(String topic, String content, int qos, boolean retained) {
        // Use 'this.client' instance variable
        this.client.publish(topic, content, qos, retained);
    }

    /**
     * Subscribes to a specific MQTT topic.
     *
     * @param topic The topic filter to subscribe to.
     * @param qos   The Quality of Service level.
     * @throws Exception If subscription fails.
     */
    public void subscribe(String topic, int qos) throws Exception {
        client.client.subscribe(topic, qos);
    }
    /**
     * Triggers the emergency stop protocol.
     * <p>
     * Publishes a message to the topic <code>RemoteControl/{GUI_ID}/E/vehicles/panic</code>.
     * The payload contains a command for 0 velocity and max acceleration (instant stop).
     * This message is intended to be intercepted by the EmergencyService mediator.
     * </p>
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
                System.out.println(">>> Emergency Lights sent : " + lightTopic);

            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        else {

            String lightTopic = "EmergencyService/U/" + groupId + "/E/vehicles/lights";
            String lightPayload = "{ \"tail\": { \"effect\": \"fade\", \"start\": 15, \"end\": 0, \"frequency\": 0 } }";

            client.publish(lightTopic, lightPayload, 1, false);
        }
    }

    public static void main(String[] args) throws MqttException, InterruptedException {
        String targetGroup = "Group1"; // Default

        // Parse Arguments: Look for --group=GroupX
        for (String arg : args) {
            if (arg.startsWith("--group=")) {
                targetGroup = arg.substring(8);
            }
        }

        System.out.println(">>> Launching EmergencyService for: " + targetGroup);
        EmergencyService emergencyService = new EmergencyService(targetGroup);
        emergencyService.startService();
    }
}