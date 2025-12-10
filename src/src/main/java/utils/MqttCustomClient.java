package utils;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.Semaphore;

import RemoteControl.RemoteControl;
import org.eclipse.paho.mqttv5.client.*;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;

/**
 * A wrapper around the Eclipse Paho MQTT v5 Async Client.
 * <p>
 * This class handles connection establishment, automatic reconnection,
 * payload encoding, and asynchronous publishing.
 * </p>
 * <h2>Java 21 Feature Usage</h2>
 * <p>
 * This client leverages <strong>Virtual Threads</strong> (Project Loom) via
 * {@link java.lang.Thread#ofVirtual()} to handle publishing tasks.
 * This allows for high-throughput, blocking-style code without consuming
 * OS-level threads for every operation.
 * </p>
 */
public class MqttCustomClient {
    public static final String broker = System.getenv("MQTT_BROKER_URL") != null
            ? System.getenv("MQTT_BROKER_URL")
            :"tcp://10.42.0.1:1883";

    public final String simpleID;
    public final IMqttAsyncClient client;
    private final String statusTopic;

    /**
     * Toggles console output for incoming messages.
     */
    public boolean showDebug;

    /**
     * Semaphore to limit the number of concurrent publish attempts.
     * Even with Virtual Threads, we limit "in-flight" messages to prevent
     * flooding the MQTT client's internal buffer.
     */
    private final Semaphore inflightSlots = new Semaphore(10, true);

    /**
     * Constructs a new MqttCustomClient, initializes the Paho client, and connects to the broker.
     * <p>
     * This constructor blocks until the connection is complete.
     * </p>
     *
     * @throws MqttException        If an error occurs during client creation.
     * @throws InterruptedException If the thread is interrupted while waiting for connection.
     */
    public MqttCustomClient(String type, String uniqueId) throws MqttException, InterruptedException {
        this.simpleID = uniqueId;
        this.statusTopic = type + "/U/"+ type + "-" + simpleID;
        String clientId = type + "-" + simpleID;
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
            }

            @Override
            public void connectComplete(boolean reconnect, String serverURI) {
                System.out.println(reconnect ? "Reconnected" : "Connected" + " to broker: " + serverURI);
                try {
                    publish(statusTopic + "/online", "{\"value\":true}", 1, true);
                    System.out.println("\n--- Client Ready ---");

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

    private void publishAttempt(String topic, String content, int qos, boolean retained) throws MqttException {
        MqttMessage message = new MqttMessage(content.getBytes(StandardCharsets.UTF_8));
        message.setQos(qos);
        message.setRetained(retained);

        client.publish(topic, message).waitForCompletion();
        System.out.println("PUBLISH -> " + topic + " | " + content);
    }

    /**
     * Publishes a message to a topic asynchronously using a Virtual Thread.
     * * @param topic    The destination topic.
     * @param content  The payload string.
     * @param qos      Quality of Service.
     * @param retained Retain flag.
     */
    public void publish(String topic, String content, int qos, boolean retained) {
        // Using Java 21 Virtual Threads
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

    public String getSimpleID() {
        return this.simpleID;
    }

    public void shutdown() {
        try {
            System.out.println("Shutting down client...");
            RemoteControl.setSpeed(0, 2000, this.simpleID, this);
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