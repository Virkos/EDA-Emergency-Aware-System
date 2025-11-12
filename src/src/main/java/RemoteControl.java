import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.Scanner;

import org.eclipse.paho.mqttv5.client.IMqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttMessage;

public class RemoteControl {
    private static final String broker = "tcp://10.42.0.1:1883";
    private static final String randID = UUID.randomUUID().toString();
    private static final String statusTopic = "RemoteControl/U/RemoteControl" + randID +"/E/vehicles";

    private static IMqttAsyncClient client;

    public static void main(String[] args) throws Exception {
        String clientId = "mqtt5-" + randID;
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

        client.connect(connOpts).waitForCompletion();
        System.out.println("Connected to broker: " + broker);

        publish(client, statusTopic + "/online", "{\"value\":\"true\"}", 1, true);

        setupSubscription();

    }

    public static void publish(IMqttAsyncClient client, String topic, String content, int qos, boolean retained)
            throws Exception {
        MqttMessage message = new MqttMessage(content.getBytes(StandardCharsets.UTF_8));
        message.setQos(qos);
        message.setRetained(retained);
        client.publish(topic, message);
        System.out.println("Message published");
    }
    public static void setupSubscription() throws Exception {
        discover();
        connectSubscription();
        lightsSubscription();
        laneSubscription();
        speedSubscription();
    }

    public static void discover() throws Exception {
        String discoverMessage = "{\"type\": \"discoverSubscription\", \"payload\": {\"topic\": \"RemoteControl/+/E/hosts/discover\", \"subscribe\": true}}";
        publish(client,"Anki/Hosts/U/I",discoverMessage,1,false);
    }

    public static void connectSubscription() throws Exception {
        String connectMessage = "{\"type\":\"connectSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/connect/#\",\"subscribe\":true}}";
        publish(client,"Anki/Vehicles/U/I",connectMessage,1,false);
    }

    public static void lightsSubscription() throws Exception {
        String lightMessage = "{\"type\":\"lightsSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/lights/#\",\"subscribe\":true}}";
        publish(client,"Anki/Vehicles/U/I",lightMessage,1,false);
    }

    public static void laneSubscription() throws Exception {
        String laneMessage = "{\"type\":\"laneSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/laneChange/#\",\"subscribe\":true}}";
        publish(client,"Anki/Vehicles/U/I",laneMessage,1,false);
    }

    public static void speedSubscription() throws Exception {
        String speedMessage = "{\"type\":\"speedSubscription\",\"payload\":{\"topic\":\"RemoteControl/+/E/vehicles/speed/#\",\"subscribe\":true}}";
        publish(client,"Anki/Vehicles/U/I",speedMessage,1,false);
    }


}
