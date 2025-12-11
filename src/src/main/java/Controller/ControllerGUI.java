package Controller;

import javafx.animation.RotateTransition;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/**
 * Controller for the Vehicle Dashboard GUI
 * Handles all UI interactions and animations
 */
public class ControllerGUI {

    @FXML private Rectangle carSprite;
    @FXML private Label speedLabel;
    @FXML private Label steeringLabel;
    @FXML private Label emergencyLabel;
    @FXML private Label mineLabel;
    @FXML private Label feedbackLabel;
    @FXML private Slider speedSlider;
    @FXML private ToggleButton sportModeToggle;

    private static final Color CAR_NORMAL_COLOR = Color.web("#1565c0");
    private static final Color CAR_EMERGENCY_COLOR = Color.web("#d32f2f");
    private static final Color CAR_SPORT_COLOR = Color.web("#f57c00");

    @FXML
    public void initialize() {
        System.out.println("Vehicle Controller Dashboard initialized!");

        if (speedSlider != null) {
            speedSlider.setValue(0);
        }

        if (feedbackLabel != null) {
            feedbackLabel.setText("System Ready");
        }

        if (carSprite != null) {
            carSprite.setFill(CAR_NORMAL_COLOR);
        }
    }

    public void shutdown() {
        System.out.println("Shutting down Vehicle Controller...");
    }

    // === SIMULATION METHODS (for testing without MQTT) ===

    public void simulateSpeedChange(int newSpeed) {
        Platform.runLater(() -> {
            if (speedLabel != null) {
                speedLabel.setText("Speed: " + newSpeed);
            }
            if (carSprite != null && newSpeed > 0) {
                TranslateTransition move = new TranslateTransition(Duration.millis(300), carSprite);
                move.setByX(Math.min(newSpeed / 50.0, 20)); // Limite le mouvement
                move.setCycleCount(2);
                move.setAutoReverse(true);
                move.play();
            }
        });
    }

    public void simulateSteerChange(float steer) {
        Platform.runLater(() -> {
            if (steeringLabel != null) {
                steeringLabel.setText(String.format("Steering: %.2f", steer));
            }
            if (carSprite != null) {
                RotateTransition rotate = new RotateTransition(Duration.millis(300), carSprite);
                rotate.setToAngle(steer * 30); // Max 30 degrés
                rotate.play();
            }
        });
    }

    public void simulateEmergency(boolean isActive) {
        Platform.runLater(() -> {
            if (emergencyLabel != null && carSprite != null) {
                if (isActive) {
                    emergencyLabel.setText("Emergency: ON");
                    emergencyLabel.setTextFill(Color.web("#d32f2f"));
                    carSprite.setFill(CAR_EMERGENCY_COLOR);

                    // Animation d'alerte
                    carSprite.setOpacity(0.5);
                    javafx.animation.FadeTransition fade = new javafx.animation.FadeTransition(Duration.millis(500), carSprite);
                    fade.setFromValue(0.5);
                    fade.setToValue(1.0);
                    fade.setCycleCount(4);
                    fade.setAutoReverse(true);
                    fade.play();
                } else {
                    emergencyLabel.setText("Emergency: OFF");
                    emergencyLabel.setTextFill(Color.web("#4caf50"));
                    carSprite.setFill(CAR_NORMAL_COLOR);
                    carSprite.setOpacity(1.0);
                }
            }
        });
    }

    public void simulateMineDrop() {
        Platform.runLater(() -> {
            if (mineLabel != null) {
                mineLabel.setText("Mine: DROPPED");
                mineLabel.setTextFill(Color.web("#ff6f00"));
            }

            if (carSprite != null && carSprite.getParent() instanceof Pane parent) {
                Rectangle mineRect = new Rectangle(12, 12, Color.web("#212121"));
                mineRect.setArcWidth(4);
                mineRect.setArcHeight(4);

                // Position de la mine sous la voiture
                mineRect.setLayoutX(carSprite.getLayoutX() + carSprite.getTranslateX());
                mineRect.setLayoutY(carSprite.getLayoutY() + carSprite.getTranslateY() + 30);

                parent.getChildren().add(mineRect);

                TranslateTransition mineFall = new TranslateTransition(Duration.millis(800), mineRect);
                mineFall.setByY(60);

                javafx.animation.FadeTransition fade = new javafx.animation.FadeTransition(Duration.millis(800), mineRect);
                fade.setFromValue(1.0);
                fade.setToValue(0.2);

                javafx.animation.ParallelTransition parallel = new javafx.animation.ParallelTransition(mineFall, fade);
                parallel.setOnFinished(e -> parent.getChildren().remove(mineRect));
                parallel.play();
            }

            // Reset du label après 1.5 secondes
            new Thread(() -> {
                try {
                    Thread.sleep(1500);
                } catch (InterruptedException e) {
                    e.printStackTrace();
                }
                Platform.runLater(() -> {
                    if (mineLabel != null) {
                        mineLabel.setText("Mine: NONE");
                        mineLabel.setTextFill(Color.web("#616161"));
                    }
                });
            }).start();
        });
    }

    // === FXML EVENT HANDLERS ===

    @FXML
    private void handleUpdateSpeed() {
        if (speedSlider != null) {
            int speed = (int) speedSlider.getValue();
            updateFeedback("⚡ Speed set to " + speed);
            simulateSpeedChange(speed);
            System.out.println("Speed command: " + speed);
        }
    }

    @FXML
    private void handleSportMode() {
        if (sportModeToggle != null) {
            boolean isSportMode = sportModeToggle.isSelected();
            updateFeedback(isSportMode ? "Sport Mode ACTIVATED" : "Sport Mode OFF");

            if (carSprite != null) {
                carSprite.setFill(isSportMode ? CAR_SPORT_COLOR : CAR_NORMAL_COLOR);
            }

            System.out.println("Sport mode: " + isSportMode);
        }
    }

    @FXML
    private void handleLaneLeft() {
        updateFeedback("◀ Changing lane LEFT");
        simulateSteerChange(-0.7f);
        System.out.println("◀ Lane Left command sent");

        // Reset steering après 1 seconde
        new Thread(() -> {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
            simulateSteerChange(0f);
        }).start();
    }

    @FXML
    private void handleLaneRight() {
        updateFeedback("Changing lane RIGHT");
        simulateSteerChange(0.7f);
        System.out.println("Lane Right command sent");

        // Reset steering après 1 seconde
        new Thread(() -> {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
            simulateSteerChange(0f);
        }).start();
    }

    @FXML
    private void handleLightsOff() {
        updateFeedback("Lights turned OFF");
        System.out.println("Lights OFF");
    }

    @FXML
    private void handleLightsSteady() {
        updateFeedback("Lights set to STEADY");
        System.out.println("Lights STEADY");
    }

    @FXML
    private void handleLightsPolice() {
        updateFeedback("Police lights activated!");
        simulateEmergency(true);
        System.out.println("Police mode activated");

        // Désactiver après 3 secondes
        new Thread(() -> {
            try {
                Thread.sleep(3000);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
            simulateEmergency(false);
        }).start();
    }

    @FXML
    private void handleLightsPulse() {
        updateFeedback("Dropping mine...");
        simulateMineDrop();
        System.out.println("Mine dropped!");
    }

    // === HELPER METHODS ===

    private void updateFeedback(String message) {
        Platform.runLater(() -> {
            if (feedbackLabel != null) {
                feedbackLabel.setText(message);
                feedbackLabel.setTextFill(Color.web("#1976d2"));
            }
        });
    }
}