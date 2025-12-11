package Controller;

import Controller.ControllerListener;
import Controller.ControllerService;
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

/**
 * Controller class for the Controller JavaFX GUI.
 * <p>
 * This class handles the graphical representation of the vehicle's state.
 * It receives updates via the {@link ControllerListener} interface from the {@link ControllerService},
 * ensuring a decoupled architecture where the GUI does not directly handle MQTT callbacks.
 * </p>
 */
public class ControllerGUI implements ControllerListener {

    private final Stage stage;
    private Rectangle carSprite;
    private Label speedLabel;
    private Label steeringLabel;
    private Label emergencyLabel;
    private Label mineLabel;
    private ControllerService service;

    private final ControllerService controllerService;

    /**
     * Initializes the Controller GUI.
     *
     * @param stage The primary stage for this application.
     */
    public ControllerGUI(Stage stage) {
        this.stage = stage;
        initUI();
        // Initialize the service and pass this GUI as the listener
        this.controllerService = new ControllerService(this);
    }
    public void setService(ControllerService service) {
        this.service = service;
    }
    /**
     * Sets up the user interface elements and layout.
     */
    private void initUI() {
        // Car animation zone
        carSprite = new Rectangle(40, 20, Color.DARKBLUE);

        StackPane carPane = new StackPane(carSprite);
        carPane.setPrefHeight(300);
        carPane.setStyle("-fx-background-color: lightgrey; -fx-border-color: black;");

        // Info zone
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

        // Ensure service shutdown on window close
        stage.setOnCloseRequest(event -> {
            if (controllerService != null) {
                controllerService.shutdown();
            }
            Platform.exit();
            System.exit(0);
        });
    }

    // --- ControllerListener Implementation ---

    @Override
    public void onSpeedChanged(int newSpeed) {
        Platform.runLater(() -> {
            speedLabel.setText("Speed: " + newSpeed);
            // Simple animation for speed effect
            TranslateTransition move = new TranslateTransition(Duration.millis(200), carSprite);
            move.setByX(newSpeed / 100.0); // Adjust scaling as needed
            move.play();
        });
    }

    @Override
    public void onSteerChanged(float steer) {
        Platform.runLater(() -> {
            steeringLabel.setText(String.format("Steering: %.2f", steer));
            RotateTransition rotate = new RotateTransition(Duration.millis(200), carSprite);
            rotate.setToAngle(steer * 45); // Assuming steer is -1 to 1, max 45 degrees tilt
            rotate.play();
        });
    }

    @Override
    public void onEmergencyTriggered(boolean isActive) {
        Platform.runLater(() -> {
            // Toggle or set emergency state visual
            if (emergencyLabel.getText().contains("OFF")) {
                emergencyLabel.setText("Emergency: ON");
                carSprite.setFill(Color.RED);
            } else {
                emergencyLabel.setText("Emergency: OFF");
                carSprite.setFill(Color.DARKBLUE);
            }
        });
    }

    @Override
    public void onMineDropped() {
        Platform.runLater(() -> {
            mineLabel.setText("Mine: DROPPED");

            // Mine animation
            Rectangle mineRect = new Rectangle(10, 10, Color.BLACK);
            // Add mine to the parent pane of carSprite (StackPane)
            if (carSprite.getParent() instanceof Pane parent) {
                parent.getChildren().add(mineRect);
                TranslateTransition mineFall = new TranslateTransition(Duration.millis(500), mineRect);
                mineFall.setByY(50);
                mineFall.setOnFinished(e -> parent.getChildren().remove(mineRect));
                mineFall.play();
            }

            // Reset label after a short delay
            new Thread(() -> {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    e.printStackTrace();
                }
                Platform.runLater(() -> mineLabel.setText("Mine: NONE"));
            }).start();
        });
    }
}