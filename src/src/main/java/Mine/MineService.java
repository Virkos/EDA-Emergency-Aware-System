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

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class MineService implements MqttCallback {
    private final String configIntentTopic = "MineService/I/";

    // Key = MQTT Topic string, Value = The Context (ID, Group, Position)
    private final Map<String, VehicleContext> trackMap = new ConcurrentHashMap<>();

    // Use a Thread-Safe Set
    private final Set<Integer> mineSet = ConcurrentHashMap.newKeySet();

    private final ObjectMapper mapper = new ObjectMapper();
    private final MqttCustomClient client;

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    // Inner class to hold the state of one vehicle
    private static class VehicleContext {
        String vehicleId;
        String groupName;
        volatile int lastPosition; // Dynamic position

        public VehicleContext(String vehicleId, String groupName) {
            this.vehicleId = vehicleId;
            this.groupName = groupName;
            this.lastPosition = 0;
        }
    }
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
        if (trackMap.containsKey(topic)) {
            handleVehicleMove(mqttMessage, trackMap.get(topic));
        }
    }

    // --- BUSINESS LOGIC ---

    private void setupGroups(GroupConfigPayload config) throws MqttException {
        // 1. Unsubscribe from old topics to prevent ghost messages
        for (String oldTopic : trackMap.keySet()) {
            try {
                client.client.unsubscribe(oldTopic);
            } catch (MqttException e) {
                // Ignore errors if already unsubscribed
            }
        }
        trackMap.clear();

        // 2. Register new ones
        registerVehicle("Group1", config.group1());
        registerVehicle("Group2", config.group2());
    }

    private void registerVehicle(String groupName, String vehicleId) throws MqttException {
        String topic = "Anki/Vehicles/U/" + vehicleId + "/E/track";
        VehicleContext context = new VehicleContext(vehicleId, groupName);

        // Store in Map: Topic -> Context
        trackMap.put(topic, context);

        // Subscribe
        client.client.subscribe(topic, 1);
        System.out.println("Registered: " + groupName + " -> " + vehicleId);
    }

    private void placeMine(int groupNumber) {
        String targetGroupName = "Group" + groupNumber; // "Group1" or "Group2"

        // Find the context that matches this group name
        VehicleContext targetVehicle = trackMap.values().stream()
                .filter(ctx -> ctx.groupName.equals(targetGroupName))
                .findFirst()
                .orElse(null);

        if (targetVehicle != null && targetVehicle.lastPosition > 0) {
            mineSet.add(targetVehicle.lastPosition);
            System.out.println(">>> MINE PLACED! " + targetGroupName + " at position " + targetVehicle.lastPosition);
        } else {
            System.err.println(">>> Cannot place mine: Group " + groupNumber + " not found or position unknown.");
        }
    }

    private void handleVehicleMove(MqttMessage mqttMessage, VehicleContext ctx) throws Exception {
        TrackMessage[] messages = mapper.readValue(mqttMessage.getPayload(), TrackMessage[].class);

        if (messages.length > 0) {
            int trackId = messages[0].value().trackId();

            // Update the position inside the context object
            ctx.lastPosition = trackId;

            // Check for mines
            if (mineSet.contains(trackId)) {
                System.out.println("BOOM! " + ctx.groupName + " (" + ctx.vehicleId + ") hit a mine at " + trackId);

                // Pass the groupName directly from the context
                triggerEmergency(ctx.groupName);

                mineSet.remove(trackId);
            }
        }
    }

    private void triggerEmergency(String groupName) {
        // Construct topic dynamically using the string
        String topic = "EmergencyGUI/U/" + groupName + "/E/";

        try {
            client.publish(topic, "true", 1, false);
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