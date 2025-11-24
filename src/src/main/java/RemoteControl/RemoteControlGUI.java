package RemoteControl;

import javafx.fxml.FXML;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Pane;

import javafx.scene.image.Image;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundImage;
import javafx.scene.layout.BackgroundPosition;
import javafx.scene.layout.BackgroundRepeat;
import javafx.scene.layout.BackgroundSize;
import utils.MqttCustomClient;


import java.util.Random;

import javax.sound.sampled.*;
import java.io.IOException;
import java.net.URL;

public class RemoteControlGUI {

    // --- 1. DECLARATIONS ---

    @FXML
    private Pane backgroundPane; // Reference to the main window background

    @FXML
    private Slider speedSlider;

    @FXML
    private ToggleButton sportModeToggle;

    private MqttCustomClient client;
    private String simpleID;
    private Clip clip;

    // --- 2. INITIALIZATION ---

    public void setMqttClient(MqttCustomClient client) {
        this.client = client;
        this.simpleID = client.getSimpleID();
    }

    // --- 3. ACTIONS ---

    @FXML
    void handleUpdateSpeed() {
        if (client == null) {
            System.out.println("Error: No MQTT connection");
            return;
        }
        int velocity = (int) speedSlider.getValue();

        // Check Sport Mode to potentially adjust acceleration
        int acceleration = sportModeToggle.isSelected() ? 1000 : 300;

        System.out.println("Sending Speed: " + velocity + " (Acc: " + acceleration + ")");
        RemoteControl.setSpeed(velocity, acceleration, simpleID, client);
    }
    /**
     * Increases the slider value by the Block Increment amount (e.g., +50).
     */
    public void increaseSpeed() {
        if (speedSlider != null) {
            speedSlider.increment();
            // Optional: Auto-send command when moving via keyboard?
            // handleUpdateSpeed();
        }
    }

    /**
     * Decreases the slider value.
     */
    public void decreaseSpeed() {
        if (speedSlider != null) {
            speedSlider.decrement();
            // Optional: handleUpdateSpeed();
        }
    }

    @FXML
    private void handleSportMode() throws UnsupportedAudioFileException, IOException, LineUnavailableException {
        if (sportModeToggle.isSelected()) {
            System.out.println("Sport Mode: ON");
            


            Random rand = new Random();
            if (rand.nextFloat()>0.8) {
                // 1. Define path (Root of resources)
                String imagePath = "/sport-mode.png";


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

    @FXML
    void handleLaneLeft() {
        if (client == null) return;
        System.out.println("Lane Change: LEFT");
        RemoteControl.laneChange(300, 300, -15, 0, simpleID, client);
    }

    @FXML
    void handleLaneRight() {
        if (client == null) return;
        System.out.println("Lane Change: RIGHT");
        RemoteControl.laneChange(300, 300, 15, 0, simpleID, client);
    }

    // --- LIGHT PRESETS ---

    @FXML private void handleLightsOff() { applyLightPreset("off"); }
    @FXML private void handleLightsSteady() { applyLightPreset("steady"); }
    @FXML private void handleLightsPolice() { applyLightPreset("police"); }
    @FXML private void handleLightsPulse() { applyLightPreset("pulse"); }

    /**
     * Replicates the preset logic from RemoteControlMain
     */
    private void applyLightPreset(String preset) {
        if (client == null) return;
        System.out.println("Applying Light Preset: " + preset);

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
}