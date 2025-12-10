//package RemoteControl2;
//
//import javafx.fxml.FXML;
//import javafx.scene.control.Slider;
//import javafx.scene.control.ToggleButton;
//import javafx.scene.layout.Pane;
//
//import javafx.scene.image.Image;
//import javafx.scene.layout.Background;
//import javafx.scene.layout.BackgroundImage;
//import javafx.scene.layout.BackgroundPosition;
//import javafx.scene.layout.BackgroundRepeat;
//import javafx.scene.layout.BackgroundSize;
//import utils.MqttCustomClient;
//
//
//import java.util.Random;
//
//import javax.sound.sampled.*;
//import java.io.IOException;
//import java.net.URL;
//
///**
// * Controller class for the Remote Control JavaFX GUI.
// * <p>
// * This class handles user interactions from the main-view.fxml, translates them
// * into vehicle commands, and publishes these commands via MQTT using the {@link RemoteControl2} utility.
// * It also manages the state and visual effects (like the 'Sport Mode' background/sound).
// * </p>
// */
//public class RemoteControlGUI {
//
//    // --- 1. DECLARATIONS ---
//
//    /**
//     * Reference to the main window background pane from FXML, used to change background style/image.
//     */
//    @FXML
//    private Pane backgroundPane; // Reference to the main window background
//
//    /**
//     * The slider control for setting the target speed.
//     */
//    @FXML
//    private Slider speedSlider;
//
//    /**
//     * The toggle button for activating or deactivating 'Sport Mode'.
//     */
//    @FXML
//    private ToggleButton sportModeToggle;
//
//    private MqttCustomClient client;
//    private String simpleID;
//    private Clip clip;
//
//    // --- 2. INITIALIZATION ---
//    /**
//     * Sets the MQTT client and extracts the simple ID for use in control commands.
//     * This method must be called after the FXML is loaded.
//     *
//     * @param client The connected MQTT client instance.
//     */
//    public void setMqttClient(MqttCustomClient client) {
//        this.client = client;
//        this.simpleID = client.getSimpleID();
//    }
//
//    // --- 3. ACTIONS ---
//
//    /**
//     * Handles the action when the speed update button is pressed or triggered.
//     * Reads the current value from the {@code speedSlider}, adjusts the acceleration
//     * based on the 'Sport Mode' toggle state, and sends the speed command via MQTT.
//     */
//    @FXML
//    void handleUpdateSpeed() {
//        if (client == null) {
//            System.out.println("Error: No MQTT connection");
//            return;
//        }
//        int velocity = (int) speedSlider.getValue();
//
//        // Check Sport Mode to potentially adjust acceleration
//        int acceleration = sportModeToggle.isSelected() ? 1000 : 300;
//
//        System.out.println("Sending Speed: " + velocity + " (Acc: " + acceleration + ")");
//        RemoteControl2.setSpeed(velocity, acceleration, simpleID, client);
//    }
//    /**
//     * Increases the slider value by the Block Increment amount (e.g., +50).
//     */
//    public void increaseSpeed() {
//        if (speedSlider != null) {
//            speedSlider.increment();
//            // Optional: Auto-send command when moving via keyboard?
//            // handleUpdateSpeed();
//        }
//    }
//
//    /**
//     * Decreases the slider value.
//     */
//    public void decreaseSpeed() {
//        if (speedSlider != null) {
//            speedSlider.decrement();
//            // Optional: handleUpdateSpeed();
//        }
//    }
//
//    /**
//     * Handles the action when the 'Sport Mode' toggle button is activated or deactivated.
//     * <p>
//     * When activated, it randomly applies a custom background image/sound effect (from resources)
//     * or a solid red background. When deactivated, it stops the sound and resets the background.
//     * </p>
//     *
//     * @throws UnsupportedAudioFileException If the audio file format is not supported.
//     * @throws IOException If an I/O error occurs while reading the audio or image file.
//     * @throws LineUnavailableException If a line cannot be opened because it is unavailable.
//     */
//    @FXML
//    private void handleSportMode() throws UnsupportedAudioFileException, IOException, LineUnavailableException {
//        if (sportModeToggle.isSelected()) {
//            System.out.println("Sport Mode: ON");
//
//
//
//            Random rand = new Random();
//            if (rand.nextFloat()>0.8) {
//                // 1. Define path (Root of resources)
//                String imagePath = "/sport-mode-2.png";
//
//
//                // 2. Safe loading
//                var resource = getClass().getResource(imagePath);
//
//                if (resource != null) {
//                    Image image = new Image(resource.toExternalForm());
//
//
//                    // Size: Cover (100% width, 100% height)
//                    BackgroundSize size = new BackgroundSize(100, 100, true, true, false, true);
//
//                    BackgroundImage bgImage = new BackgroundImage(
//                            image,
//                            BackgroundRepeat.NO_REPEAT,
//                            BackgroundRepeat.NO_REPEAT,
//                            BackgroundPosition.CENTER,
//                            size
//                    );
//
//                    backgroundPane.setBackground(new Background(bgImage));
//                } else {
//                    System.err.println("Could not find image at: " + imagePath);
//                }
//                // Load and play sound if not already playing
//                if (clip == null || !clip.isOpen()) {
//                    URL soundUrl = getClass().getResource("/sport-mode.wav");
//                    if (soundUrl != null) {
//                        AudioInputStream audioInputStream = AudioSystem.getAudioInputStream(soundUrl);
//                        clip = AudioSystem.getClip();
//                        clip.open(audioInputStream);
//                        clip.loop(Clip.LOOP_CONTINUOUSLY);
//                        clip.start();
//                    } else {
//                        System.err.println("Could not find audio file: /sport-mode.wav");
//                    }
//                }
//            }
//            else {
//                backgroundPane.setStyle("-fx-background-color: #f03e3e;");
//            }
//
//        } else {
//            if (clip != null && clip.isRunning()) {
//                clip.stop();
//                clip.close();
//            }
//            System.out.println("Sport Mode: OFF");
//            backgroundPane.setStyle("");
//            backgroundPane.setBackground(null);
//
//
//        }
//    }
//
//    /**
//     * Handles the action to initiate a lane change to the left.
//     * Sends a lane change command with a negative offset (-15) via MQTT.
//     */
//    @FXML
//    void handleLaneLeft() {
//        if (client == null) return;
//        System.out.println("Lane Change: LEFT");
//        RemoteControl2.laneChange(300, 300, -15, 0, simpleID, client);
//    }
//
//    /**
//     * Handles the action to initiate a lane change to the right.
//     * Sends a lane change command with a positive offset (+15) via MQTT.
//     */
//    @FXML
//    void handleLaneRight() {
//        if (client == null) return;
//        System.out.println("Lane Change: RIGHT");
//        RemoteControl2.laneChange(300, 300, 15, 0, simpleID, client);
//    }
//
//    // --- LIGHT PRESETS ---
//
//    @FXML private void handleLightsOff() { applyLightPreset("off"); }
//    @FXML private void handleLightsSteady() { applyLightPreset("steady"); }
//    @FXML private void handleLightsPolice() { applyLightPreset("police"); }
//    @FXML private void handleLightsPulse() { applyLightPreset("pulse"); }
//
//    /**
//     * Applies a predefined light configuration (preset) to the vehicle.
//     * <p>
//     * Replicates the preset logic from RemoteControlMain.
//     * </p>
//     * @param preset The name of the light preset ("off", "steady", "police", "pulse").
//     */
//    private void applyLightPreset(String preset) {
//        if (client == null) return;
//        System.out.println("Applying Light Preset: " + preset);
//
//        switch (preset) {
//            case "off" -> {
//                RemoteControl2.lightsControl("frontRed", "off", 0, 0, 0, simpleID, client);
//                RemoteControl2.lightsControl("frontGreen", "off", 0, 0, 0, simpleID, client);
//                RemoteControl2.lightsControl("tail", "off", 0, 0, 0, simpleID, client);
//                RemoteControl2.lightsControl("engineRed", "off", 0, 0, 0, simpleID, client);
//                RemoteControl2.lightsControl("engineGreen", "off", 0, 0, 0, simpleID, client);
//                RemoteControl2.lightsControl("engineBlue", "off", 0, 0, 0, simpleID, client);
//            }
//            case "steady" -> {
//                RemoteControl2.lightsControl("tail", "steady", 15, 15, 0, simpleID, client);
//                RemoteControl2.lightsControl("engineRed", "steady", 15, 15, 0, simpleID, client);
//            }
//            case "police" -> {
//                RemoteControl2.lightsControl("frontGreen", "off", 0, 0, 0, simpleID, client);
//                RemoteControl2.lightsControl("tail", "off", 0, 0, 0, simpleID, client);
//                RemoteControl2.lightsControl("engineRed", "off", 0, 0, 0, simpleID, client);
//                RemoteControl2.lightsControl("engineGreen", "off", 0, 0, 0, simpleID, client);
//                RemoteControl2.lightsControl("frontRed", "strobe", 0, 15, 200, simpleID, client);
//                RemoteControl2.lightsControl("engineBlue", "strobe", 0, 15, 200, simpleID, client);
//            }
//            case "pulse" -> RemoteControl2.lightsControl("engineGreen", "fade", 0, 15, 100, simpleID, client);
//        }
//    }
//}