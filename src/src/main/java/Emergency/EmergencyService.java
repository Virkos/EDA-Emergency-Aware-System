package Emergency;

import RemoteControl.MqttCustomClient;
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

    public final String broker         = "tcp://10.42.0.1:1883";
    public final String serviceID      = "EmergencyService";

    // Prefix used for the mediated topics
    public final String emergencyTopic = "EmergencyService/";

    // Distinct topic for Emergency status
    public final String statusTopic    = "EmergencyService/S/emergency";

    // The Intent topic where we receive configuration from the Orchestrator
    public final String configIntentTopic = "EmergencyService/U/I";

    private boolean isEmergencyActive  = false;

    public record Command(String topic, boolean isSubscribe) {}

    // Usage of the custom wrapper
    public final MqttCustomClient client;

    /**
     * Constructs a new EmergencyService.
     *
     * @param client The custom MQTT client wrapper used for communication.
     */
    public EmergencyService(MqttCustomClient client) {
        this.client = client;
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
            String onlineStatusTopic = "Emergency/S/online";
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
     * @throws Exception If processing fails.
     */
    @Override
    public void messageArrived(String topic, MqttMessage message) throws Exception {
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
        }
        // CASE 2: Remote Control Events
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
        try {
            String[] parts = receivedTopic.split("/");
            if (parts.length < 5) {
                return;
            }
            String remoteControlID = parts[1];
            String intentType      = parts[4];

            if (intentType.equalsIgnoreCase("panic")) {
                System.out.println("Panic received : " + remoteControlID);
                isEmergencyActive = true;

                this.publish(statusTopic, "{\"emergency\":true}", 1, true);

                // Force Stop on the mediated speed topic (Physical Action)
                String stopPayload = "{\"velocity\": 0, \"acceleration\": 2000}";
                String stopTopic = "EmergencyService/RemoteControl/" + remoteControlID + "/E/vehicles/speed";
                this.publish(stopTopic, stopPayload, 1, false);

                String lightTopic = "EmergencyService/RemoteControl/" + remoteControlID + "/E/vehicles/lights";
                String tailLightPayload = "{ \"tail\": { \"effect\": \"steady\", \"start\": 15, \"end\": 15, \"frequency\": 0 } }";

                this.publish(lightTopic, tailLightPayload, 1, false);
                return;


            }

            // Mediation Logic
            if (isEmergencyActive) {
                if (intentType.equalsIgnoreCase("speed")) {
                    System.out.println("Emergency (" + intentType + ") -> STOP !");

                    String stopPayload = "{\"velocity\": 0, \"acceleration\": 2000}";
                    String stopTopic = "EmergencyService/RemoteControl/" + remoteControlID + "/E/vehicles/speed";
                    this.publish(stopTopic, stopPayload, 1, false);
                }
            } else {
                System.out.println("Mediation : " + intentType);
                String mediationTopic = "EmergencyService/" + receivedTopic;
                this.publish(mediationTopic, payload, 1, false);
            }
        } catch (Exception e) {
            e.printStackTrace();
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
     * @throws Exception If the publication fails.
     */
    public void publish(String topic, String content, int qos, boolean retained) throws Exception {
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
}