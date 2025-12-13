package RemoteControl;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import utils.MqttCustomClient;

import javax.sound.sampled.*;
import java.io.IOException;
import java.net.URL;
import java.util.Random;

/**
 * Controller class for the Remote Control GUI, handling all user interactions
 * and visual updates related to speed, lights, and lane changes.
 * <p>
 * It manages the connection status display and translates UI actions into
 * actual MQTT commands via the {@link RemoteControl} utility.
 * </p>
 */
public class RemoteControlGUI {

    /** The slider component used to select the desired vehicle speed. */
    @FXML
    private Slider speedSlider;

    /** The label displaying the current speed value selected by the slider. */
    @FXML
    private Label speedValueLabel;

    /** The rectangular shape that visually represents the current speed (the 'fill' of the gauge). */
    @FXML
    private Rectangle speedGauge;

    /** The circular indicator for the MQTT connection status. */
    @FXML
    private Circle connectionLed;

    /** Button to confirm and send the currently selected speed to the vehicle. */
    @FXML
    private Button updateSpeed;

    /** Toggle button for activating/deactivating 'Sport Mode'. */
    @FXML
    private ToggleButton sportModeToggle;

    /** Button to trigger a lane change to the left. */
    @FXML
    private Button leftButton;

    /** Reference to the main window background.*/
    @FXML
    private VBox rootVBox;

    /** Button to trigger a lane change to the right. */
    @FXML
    private Button rightButton;

    private MqttCustomClient client;
    private String simpleID;
    private Clip clip;

    /** The maximum height of the visual speed gauge rectangle (matching FXML: 200.0). */
    private static final double MAX_GAUGE_HEIGHT = 200.0;

    /** The maximum speed value allowed by the slider and the system (1000.0 mm/s). */
    private static final double MAX_SPEED = 1000.0;

    /** The starting Y position of the gauge fill (matching Pane height), used for making the rectangle rise upwards. */
    private static final double GAUGE_START_Y = 200.0;

    /**
     * Initializes the controller after its root element has been completely processed.
     * Sets up a listener for the {@code speedSlider} to dynamically update the
     * speed label, the gauge height, and the gauge color in real-time.
     */
    @FXML
    public void initialize() {
        // Initialization of the speed gauge logic
        speedSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            int currentSpeed = newVal.intValue();
            speedValueLabel.setText(String.valueOf(currentSpeed));

            double ratio = newVal.doubleValue() / MAX_SPEED;
            double newHeight = ratio * MAX_GAUGE_HEIGHT;
            speedGauge.setHeight(newHeight);

            // Adjust Y position to make the gauge rise upwards
            speedGauge.setLayoutY(GAUGE_START_Y - newHeight);

            // Gauge color change logic (Green -> Orange -> Red)
            if (currentSpeed > 800) {
                speedGauge.setStyle("-fx-fill: red; -fx-effect: dropshadow(gaussian, red, 8, 0.4, 0, 0);");
            } else if (currentSpeed > 500) {
                speedGauge.setStyle("-fx-fill: orange; -fx-effect: dropshadow(gaussian, orange, 8, 0.4, 0, 0);");
            } else {
                speedGauge.setStyle("-fx-fill: #00ff00; -fx-effect: dropshadow(gaussian, #00ff00, 8, 0.4, 0, 0);");
            }
        });

        // Initialize the Slider value
        speedSlider.setValue(0);
        //Check the status every 2 seconds
        Timeline connectionChecker = new Timeline(
                new KeyFrame(Duration.seconds(2), event -> checkConnectionStatus())
        );
        connectionChecker.setCycleCount(Timeline.INDEFINITE);
        connectionChecker.play();
    }

    /**
     * Sets the MQTT client and extracts the simple ID for use in control commands.
     * This method must be called after the FXML is loaded.
     * @param client The connected MQTT client instance.
     */
    public void setMqttClient(MqttCustomClient client) {
        this.client = client;
        this.simpleID = client.getSimpleID();
        checkConnectionStatus();
    }

    public MqttCustomClient getClient() {
        return this.client;
    }

    /**
     * Updates the color of the connection status LED based on the MQTT client's state.
     * Displays LIMEGREEN if connected, RED otherwise.
     */
    private void checkConnectionStatus() {
        if (client != null && client.client.isConnected()) {
            connectionLed.setFill(Color.LIMEGREEN);
        } else {
            connectionLed.setFill(Color.RED);
        }
    }

    /**
     * Animates the speed gauge height smoothly over a short duration.
     * This is an optimistic UI update that occurs before the vehicle's state is confirmed.
     * @param newValue The target speed value (0-1000) to reflect on the gauge.
     */
    private void animateGauge(double newValue) {
        double max = 1000.0;
        double gaugeHeight = 200.0;

        double targetHeight = (newValue / max) * gaugeHeight;
        double startHeight = speedGauge.getHeight();

        javafx.animation.Timeline timeline = new javafx.animation.Timeline(
                new javafx.animation.KeyFrame(
                        javafx.util.Duration.ZERO,
                        new javafx.animation.KeyValue(speedGauge.heightProperty(), startHeight),
                        new javafx.animation.KeyValue(speedGauge.layoutYProperty(), 210 - startHeight)
                ),
                new javafx.animation.KeyFrame(
                        javafx.util.Duration.millis(250),
                        new javafx.animation.KeyValue(speedGauge.heightProperty(), targetHeight),
                        new javafx.animation.KeyValue(speedGauge.layoutYProperty(), 210 - targetHeight)
                )
        );

        timeline.setCycleCount(1);
        timeline.play();
    }

    // --- GAMEPAD INTERFACE METHODS ---

    /**
     * Updates the speed slider from an external source (Gamepad) and triggers the command.
     * @param speed The target speed.
     */
    public void setSpeedFromGamepad(double speed) {
        // Clamp value between 0 and MAX_SPEED
        double clampedSpeed = Math.max(0, Math.min(speed, MAX_SPEED));
        speedSlider.setValue(clampedSpeed);
        handleUpdateSpeed();
    }

    /**
     * Triggers an emergency stop (sets speed to 0) and updates the UI.
     */
    public void triggerEmergencyStop() {
        speedSlider.setValue(0);
        handleUpdateSpeed();
        System.out.println(">>> GUI: Emergency Stop Triggered by Gamepad");
    }

    /**
     * Handles the action of the "SET SPEED" button.
     * Reads the current slider value, updates the UI, and sends the speed command
     * via the {@link RemoteControl} utility.
     */
    @FXML
    void handleUpdateSpeed() {
        if (client == null) {
            System.out.println("Error: No MQTT connection");
            return;
        }
        double value = speedSlider.getValue();
        speedValueLabel.setText(String.valueOf((int) value));
        animateGauge(value);

        int velocity = (int) value;
        int acceleration = sportModeToggle.isSelected() ? 1000 : 300;

        RemoteControl.setSpeed(velocity, acceleration, simpleID, client);
    }

    /**
     * Handles the action when the 'Sport Mode' toggle button is activated or deactivated.
     * **Restores original multimedia and background change logic.**
     *
     * @throws UnsupportedAudioFileException If the audio file format is not supported.
     * @throws IOException If an I/O error occurs while reading the audio or image file.
     * @throws LineUnavailableException If a line cannot be opened because it is unavailable.
     */
    @FXML
    private void handleSportMode() throws UnsupportedAudioFileException, IOException, LineUnavailableException {
        if (sportModeToggle.isSelected()) {
            System.out.println("Sport Mode: ON");

            Random rand = new Random();
            if (rand.nextFloat() > 0.8) {
                String imagePath = "/sport-mode-2.png";
                var resource = getClass().getResource(imagePath);

                if (resource != null) {
                    Image image = new Image(resource.toExternalForm());
                    BackgroundSize size = new BackgroundSize(100, 100, true, true, false, true);
                    BackgroundImage bgImage = new BackgroundImage(
                            image,
                            BackgroundRepeat.NO_REPEAT,
                            BackgroundRepeat.NO_REPEAT,
                            BackgroundPosition.CENTER,
                            size
                    );

                    rootVBox.setBackground(new Background(bgImage));
                } else {
                    // Fallback to Red if image missing
                    rootVBox.setBackground(new Background(new BackgroundFill(Color.web("#f03e3e"), null, null)));
                }

                if (clip == null || !clip.isOpen()) {
                    URL soundUrl = getClass().getResource("/sport-mode.wav");
                    if (soundUrl != null) {
                        AudioInputStream audioInputStream = AudioSystem.getAudioInputStream(soundUrl);
                        clip = AudioSystem.getClip();
                        clip.open(audioInputStream);
                        clip.loop(Clip.LOOP_CONTINUOUSLY);
                        clip.start();
                    }
                }
            } else {
                rootVBox.setBackground(new Background(new BackgroundFill(Color.web("#f03e3e"), null, null)));
            }

        } else {
            if (clip != null && clip.isRunning()) {
                clip.stop();
                clip.close();
            }
            System.out.println("Sport Mode: OFF");
            rootVBox.setBackground(new Background(new BackgroundFill(Color.web("#0d121c"), null, null)));
        }
    }

    /**
     * Handles the action of the 'LEFT' lane change button.
     * Sends a lane change command (offset -15) via MQTT.
     */
    @FXML
    public void handleLaneLeft() {
        if (client == null) return;
        RemoteControl.laneChange(300,300,-15,0, simpleID, client);
    }

    /**
     * Handles the action of the 'RIGHT' lane change button.
     * Sends a lane change command (offset +15) via MQTT.
     */
    @FXML
    public void handleLaneRight() {
        if (client == null) return;
        RemoteControl.laneChange(300,300,15,0, simpleID, client);
    }

    /**
     * Handles the action for the 'OFF' light preset button.
     * Delegates to {@link RemoteControl#applyLightPreset} to turn off all lights.
     */
    @FXML
    public void handleLightsOff() {
        RemoteControl.applyLightPreset("off",simpleID,client);
    }

    /**
     * Handles the action for the 'STEADY' light preset button.
     * Delegates to {@link RemoteControl#applyLightPreset} to activate the steady light pattern.
     */
    @FXML
    public void handleLightsSteady() {
        RemoteControl.applyLightPreset("steady",simpleID,client);
    }

    /**
     * Handles the action for the 'POLICE' light preset button.
     * Delegates to {@link RemoteControl#applyLightPreset} to activate the police light pattern.
     */
    @FXML
    public void handleLightsPolice() {
        RemoteControl.applyLightPreset("police",simpleID,client);
    }

    /**
     * Handles the action for the 'PULSE' light preset button.
     * Delegates to {@link RemoteControl#applyLightPreset} to activate the pulsing light effect.
     */
    @FXML
    public void handleLightsPulse() {
        RemoteControl.applyLightPreset("pulse",simpleID,client);
    }

    /**
     * Increments the speed slider value.
     */
    public void increaseSpeed() {
        if (speedSlider != null) {
            speedSlider.increment();
        }
    }

    /**
     * Decrements the speed slider value.
     */
    public void decreaseSpeed() {
        if (speedSlider != null) {
            speedSlider.decrement();
        }
    }
}