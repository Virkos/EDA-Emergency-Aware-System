import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.eclipse.paho.mqttv5.client.*;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;

public class MqttCustomClient {
    public static final String broker = "tcp://10.42.0.1:1883";


    public final String simpleID;
    public final IMqttAsyncClient client;

    // The status topic is also unique to this client instance
    private final String statusTopic;

    public MqttCustomClient() throws MqttException, InterruptedException {
        this.simpleID = UUID.randomUUID().toString().substring(0, 8);
        this.statusTopic = "RemoteControl/U/RemoteControl-" + simpleID + "/E/vehicles";
        String clientId = "mqtt5-remote-control-" + simpleID;

        this.client = new MqttAsyncClient(broker, clientId, new MemoryPersistence());

        MqttConnectionOptions connOpts = getMqttConnectionOptions();

        client.setCallback(new MqttCallback() {
            @Override
            public void messageArrived(String topic, MqttMessage message) {
                String payload = new String(message.getPayload(), StandardCharsets.UTF_8);
                System.out.println("----------------------------------------");
                System.out.println("  Message Received!");
                System.out.println("  Topic: " + topic);
                System.out.println("  Payload: " + payload);
                System.out.println("----------------------------------------");
            }

            @Override
            public void connectComplete(boolean reconnect, String serverURI) {
                System.out.println(reconnect ? "Reconnected" : "Connected" + " to broker: " + serverURI);
                try {
                    publish(client, statusTopic + "/online", "{\"value\":true}", 1, true);
                    client.subscribe("Anki/Hosts/+/E/vehicle/discovered/#", 1);
                    System.out.println("Subscribed to vehicle discoveries.");

                    // Send setup commands
                    setupBluetooth();
                    RemoteControl.setupSubscription(client);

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

    // This method is now part of the client
    public void setupBluetooth() throws Exception {
        String setupHostsMessage = "{ \"type\": \"discover\", \"payload\": { \"value\": true } }";
        publish(client, "Anki/Hosts/U/I", setupHostsMessage, 1, false);
        String setupVehiclesMessage = "{ \"type\": \"connect\", \"payload\": { \"value\": true } }";
        publish(client, "Anki/Vehicles/U/I", setupVehiclesMessage, 1, false);
        Thread.sleep(500);
        System.out.println("Setup vehicles and setting up bluetooth...");
    }

    // This publishes method is now non-static
    public void publish(IMqttAsyncClient client, String topic, String content, int qos, boolean retained) throws MqttException {
        MqttMessage message = new MqttMessage(content.getBytes(StandardCharsets.UTF_8));
        message.setQos(qos);
        message.setRetained(retained);
        client.publish(topic, message);
        System.out.println("PUBLISH -> " + topic + " | " + content);
    }

    // This method lets Main.java get the client and simpleID
    public IMqttAsyncClient getClient() {
        return this.client;
    }

    public String getSimpleID() {
        return this.simpleID;
    }

    // This method cleanly shuts down the client
    public void shutdown() {
        try {
            System.out.println("Shutting down client...");
            publish(client, statusTopic + "/online", "{\"value\":false}", 1, true);
            Thread.sleep(500); // Give the message time to send
            client.disconnect();
            client.close();
            System.out.println("Client disconnected and closed.");
        } catch (Exception e) {
            System.err.println("Error during shutdown: " + e.getMessage());
        }
    }
}