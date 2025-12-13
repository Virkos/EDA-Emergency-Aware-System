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

/**
 * Service that simulates a "mine" hazard on the track.
 * Tracks vehicle positions and triggers an emergency stop if a vehicle triggers a mine.
 */
public class MineService implements MqttCallback {
    private final String configIntentTopic = "MineService/I/";
    private final Map<String, VehicleContext> trackMap = new ConcurrentHashMap<>();
    private final Set<Integer> mineSet = ConcurrentHashMap.newKeySet();
    private final Map<Integer, String> mineSafetyMap = new ConcurrentHashMap<>();
    private final ObjectMapper mapper = new ObjectMapper();
    private final MqttCustomClient client;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    private static class VehicleContext {
        String vehicleId;
        String groupName;
        volatile int lastPosition;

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
        if (topic.equals(configIntentTopic)) {
            JsonNode root = mapper.readTree(mqttMessage.getPayload());
            String messageType = root.path("type").asText("unknown");

            switch (messageType) {
                case "config" -> {
                    GroupConfigPayload config = mapper.treeToValue(root.path("payload"), GroupConfigPayload.class);
                    setupGroups(config);
                }
                case "mine" -> {
                    String targetGroup = root.path("payload").path("target").asText();
                    placeMine(targetGroup);
                }
                default -> System.err.println("Unknown or malformed intent: " + messageType);
            }
            return;
        }

        if (trackMap.containsKey(topic)) {
            handleVehicleMove(mqttMessage, trackMap.get(topic));
        }
    }

    /**
     * Reconfigures the service to track new vehicles for Group 1 and Group 2.
     * Unsubscribes from old vehicle topics to avoid phantom messages.
     * @param config The configuration payload containing vehicle IDs.
     */
    private void setupGroups(GroupConfigPayload config) throws MqttException {
        for (String oldTopic : trackMap.keySet()) {
            try {
                client.client.unsubscribe(oldTopic);
            } catch (MqttException e) {
                // Ignore errors if already unsubscribed
            }
        }
        trackMap.clear();
        registerVehicle("Group1", config.group1());
        registerVehicle("Group2", config.group2());
    }

    private void registerVehicle(String groupName, String vehicleId) throws MqttException {
        String topic = "Anki/Vehicles/U/" + vehicleId + "/E/track";
        VehicleContext context = new VehicleContext(vehicleId, groupName);
        trackMap.put(topic, context);
        client.client.subscribe(topic, 1);
        System.out.println("Registered: " + groupName + " -> " + vehicleId);
    }

    /**
     * Places a virtual mine at the current position of the target group's vehicle.
     * The target vehicle is temporarily immune to this specific mine until it moves away.
     * @param targetGroupName The group name (e.g., "Group1") to target.
     */
    private void placeMine(String targetGroupName) {
        VehicleContext targetVehicle = trackMap.values().stream()
                .filter(ctx -> ctx.groupName.equals(targetGroupName))
                .findFirst()
                .orElse(null);

        if (targetVehicle != null && targetVehicle.lastPosition > 0) {
            int pos = targetVehicle.lastPosition;
            mineSet.add(pos);
            mineSafetyMap.put(pos, targetGroupName);
            System.out.println(">>> MINE PLACED! " + targetGroupName + " at position " + pos);
        } else {
            System.err.println(">>> Cannot place mine: Group " + targetGroupName + " not found or position unknown.");
        }
    }

    /**
     * Processes track updates to detect mine collisions.
     * Updates vehicle position and triggers an emergency if a mine is hit by a non-immune vehicle.
     * @param mqttMessage The MQTT message containing track data.
     * @param ctx         The context of the vehicle sending the message.
     */
    private void handleVehicleMove(MqttMessage mqttMessage, VehicleContext ctx) throws Exception {
        TrackMessage[] messages = mapper.readValue(mqttMessage.getPayload(), TrackMessage[].class);

        if (messages.length > 0) {
            int currentTrackId = messages[0].value().trackId();
            int previousTrackId = ctx.lastPosition;
            ctx.lastPosition = currentTrackId;

            if (previousTrackId != currentTrackId) {
                if (ctx.groupName.equals(mineSafetyMap.get(previousTrackId))) {
                    mineSafetyMap.remove(previousTrackId);
                }
            }

            if (mineSet.contains(currentTrackId)) {
                String safeGroup = mineSafetyMap.get(currentTrackId);
                if (!(ctx.groupName.equals(safeGroup))) {
                    System.out.println("BOOM! " + ctx.groupName + " (" + ctx.vehicleId + ") hit a mine at " + currentTrackId);
                    triggerEmergency(ctx.groupName);
                    mineSet.remove(currentTrackId);
                    mineSafetyMap.remove(currentTrackId);
                }
            }
        }
    }

    /**
     * Triggers the emergency stop for a specific group via their EmergencyService.
     * @param groupName The group to halt.
     */
    private void triggerEmergency(String groupName) {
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

    public static void main(String[] args) throws MqttException, InterruptedException {
        new MineService();
        Thread.currentThread().join();
    }

    public record GroupConfigPayload(
            @JsonProperty("Group1") String group1,
            @JsonProperty("Group2") String group2
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TrackValue(@JsonProperty("trackID") int trackId) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TrackMessage(@JsonProperty("value") TrackValue value) {}

    @Override public void disconnected(MqttDisconnectResponse r) { System.out.println("Disconnected: " + r.getReasonString()); }
    @Override public void mqttErrorOccurred(MqttException e) { System.err.println("Error: " + e.getMessage()); }
    @Override public void deliveryComplete(IMqttToken t) {}
    @Override public void connectComplete(boolean b, String s) {}
    @Override public void authPacketArrived(int i, MqttProperties p) {}
}