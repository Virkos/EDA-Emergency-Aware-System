import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.Scanner;

import org.eclipse.paho.mqttv5.client.*;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttException; // <-- CRITICAL: Import
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties; // <-- CRITICAL: Import

public class SpeedControl {
    public static void publish(IMqttAsyncClient client, String topic, String content, int qos, boolean retained)
            throws Exception {
        MqttMessage message = new MqttMessage(content.getBytes(StandardCharsets.UTF_8));
        message.setQos(qos);
        message.setRetained(retained);
        client.publish(topic, message);
        System.out.println("PUBLISH -> " + topic);
    }
    public static void setSpeed(int velocity, int acceleration, String simpleID, IMqttAsyncClient client) throws Exception {
        String speedTopic = "RemoteControl/" + simpleID + "/E/vehicles/speed";
        String speedMessage = "{ \"velocity\": "+ velocity +", \"acceleration\": " + acceleration +"}";
        publish(client,speedTopic,speedMessage,1,false);
    }
}