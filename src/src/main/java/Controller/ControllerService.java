package Controller;

import utils.MqttCustomClient;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;

/**
 * Service responsible for receiving vehicle telemetry and controller state via MQTT.
 * <p>
 * This class acts as the data layer (Model) in the architecture. It subscribes to the
 * controller state topic, listens for incoming JSON messages, parses them, and notifies
 * the registered {@link ControllerListener} (typically the GUI) of any changes.
 * </p>
 * <p>
 * This design ensures a strict decoupling between the communication protocol (MQTT)
 * and the graphical user interface.
 * </p>
 */
public class ControllerService implements MqttCallback {

    private final MqttCustomClient client;
    private final ControllerListener listener;
    private final ObjectMapper mapper = new ObjectMapper();
    private final String stateTopic   = "Controller/U/+/E/state";


    /**
     * Constructs a new ControllerService and immediately initiates the MQTT connection.
     *
     * @param listener The listener interface (e.g., the GUI) that will react to state changes.
     */
    public ControllerService(ControllerListener listener) {
        this.listener = listener;
        this.client   = initializeMqtt();
    }

    /**
     * Initializes the MQTT client, sets up the callback handler, and subscribes to the state topic.
     *
     * @return The configured {@link MqttCustomClient} instance, or null if initialization fails.
     */
    private MqttCustomClient initializeMqtt() {
        try {
            // Create a specific client ID for the service listener
            MqttCustomClient controller = new MqttCustomClient("ControllerService", "Listener");

            // Register this class as the callback handler
            controller.client.setCallback(this);

            // Subscribe to the topic using the underlying Paho client
            controller.client.subscribe(stateTopic, 1);

            System.out.println(">>> ControllerService : Listening on " + stateTopic);
            return controller;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    /**
     * Helper method to subscribe to topics explicitly.
     * <p>
     * Mimics the pattern used in EmergencyService to allow manual subscription management if needed.
     * </p>
     *
     * @param topic The topic filter to subscribe to.
     * @param qos   The Quality of Service level.
     * @throws Exception If the subscription fails.
     */
    public void subscribe(String topic, int qos) throws Exception {
        client.client.subscribe(topic, qos);
    }

    /**
     * Callback method triggered when a message arrives from the MQTT broker.
     * <p>
     * This method parses the JSON payload containing vehicle telemetry (speed, steering,
     * emergency status, mine status) and triggers the corresponding methods on the
     * {@link ControllerListener}.
     * </p>
     *
     * @param topic   The topic name on which the message was published.
     * @param message The actual message payload containing the JSON state.
     */
    @Override
    public void messageArrived(String topic, MqttMessage message) {
        try {
            String payload = new String(message.getPayload(), StandardCharsets.UTF_8);
            JsonNode root = mapper.readTree(payload);

            // Extract data from JSON
            int speed         = root.path("speed").asInt();
            float steering    = (float) root.path("steering").asDouble();
            boolean emergency = root.path("emergency").asBoolean();
            boolean mine      = root.path("mine").asBoolean();

            // Notify the listener
            if (listener != null) {
                listener.onSpeedChanged(speed);
                listener.onSteerChanged(steering);
                listener.onEmergencyTriggered(emergency);
                if (mine) {
                    listener.onMineDropped();
                }
            }
        } catch (Exception e) {
            System.err.println("Error parsing JSON state: " + e.getMessage());
        }
    }

    /**
     * Callback method triggered when the connection to the broker is fully established or re-established.
     * <p>
     * Ensures that the service automatically re-subscribes to the state topic upon reconnection.
     * </p>
     *
     * @param reconnect True if the connection was the result of an automatic reconnect.
     * @param serverURI The URI of the server connected to.
     */
    @Override
    public void connectComplete(boolean reconnect, String serverURI) {
        System.out.println("ControllerService connected. Reconnect: " + reconnect);
        // Re-subscribe automatically on reconnect
        try {
            subscribe(stateTopic, 1);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
    @Override public void disconnected(MqttDisconnectResponse response) {}
    @Override public void mqttErrorOccurred(MqttException e) {}
    @Override public void deliveryComplete(IMqttToken token) {}
    @Override public void authPacketArrived(int reasonCode, MqttProperties properties) {}

    /**
     * Disconnects and closes the MQTT client resources.
     * Should be called when the application is closing.
     */
    public void shutdown() {
        if (client != null) client.shutdown();
    }
}