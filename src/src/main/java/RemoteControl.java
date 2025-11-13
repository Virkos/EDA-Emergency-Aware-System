import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.Scanner;

import org.eclipse.paho.mqttv5.client.IMqttAsyncClient;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttCallback; // <-- CRITICAL: Import the Callback
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse; // <-- CRITICAL: Import
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttException; // <-- CRITICAL: Import
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties; // <-- CRITICAL: Import

public class RemoteControl {
    private static final String broker = "tcp://10.42.0.1:1883";
    private static final String randID = UUID.randomUUID().toString();
    // Simplified the randID for topic readability
    private static final String simpleID = randID.substring(0, 8);
    private static final String statusTopic = "RemoteControl/U/RemoteControl-" + simpleID + "/E/vehicles";

    private static IMqttAsyncClient client;

    public static void main(String[] args) throws Exception {
        String clientId = "mqtt5-remotecontrol-" + simpleID;
        client = new MqttAsyncClient(broker, clientId, new MemoryPersistence());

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

        client.setCallback(new MqttCallback() {

            @Override
            public void messageArrived(String topic, MqttMessage message) throws Exception {
                // THIS IS WHERE YOU SEE THE RESULTS!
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
                // This is the BEST place to subscribe and publish the "online" state
                // because it will be re-done on every automatic reconnect.
                try {
                    // Publish our "online" state
                    publish(client, statusTopic + "/online", "{\"value\":true}", 1, true);

                    // Subscribe to discovery results
                    client.subscribe("Anki/Hosts/+/E/vehicle/discovered/#", 1);
                    System.out.println("Subscribed to vehicle discoveries.");
                    //Send Bluetooth commands
                    setupBluetooth();

                    // Send ALL subscription intents
                    setupSubscription();

                } catch (Exception e) {
                    System.err.println("Error in post-connection subscribe/publish: " + e.getMessage());
                    e.printStackTrace();
                }
            }

            @Override
            public void disconnected(MqttDisconnectResponse disconnectResponse) {
                System.out.println("Client disconnected: " + disconnectResponse.getReasonString());
            }

            @Override
            public void mqttErrorOccurred(MqttException exception) {
                System.err.println("MQTT Error: " + exception.getMessage());
                exception.printStackTrace();
            }

            // --- Other interface methods (can be left empty) ---
            @Override
            public void deliveryComplete(IMqttToken token) {
                // System.out.println("Delivery complete: " + token.getMessageId());
            }

            @Override
            public void authPacketArrived(int reasonCode, MqttProperties properties) {
                System.out.println("Auth packet arrived. Reason code: " + reasonCode);
            }
        });

        // Connect to the broker
        client.connect(connOpts).waitForCompletion();

        System.out.println("Client started. Press [Enter] to exit.");
        try (Scanner scanner = new Scanner(System.in)) {
            scanner.nextLine();
        }

        // --- Cleanup block ---
        System.out.println("Shutting down client...");

        // Publish "offline" status
        // (The 'Will' handles this too if the program crashes)
        publish(client, statusTopic + "/online", "{\"value\":false}", 1, true);
        Thread.sleep(500); // Give the message time to send

        client.disconnect();
        client.close();
        System.out.println("Client disconnected and closed.");
    }

    public static void publish(IMqttAsyncClient client, String topic, String content, int qos, boolean retained)
            throws Exception {
        MqttMessage message = new MqttMessage(content.getBytes(StandardCharsets.UTF_8));
        message.setQos(qos);
        message.setRetained(retained);
        client.publish(topic, message);
        System.out.println("PUBLISH -> " + topic);
    }
    public static void setupBluetooth() throws Exception {
        String setupHostsMessage = "{ \"type\": \"discover\", \"payload\": { \"value\": true } }";
        publish(client, "Anki/Hosts/U/I", setupHostsMessage, 1, false);
        String setupVehiclesMessage = "{ \"type\": \"connect\", \"payload\": { \"value\": true } }";
        publish(client, "Anki/Vehicles/U/I", setupVehiclesMessage, 1, false);
        Thread.sleep(500);
        System.out.println("Setup vehicles and setting up bluetooth...");
    }

    // Using setupSubscription() to send EVERYTHING
    public static void setupSubscription() throws Exception {
        System.out.println("Sending subscription intents...");
        discover();
        Thread.sleep(500);
        connectSubscription();
        Thread.sleep(500);
        lightsSubscription();
        Thread.sleep(500);
        laneSubscription();
        Thread.sleep(500);
        speedSubscription();
        Thread.sleep(500);
        panicLightsSubscription();
        Thread.sleep(500);
        SpeedControl.setSpeed(1000,1000,simpleID,client);
    }

    public static void discover() throws Exception {
        String discoverMessage = "{\"type\": \"discoverSubscription\", \"payload\": {\"topic\": \"RemoteControl/+/E/hosts/discover\", \"subscribe\": true}}";
        publish(client, "Anki/Hosts/U/I", discoverMessage, 1, false);
    }

    public static void connectSubscription() throws Exception {
        String connectMessage = "{\"type\":\"connectSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/connect/#\",\"subscribe\":true}}";
        publish(client, "Anki/Vehicles/U/I", connectMessage, 1, false);
    }

    public static void lightsSubscription() throws Exception {
        String lightMessage = "{\"type\":\"lightsSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/lights/#\",\"subscribe\":true}}";
        publish(client, "Anki/Vehicles/U/I", lightMessage, 1, false);
    }

    public static void laneSubscription() throws Exception {
        String laneMessage = "{\"type\":\"laneSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/laneChange/#\",\"subscribe\":true}}";
        publish(client, "Anki/Vehicles/U/I", laneMessage, 1, false);
    }

    public static void speedSubscription() throws Exception {
        String speedMessage = "{\"type\":\"speedSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/speed/#\",\"subscribe\":true}}";
        publish(client, "Anki/Vehicles/U/I", speedMessage, 1, false);
    }

    public static void panicLightsSubscription() throws Exception {
        String panicMessage = "{\"type\":\"lightsSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/panic/#\",\"subscribe\":true}}";
        publish(client,"Anki/Vehicles/U/I", panicMessage, 1, false);
    }
}