package RemoteControl;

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
import utils.MqttCustomClient;

import javax.sound.sampled.*;
import java.io.IOException;
import java.net.URL;
import java.util.Random;

import static RemoteControl.RemoteControl.applyLightPreset;

/**
 * Controller class for the Remote Control GUI, handling all user interactions
 * and visual updates related to speed, lights, and lane changes.
 * It manages the connection status display and translates UI actions into
 * MQTT commands (Note: Actual MQTT command sending is delegated or logged in
 * this version but is the intended purpose).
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
    private Circle connectionLed; // Status indicator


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
    private Pane backgroundPane;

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

    /**
     * Handles the action of the "SET SPEED" button.
     * Reads the current slider value, updates the UI (optimistically), and
     * initiates the command sending logic (currently logged/commented out).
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
        // Actual command sending logic (e.g., MQTT.publish(...))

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
            if (rand.nextFloat()>0.8) {
                // 1. Define path (Root of resources)
                String imagePath = "/sport-mode-2.png";


                // 2. Safe loading
                var resource = getClass().getResource(imagePath);

                if (resource != null) {
                    Image image = new Image(resource.toExternalForm());


                    // Size: Cover (100% width, 100% height)
                    BackgroundSize size = new BackgroundSize(100, 100, true, true, false, true);

                    BackgroundImage bgImage = new BackgroundImage(
                            image,
                            BackgroundRepeat.NO_REPEAT,
                            BackgroundRepeat.NO_REPEAT,
                            BackgroundPosition.CENTER,
                            size
                    );

                    backgroundPane.setBackground(new Background(bgImage));
                } else {
                    System.err.println("Could not find image at: " + imagePath);
                }
                // Load and play sound if not already playing
                if (clip == null || !clip.isOpen()) {
                    URL soundUrl = getClass().getResource("/sport-mode.wav");
                    if (soundUrl != null) {
                        AudioInputStream audioInputStream = AudioSystem.getAudioInputStream(soundUrl);
                        clip = AudioSystem.getClip();
                        clip.open(audioInputStream);
                        clip.loop(Clip.LOOP_CONTINUOUSLY);
                        clip.start();
                    } else {
                        System.err.println("Could not find audio file: /sport-mode.wav");
                    }
                }
            }
            else {
                backgroundPane.setStyle("-fx-background-color: #f03e3e;");
            }

        } else {
            if (clip != null && clip.isRunning()) {
                clip.stop();
                clip.close();
            }
            System.out.println("Sport Mode: OFF");
            backgroundPane.setStyle("");
            backgroundPane.setBackground(null);


        }
    }




            /**
             * Handles the action of the 'LEFT' lane change button and logs the command.
             * This is intended to send a lane change command via MQTT.
             */
    @FXML
    void handleLaneLeft() {
        System.out.println("COMMAND: Lane change left.");
        RemoteControl.laneChange(300,300,-15,0, simpleID, client);
    }

    /**
     * Handles the action of the 'RIGHT' lane change button and logs the command.
     * This is intended to send a lane change command via MQTT.
     */
    @FXML
    void handleLaneRight() {
        if (client == null) return;
        System.out.println("COMMAND: Lane change right.");
        RemoteControl.laneChange(300,300,15,0, simpleID, client);
    }

    /**
     * Applies a predefined light configuration (preset) to the vehicle.
     * **Restores the original switch statement logic for individual light control (non-batched).**
     * @param preset The name of the light preset ("off", "steady", "police", "pulse").
     */
    private void applyLightPreset(String preset) {
        if (client == null) return;
        System.out.println("COMMAND: Apply preset: " + preset);

        switch (preset) {
            case "off" -> {
                RemoteControl.lightsControl("frontRed", "off", 0, 0, 0, simpleID, client);
                RemoteControl.lightsControl("frontGreen", "off", 0, 0, 0, simpleID, client);
                RemoteControl.lightsControl("tail", "off", 0, 0, 0, simpleID, client);
                RemoteControl.lightsControl("engineRed", "off", 0, 0, 0, simpleID, client);
                RemoteControl.lightsControl("engineGreen", "off", 0, 0, 0, simpleID, client);
                RemoteControl.lightsControl("engineBlue", "off", 0, 0, 0, simpleID, client);
            }
            case "steady" -> {
                RemoteControl.lightsControl("tail", "steady", 15, 15, 0, simpleID, client);
                RemoteControl.lightsControl("engineRed", "steady", 15, 15, 0, simpleID, client);
            }
            case "police" -> {
                RemoteControl.lightsControl("frontGreen", "off", 0, 0, 0, simpleID, client);
                RemoteControl.lightsControl("tail", "off", 0, 0, 0, simpleID, client);
                RemoteControl.lightsControl("engineRed", "off", 0, 0, 0, simpleID, client);
                RemoteControl.lightsControl("engineGreen", "off", 0, 0, 0, simpleID, client);
                RemoteControl.lightsControl("frontRed", "strobe", 0, 15, 200, simpleID, client);
                RemoteControl.lightsControl("engineBlue", "strobe", 0, 15, 200, simpleID, client);
            }
            case "pulse" -> RemoteControl.lightsControl("engineGreen", "fade", 0, 15, 100, simpleID, client);
        }
    }


    /**
     * Handles the action for the 'OFF' light preset button.
     * This is intended to send an MQTT command to turn off all lights.
     */
    @FXML
    private void handleLightsOff() {
        applyLightPreset("off");
    }

    /**
     * Handles the action for the 'STEADY' light preset button.
     * This is intended to send an MQTT command for a steady light state.
     */
    @FXML
    private void handleLightsSteady() {
        applyLightPreset("steady");
    }

    /**
     * Handles the action for the 'POLICE' light preset button.
     * This is intended to send an MQTT command for a police light pattern (flashing).
     */
    @FXML
    private void handleLightsPolice() {
       applyLightPreset("police");
    }

    /**
     * Handles the action for the 'PULSE' light preset button.
     * This is intended to send an MQTT command for a pulsing light effect.
     */
    @FXML
    private void handleLightsPulse() {
       applyLightPreset("pulse");
    }

    /**
     * Placeholder method to handle a command to increase speed, typically via keyboard input.
     * Currently only logs to the console.
     */
    public void increaseSpeed() {
        if (speedSlider != null) {
            speedSlider.increment();
        }
        System.out.println("Increase speed");
    }

    /**
     * Placeholder method to handle a command to decrease speed, typically via keyboard input.
     * Currently only logs to the console.
     */
    public void decreaseSpeed() {
        if (speedSlider != null) {
            speedSlider.decrement();
        }
        System.out.println("Decrease speed");
    }
}