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

public class MqttClient {
    private IMqttAsyncClient client;

    public MqttClient(String broker, String clientId) throws MqttException {
        client = new MqttAsyncClient(broker, clientId, new MemoryPersistence());
    }
    // Connects to the MQTT Broker with the given connection options and callback
    public void connect(MqttConnectionOptions options, MqttCallback callback) throws MqttException {
        client.setCallback(callback);
        client.connect(options).waitForCompletion();
    }
    // Publishes the message to a specific topic
    public void publish(IMqttAsyncClient client, String topic, String content, int qos, boolean retained) throws MqttException {
        MqttMessage message = new MqttMessage(content.getBytes(StandardCharsets.UTF_8));
        message.setQos(qos);
        message.setRetained(retained);
        client.publish(topic, message);
        System.out.println("PUBLISH -> " + topic);
    }
    // Subscribes to a specific topic
    public void subscribe(IMqttAsyncClient client, String topic, int qos, boolean retained) throws MqttException {
        client.subscribe(topic, qos);
        System.out.println("SUBSCRIBE -> " + topic);
    }
    // Disconnects from the broker and releases all ressources
    public void disconnet() throws MqttException {
        client.disconnect();
        client.close();

        //
    }
}