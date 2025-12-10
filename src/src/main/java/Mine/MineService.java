package Mine;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;
import utils.MqttCustomClient;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class MineService implements MqttCallback {
    private final String configIntentTopic = "MineService/I/";

    // Store the full topic string to compare against incoming messages
    private String topicGroup1;
    private String topicGroup2;

    // "volatile" is required because these are written by MQTT thread and read by Main thread
    private volatile int firstVehicleLastPosition;
    private volatile int secondVehicleLastPosition;

    // Use a Thread-Safe Set
    private final Set<Integer> mineSet = ConcurrentHashMap.newKeySet();

    private final ObjectMapper mapper = new ObjectMapper();
    private final MqttCustomClient client;

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    public MineService() throws MqttException, InterruptedException {
        this.client = new MqttCustomClient("MineService", "mine");
        client.client.setCallback(this);
        client.client.subscribe(configIntentTopic, 1);
        System.out.println("Service Started. Waiting for commands on: " + configIntentTopic);
    }

    @Override
    public void messageArrived(String topic, MqttMessage mqttMessage) throws Exception {
        // 1. Handle Configuration & Commands (Intent Topic)
        if (topic.equals(configIntentTopic)) {
            // Read as generic JsonNode to check 'type' field
            JsonNode root = mapper.readTree(mqttMessage.getPayload());
            String messageType = root.path("type").asText("unknown");

            switch (messageType) {
                case "config" -> {
                    // Extract 'payload' sub-part and convert to Record
                    GroupConfigPayload config = mapper.treeToValue(root.path("payload"), GroupConfigPayload.class);
                    setupGroups(config);
                }
                case "mine" -> {
                    // If payload: { "target": 1 }
                    int targetGroup = root.path("payload").path("target").asInt();
                    placeMine(targetGroup);
                }
                default -> System.err.println("Unknown or malformed intent: " + messageType);
            }
            return;
        }

        // 2. Handle Track Updates
        if (topic.equals(topicGroup1)) {
            handleVehicleMove(mqttMessage, 1);
        } else if (topic.equals(topicGroup2)) {
            handleVehicleMove(mqttMessage, 2);
        }
    }

    // --- BUSINESS LOGIC ---

    private void setupGroups(GroupConfigPayload config) throws MqttException {
        // Construct the full topics
        this.topicGroup1 = "Anki/Vehicles/U/" + config.group1() + "/E/track";
        this.topicGroup2 = "Anki/Vehicles/U/" + config.group2() + "/E/track";

        // Subscribe dynamically
        client.client.subscribe(topicGroup1, 1);
        client.client.subscribe(topicGroup2, 1);

        System.out.println("Configured! Group 1: " + config.group1() + ", Group 2: " + config.group2());
    }

    private void placeMine(int groupNumber) {
        int currentPosition = (groupNumber == 1) ? firstVehicleLastPosition : secondVehicleLastPosition;

        // Check if position is valid (>0) before placing
        if (currentPosition > 0) {
            mineSet.add(currentPosition);
            System.out.println(">>> MINE PLACED! Group " + groupNumber + " at position " + currentPosition);
        } else {
            System.err.println(">>> Cannot place mine: Unknown position for Group " + groupNumber);
        }
    }

    private void handleVehicleMove(MqttMessage mqttMessage, int groupNumber) throws Exception {
        TrackMessage[] messages = mapper.readValue(mqttMessage.getPayload(), TrackMessage[].class);

        if (messages.length > 0) {
            int trackId = messages[0].value().trackId();

            if (groupNumber == 1) {
                this.firstVehicleLastPosition = trackId;
            } else {
                this.secondVehicleLastPosition = trackId;
            }

            // Check for mines
            if (mineSet.contains(trackId)) {
                System.out.println("BOOM! Group " + groupNumber + " hit a mine at " + trackId);
                triggerEmergency(groupNumber);
                mineSet.remove(trackId); // Mine explodes (is removed)
            }
        }
    }

    private void triggerEmergency(int groupNumber) {
        String groupName = (groupNumber == 1) ? "Group1" : "Group2";
        String topic = "EmergencyGUI/U/" + groupName + "/E/";

        try {
            // Send TRUE
            client.publish(topic, "true", 1, false);
            // Schedule FALSE in 1 second (cleaner than Thread.sleep)
            scheduler.schedule(() -> {
                try {
                    client.publish(topic, "false", 1, false);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }, 1, TimeUnit.SECONDS);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // --- Main ---
    public static void main(String[] args) throws MqttException, InterruptedException {
        // Start the service only, no Scanner (everything via MQTT)
        new MineService();

        // Prevent program exit (keep main thread alive)
        Thread.currentThread().join();
    }

    // --- RECORDS ---
    public record GroupConfigPayload(
            @JsonProperty("Group1") String group1,
            @JsonProperty("Group2") String group2
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TrackValue(@JsonProperty("trackID") int trackId) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TrackMessage(@JsonProperty("value") TrackValue value) {}

    // --- Unused Callbacks ---
    @Override public void disconnected(MqttDisconnectResponse r) { System.out.println("Disconnected: " + r.getReasonString()); }
    @Override public void mqttErrorOccurred(MqttException e) { System.err.println("Error: " + e.getMessage()); }
    @Override public void deliveryComplete(IMqttToken t) {}
    @Override public void connectComplete(boolean b, String s) {}
    @Override public void authPacketArrived(int i, MqttProperties p) {}
}