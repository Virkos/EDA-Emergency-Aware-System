package Controller.GUI;

import javafx.animation.RotateTransition;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.util.Duration;
import utils.MqttCustomClient;

public class ControllerGUI {

    private Stage stage;
    private Rectangle carSprite;
    private Label speedLabel;
    private Label steeringLabel;
    private Label emergencyLabel;
    private Label mineLabel;

    private MqttCustomClient client;

    public ControllerGUI(Stage stage) {
        this.stage = stage;
        initUI();
        //connectMQTT();
    }

    private void initUI() {
        // Zone animation voiture
        carSprite = new Rectangle(40, 20, Color.DARKBLUE);

        StackPane carPane = new StackPane(carSprite);
        carPane.setPrefHeight(300);
        carPane.setStyle("-fx-background-color: lightgrey; -fx-border-color: black;");

        // Zone info
        speedLabel = new Label("Speed: 0");
        steeringLabel = new Label("Steering: 0");
        emergencyLabel = new Label("Emergency: OFF");
        mineLabel = new Label("Mine: NONE");

        VBox infoBox = new VBox(10, speedLabel, steeringLabel, emergencyLabel, mineLabel);
        infoBox.setStyle("-fx-padding: 10; -fx-background-color: #f0f0f0;");

        BorderPane root = new BorderPane();
        root.setCenter(carPane);
        root.setBottom(infoBox);

        Scene scene = new Scene(root, 500, 400);
        stage.setScene(scene);
        stage.setTitle("Controller GUI");
        stage.show();
    }

//    private void connectMQTT() {
//        try {
//            client = new MqttClient("tcp://localhost:1883", MqttClient.generateClientId());
//            client.connect();
//            client.subscribe("controller/data", (topic, msg) -> {
//                String payload = new String(msg.getPayload());
//                JSONObject json = new JSONObject(payload);
//
//                double speed = json.optDouble("speed", 0);
//                double steering = json.optDouble("steering", 0);
//                boolean emergency = json.optBoolean("emergency", false);
//                boolean mine = json.optBoolean("mine", false);
//
//                Platform.runLater(() -> updateGUI(speed, steering, emergency, mine));
//            });
//        } catch (MqttException e) {
//            e.printStackTrace();
//        }
//    }

    private void updateGUI(double speed, double steering, boolean emergency, boolean mine) {
        speedLabel.setText("Speed: " + String.format("%.1f", speed));
        steeringLabel.setText("Steering: " + String.format("%.1f", steering));
        emergencyLabel.setText("Emergency: " + (emergency ? "ON" : "OFF"));
        mineLabel.setText("Mine: " + (mine ? "DROPPED" : "NONE"));

        // Animation voiture
        TranslateTransition move = new TranslateTransition(Duration.millis(200), carSprite);
        move.setByX(speed); // vitesse simple
        move.play();

        RotateTransition rotate = new RotateTransition(Duration.millis(200), carSprite);
        rotate.setToAngle(steering);
        rotate.play();

        if (emergency) {
            carSprite.setFill(Color.RED);
        } else {
            carSprite.setFill(Color.DARKBLUE);
        }

        if (mine) {
            // petite animation mine
            Rectangle mineRect = new Rectangle(10, 10, Color.BLACK);
            ((Pane) carSprite.getParent()).getChildren().add(mineRect);
            TranslateTransition mineFall = new TranslateTransition(Duration.millis(500), mineRect);
            mineFall.setByY(50);
            mineFall.setOnFinished(e -> ((Pane) carSprite.getParent()).getChildren().remove(mineRect));
            mineFall.play();
        }
    }
}
