package RemoteControl;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Semaphore;

import org.eclipse.paho.mqttv5.client.*;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;

public class MqttCustomClient{
    public static final String broker = "tcp://10.42.0.1:1883";

    public final String simpleID;
    public final IMqttAsyncClient client;
    private final String statusTopic;
    private final Set<String> initializedVehicles = new HashSet<>();

    boolean showDebug;
    private final Semaphore inflightSlots = new Semaphore(10, true);

    // 0 = none, 1 = all, 2 = specific
    private int connectionMode;
    final int NONE = 0;
    final int ALL = 1;
    final int SPECIFIC = 2;
    private String nextVehicleIdToConnect;

    public void setConnectionMode(int connectionMode) {
        if (connectionMode == ALL || connectionMode == NONE) {
            this.connectionMode = connectionMode;
        } else if (connectionMode == SPECIFIC) {
            System.err.println("Specific connection mode requires vehicleId");
        } else {
            System.err.println("Unknown connection mode");
        }
    }

    public void setConnectionMode(int connectionMode, String nextVehicleIdToConnect) {
        if (connectionMode == SPECIFIC) {
            this.connectionMode = connectionMode;
            this.nextVehicleIdToConnect = nextVehicleIdToConnect;
        } else {
            System.err.println("This mode does not support vehicleId");
        }
    }

    public Set<String> getInitializedVehicles() {
        return initializedVehicles;
    }

    public void removeInitializedVehicle(String vehicleID) {
        initializedVehicles.remove(vehicleID);
    }

    public MqttCustomClient() throws MqttException, InterruptedException {
        this.simpleID = UUID.randomUUID().toString().substring(0, 8);
        this.statusTopic = "RemoteControl/U/RemoteControl.RemoteControl-" + simpleID + "/E/vehicles";
        String clientId = "mqtt5-remote-control-" + simpleID;
        this.client = new MqttAsyncClient(broker, clientId, new MemoryPersistence());
        MqttConnectionOptions connOpts = getMqttConnectionOptions();
        client.setCallback(new MqttCallback() {
            @Override
            public void messageArrived(String topic, MqttMessage message) {
                if (showDebug) {
                    String payload = new String(message.getPayload(), StandardCharsets.UTF_8);
                    System.out.println("----------------------------------------");
                    System.out.println("  Message Received!");
                    System.out.println("  Topic: " + topic);
                    System.out.println("  Payload: " + payload);
                    System.out.println("----------------------------------------");
                }
                try {
                    if (topic.startsWith("Anki/Hosts/") && topic.contains("/E/vehicle/discovered/")) {
                        String[] parts = topic.split("/");
                        String vehicleId = parts[parts.length - 1];

                        if (connectionMode == ALL && !initializedVehicles.contains(vehicleId)) {
                            System.out.println(">>> New vehicle discovered: " + vehicleId + ". Connecting and setting up...");

                            // Call the new all-in-one setup method
                            RemoteControl.setupVehicle(MqttCustomClient.this, vehicleId);

                            initializedVehicles.add(vehicleId);
                        } else if (connectionMode == SPECIFIC && vehicleId.equals(nextVehicleIdToConnect)) {
                            System.out.println(">>> Connecting target vehicle: " + vehicleId);
                            RemoteControl.setupVehicle(MqttCustomClient.this, vehicleId);
                            initializedVehicles.add(vehicleId);
                            connectionMode = NONE;
                        } else if (initializedVehicles.contains(vehicleId)) {
                            System.out.println(">>> Vehicle lost connection: " + vehicleId + ". Reconnecting...");
                            RemoteControl.setupVehicle(MqttCustomClient.this, vehicleId);
                        }
                    }
                } catch (Exception e) {
                    System.err.println("Failed to set up subscriptions for vehicle: " + e.getMessage());
                }
            }

            @Override
            public void connectComplete(boolean reconnect, String serverURI) {
                System.out.println(reconnect ? "Reconnected" : "Connected" + " to broker: " + serverURI);
                try {
                    publish(statusTopic + "/online", "{\"value\":true}", 1, true);
                    client.subscribe("Anki/Hosts/+/+/E/vehicle/discovered/#", 1);
                    System.out.println("Subscribed to vehicle discoveries.");

                    // The connect command will be sent *per vehicle*.
                    //By default, discovery is enabled on start
                    startDiscovery();

                    System.out.println("\n--- Client Ready ---");
                    System.out.println("Type 'speed 500', 'stop', 'lane 300 0 -20', or 'exit'\n");

                } catch (Exception e) {
                    System.err.println("Error in post-connection setup: " + e.getMessage());
                    e.printStackTrace();
                }
            }

            @Override
            public void disconnected(MqttDisconnectResponse disconnectResponse) { /* ... */ }

            @Override
            public void mqttErrorOccurred(MqttException exception) { /* ... */ }

            @Override
            public void deliveryComplete(IMqttToken token) { /* ... */ }

            @Override
            public void authPacketArrived(int reasonCode, MqttProperties properties) { /* ... */ }
        });
        client.connect(connOpts).waitForCompletion();
    }

    private MqttConnectionOptions getMqttConnectionOptions() {
        MqttConnectionOptions connOpts = new MqttConnectionOptions();
        connOpts.setCleanStart(true);
        connOpts.setSessionExpiryInterval(0L);
        connOpts.setAutomaticReconnect(true);

        String lastWillTopic = statusTopic + "/online";
        String lastWillMessage = "{\"value\":false}";
        MqttMessage will = new MqttMessage(lastWillMessage.getBytes(StandardCharsets.UTF_8));
        will.setQos(1);
        will.setRetained(true);
        connOpts.setWill(lastWillTopic, will);
        return connOpts;
    }

    // Bluetooth discovery
    public void startDiscovery() {
        String setupHostsMessage = "{ \"type\": \"discover\", \"payload\": { \"value\": true } }";
        publish("Anki/Hosts/U/I", setupHostsMessage, 1, false);
        // We removed the "connect: true" from here
        System.out.println("Sent discover on command to host.");
    }

    public void stopDiscovery() {
        String setupHostsMessage = "{ \"type\": \"discover\", \"payload\": { \"value\": false } }";
        publish("Anki/Hosts/U/I", setupHostsMessage, 1, false);
        System.out.println("Sent discover off command to host.");
    }

    private void publishAttempt(String topic, String content, int qos, boolean retained) throws MqttException {
        MqttMessage message = new MqttMessage(content.getBytes(StandardCharsets.UTF_8));
        message.setQos(qos);
        message.setRetained(retained);

        IMqttToken token = client.publish(topic, message);
        // Wait until we know it worked
        token.waitForCompletion();
        System.out.println("PUBLISH -> " + topic + " | " + content);
    }
    public void publish(String topic, String content, int qos, boolean retained) {
        Thread.ofVirtual().start(() -> {
            if (!client.isConnected()) {
                System.err.println(">>> Abort (Client disconnected) : " + topic);
                return;
            }
            try {
                inflightSlots.acquire();
                publishAttempt(topic, content, qos, retained);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (MqttException e) {
                System.err.println("Publishing on " + topic + ": " + e.getMessage());
            } finally {
                inflightSlots.release();
            }
        });
    }

    public IMqttAsyncClient getClient() {
        return this.client;
    }

    public String getSimpleID() {
        return this.simpleID;
    }

    public void shutdown() {
        try {
            System.out.println("Shutting down client...");
            RemoteControl.setSpeed(0, 2000, this.simpleID, this);
            RemoteControl.disconnectAllVehicles(this);
            publish(statusTopic + "/online", "{\"value\":false}", 1, true);
            Thread.sleep(500);
            client.disconnect();
            client.close();
            System.out.println("Client disconnected and closed.");
        } catch (Exception e) {
            System.err.println("Error during shutdown: " + e.getMessage());
        }
    }
}