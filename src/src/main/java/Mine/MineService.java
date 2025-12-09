package Mine;

import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;
import utils.MqttCustomClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.HashSet;
import java.util.Scanner;

public class MineService implements MqttCallback {
    private final String configIntentTopic = "MineService/I/";
    private int lastPosition;
    private final HashSet<Integer> mineHashSet = new HashSet<>();
    private final ObjectMapper mapper = new ObjectMapper();
    private final MqttCustomClient client;
    public MineService() throws MqttException, InterruptedException {
        this.client = new MqttCustomClient("MineService","mine");
        client.client.setCallback(this);
        client.client.subscribe(configIntentTopic,1);
        client.client.subscribe("Anki/Vehicles/U/B75C320F/E/track",1); //testing only
    }

    @Override
    public void disconnected(MqttDisconnectResponse mqttDisconnectResponse) {
        System.out.println("Disconnected: " + mqttDisconnectResponse.getReasonString());
    }

    @Override
    public void mqttErrorOccurred(MqttException e) {
    System.err.println("MqttErrorOccurred: " + e.getMessage());
    }

    @Override
    public void messageArrived(String topic, MqttMessage mqttMessage) throws Exception {
        if (!topic.equals(configIntentTopic)) {
            // Conversion du payload (byte[]) en arbre JSON
            JsonNode rootNode = mapper.readTree(mqttMessage.getPayload());

            // 1. On vérifie que c'est bien un tableau et qu'il n'est pas vide
            if (rootNode.isArray() && rootNode.size() > 0) {

                // 2. On récupère le premier élément du tableau
                JsonNode firstElement = rootNode.get(0);

                // 3. On navigue vers "value" puis "trackID"
                // On utilise .path() au lieu de .get() pour éviter les NullPointerException si le champ manque
                JsonNode trackIdNode = firstElement.path("value").path("trackID");

                // 4. On vérifie si la valeur existe avant de l'extraire
                if (!trackIdNode.isMissingNode()) {
                    int trackId = trackIdNode.asInt();
                    //System.out.println("Track ID trouvé : " + trackId);
                    this.lastPosition = trackId;
                    if (mineHashSet.contains(trackId)) {
                        client.publish("EmergencyGUI/U/Group1/E/","true",1,false);
                        new Thread(() -> {
                            try {
                                Thread.sleep(1000);
                                client.publish("EmergencyGUI/U/Group1/E/","false",1,false);
                            } catch (InterruptedException e) {
                                throw new RuntimeException(e);
                            }
                        }).start();
                        mineHashSet.remove(trackId);
                    }
        }
    }
        }

    }

    @Override
    public void deliveryComplete(IMqttToken iMqttToken) {

    }

    @Override
    public void connectComplete(boolean b, String s) {

    }

    @Override
    public void authPacketArrived(int i, MqttProperties mqttProperties) {

    }

    public static void main(String[] args) throws MqttException, InterruptedException {
        MineService mine = new MineService();
        Scanner scanner = new Scanner(System.in);
        while (true) {
            System.out.println("Type \"Mine\" to lay a mine");
           String userInput = scanner.nextLine();
           if (userInput.equals("Mine")) {
               mine.mineHashSet.add(mine.lastPosition);
           }
        }

    }
}
