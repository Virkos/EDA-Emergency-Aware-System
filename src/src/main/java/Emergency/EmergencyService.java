package Emergency;

import RemoteControl.MqttCustomClient;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;

import java.nio.charset.StandardCharsets;

/**
 * Service responsible for mediating communication between the Remote Control and Vehicles
 * to enforce safety protocols.
 * <p>
 * This class acts as a Mediator in the Event-Driven Architecture. It intercepts commands
 * from the Remote Control, detects "panic" situations, and either relays standard commands
 * or enforces an emergency stop.
 * </p>
 * <p>
 * It utilizes a "Prefix Strategy" to copy and re-broadcast topics, allowing Vehicles
 * to transparently switch to this mediated stream via dynamic orchestration.
 * </p>
 */
public class EmergencyService implements MqttCallback {

    public final String broker         = "tcp://10.42.0.1:1883";
    public final String serviceID      = "EmergencyService";
    public final String emergencyTopic = "EmergencyService/RemoteControl";
    private boolean isEmergencyActive  = false;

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
     * This method triggers the subscription to remote control events and broadcasts
     * the orchestration command to re-wire the vehicles to the mediated topic.
     * </p>
     */
    public void startService() {
        try {
            SubscribeToRemoteControlEvents();
            setupEmergengySubscription();
            System.out.println("Service started: Waiting for commands...");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Subscribes to the input event stream from all Remote Control units.
     * <p>
     * Listens to the topic pattern <code>RemoteControl/+/E/vehicles/#</code>.
     * </p>
     *
     * @throws MqttException If the subscription fails.
     */
    public void SubscribeToRemoteControlEvents() throws MqttException {
        String remoteControlTopic = "RemoteControl/+/E/vehicles/#";
        // Access the underlying Paho client to perform subscription
        client.client.subscribe(remoteControlTopic, 1);
    }

    /**
     * Orchestrates the dynamic re-wiring of the system.
     * <p>
     * Sends an Intent command to all vehicles (<code>Anki/Vehicles/U/I</code>) instructing
     * them to subscribe to the mediated topics (e.g., <code>EmergencyService/RemoteControl/...</code>)
     * instead of the direct Remote Control topics.
     * </p>
     */
    public void setupEmergengySubscription() {
        String emergencySpeedTopic   = "EmergencyService/RemoteControl/+/E/vehicles/speed";
        String emergencyLightsTopic  = "EmergencyService/RemoteControl/+/E/vehicles/lights";

        String speedSubscribeMessage = "{\"type\":\"speedSubscription\",\"payload\":{\"topic\":\"" + emergencySpeedTopic + "\",\"subscribe\":true}}";
        String lightSubscribeMessage = "{\"type\":\"lightsSubscription\",\"payload\":{\"topic\":\"" + emergencyLightsTopic + "\",\"subscribe\":true}}";

        String targetTopic = "Anki/Vehicles/U/I";

        try {
            this.publish(targetTopic, speedSubscribeMessage, 1, false);
            this.publish(targetTopic, lightSubscribeMessage, 1, false);
        } catch (Exception e) {
            e.printStackTrace();
        }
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
     *
     * @param topic   The topic name on which the message was published.
     * @param message The actual message payload.
     * @throws Exception If processing fails.
     */
    @Override
    public void messageArrived(String topic, MqttMessage message) throws Exception {
        String payload = new String(message.getPayload(), StandardCharsets.UTF_8);
        processRemoteControlMessage(topic, payload);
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
            String intentType = parts[4];

            if (intentType.equalsIgnoreCase("panic")) {
                System.out.println("Panic received : " + remoteControlID);
                isEmergencyActive = true;

                String stopPayload = "{\"velocity\": 0, \"acceleration\": 2000}";
                String stopTopic = "EmergencyService/RemoteControl/" + remoteControlID + "/E/vehicles/speed";
                this.publish(stopTopic, stopPayload, 1, false);
                return;
            }

            // Logical trigger : speed or light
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