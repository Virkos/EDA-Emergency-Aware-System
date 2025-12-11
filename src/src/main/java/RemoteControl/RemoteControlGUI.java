package RemoteControl;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import utils.MqttCustomClient;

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

    /** Button to trigger a lane change to the right. */
    @FXML
    private Button rightButton;

    private MqttCustomClient client;
    private String simpleID;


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
        double value = speedSlider.getValue();
        speedValueLabel.setText(String.valueOf((int) value));
        animateGauge(value);
        // Actual command sending logic (e.g., MQTT.publish(...))
    }

    /**
     * Toggles the 'Sport Mode' setting and logs the current state to the console.
     * This is intended to send a configuration command via MQTT.
     */
    @FXML
    private void handleSportMode() {
        if (sportModeToggle.isSelected()) {
            System.out.println("MODE: Sport Mode activated.");
        } else {
            System.out.println("MODE: Sport Mode deactivated.");
        }
    }

    /**
     * Handles the action of the 'LEFT' lane change button and logs the command.
     * This is intended to send a lane change command via MQTT.
     */
    @FXML
    void handleLaneLeft() {
        System.out.println("COMMAND: Lane change left.");
    }

    /**
     * Handles the action of the 'RIGHT' lane change button and logs the command.
     * This is intended to send a lane change command via MQTT.
     */
    @FXML
    void handleLaneRight() {
        System.out.println("COMMAND: Lane change right.");
    }

    /**
     * Handles the action for the 'OFF' light preset button.
     * This is intended to send an MQTT command to turn off all lights.
     */
    @FXML
    private void handleLightsOff() {
        System.out.println("LIGHTS: Off.");
    }

    /**
     * Handles the action for the 'STEADY' light preset button.
     * This is intended to send an MQTT command for a steady light state.
     */
    @FXML
    private void handleLightsSteady() {
        System.out.println("LIGHTS: Steady Mode.");
    }

    /**
     * Handles the action for the 'POLICE' light preset button.
     * This is intended to send an MQTT command for a police light pattern (flashing).
     */
    @FXML
    private void handleLightsPolice() {
        System.out.println("LIGHTS: Police Mode (Blue/Red Flashing).");
    }

    /**
     * Handles the action for the 'PULSE' light preset button.
     * This is intended to send an MQTT command for a pulsing light effect.
     */
    @FXML
    private void handleLightsPulse() {
        System.out.println("LIGHTS: Pulse Mode.");
    }

    /**
     * Placeholder method to handle a command to increase speed, typically via keyboard input.
     * Currently only logs to the console.
     */
    public void increaseSpeed() {
        System.out.println("Increase speed");
    }

    /**
     * Placeholder method to handle a command to decrease speed, typically via keyboard input.
     * Currently only logs to the console.
     */
    public void decreaseSpeed() {
        System.out.println("Decrease speed");
    }
}