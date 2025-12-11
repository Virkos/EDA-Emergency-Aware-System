package Controller;

import net.java.games.input.Component;
import net.java.games.input.Controller;
import net.java.games.input.ControllerEnvironment;
import RemoteControl.RemoteControl;
import utils.MqttCustomClient;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Service to poll a connected gamepad/joystick (e.g., PS5 Controller) for input and translate
 * component data into consolidated MQTT state messages and vehicle control commands.
 * <p>
 * This class acts as the main input bridge. It uses the JInput library to interface with physical
 * input devices. It implements logic to:
 * <ul>
 * <li>Control vehicle speed linearly via the R2 trigger.</li>
 * <li>Control vehicle steering via the left stick.</li>
 * <li>Trigger system-wide emergency stops via a dedicated button (Triangle/Y).</li>
 * <li>Deploy mines via a dedicated button (Circle/B).</li>
 * <li>Publish a consolidated JSON state message to update the GUI.</li>
 * </ul>
 * </p>
 */

public class PS5Controller {

    private final MqttCustomClient client;
    private final String simpleID;
    private final String groupId;
    private boolean running = true;

    // Internal State to prevent spam and manage GUI logic
    private int lastSpeed = 0;
    private boolean laneChangeReady = true;
    private boolean isEmergencyActive = false;

    // For "Edge" detection (single press logic) to avoid MQTT flooding
    private boolean lastButtonYState = false;
    private boolean lastButtonBState = false;

    // Transient signal for GUI animation
    private boolean mineDropSignal = false;

    // Topics synchronized with other services
    private final String stateTopic;       // To update the GUI
    private final String emergencyTopic;   // To trigger EmergencyService
    private final String mineTopic;        // To trigger MineService

    /**
     * Constructs a {@code PS5Controller} instance.
     *
     * @param client The MQTT client wrapper used for communication.
     */

    public PS5Controller(MqttCustomClient client) {
        this.client = client;
        this.simpleID = client.getSimpleID();
        // Proper extraction of GroupID (e.g., "RemoteControl-Group1" -> "Group1")
        this.groupId = (simpleID.contains("-")) ? simpleID.split("-")[1] : "Group1";

        // Topic definitions
        this.stateTopic = "Controller/U/" + simpleID + "/E/state";
        this.emergencyTopic = "EmergencyGUI/U/" + groupId + "/E/";
        this.mineTopic = "RemoteControl/U/" + simpleID + "/I/dropMine";
    }

    /**
     * Starts the main gamepad polling loop in a new Virtual Thread.
     */

    public void start() {
        Thread.ofVirtual().start(this::gamepadLoop);
    }

    /**
     * The main loop that continuously polls the controller for input data.
     */

    private void gamepadLoop() {
        Controller controller = findController();
        if (controller == null) {
            System.out.println(">>> [PS5] Controller not found.");
            return;
        }
        System.out.println(">>> [PS5] Connected: " + controller.getName());

        while (running && client.client.isConnected()) {
            if (!controller.poll()) {
                System.out.println(">>> [PS5] Controller disconnected!");
                break;
            }

            processInput(controller);

            try { Thread.sleep(20); } catch (InterruptedException e) { break; }
        }
    }

    /**
     * Reads the current state of all controller components and triggers actions.
     */

    private void processInput(Controller controller) {
        float speedInput = 0;
        float steerInput = 0;
        boolean buttonYPressed = false;
        boolean buttonBPressed = false;

        // Read all components
        for (Component comp : controller.getComponents()) {
            // R2 (Speed)
            if (comp.getIdentifier() == Component.Identifier.Axis.Z || comp.getIdentifier() == Component.Identifier.Axis.RX_ACCELERATION) {
                speedInput = Math.max(0, comp.getPollData()); // 0.0 to 1.0
            }
            // Left Stick (Steering)
            if (comp.getIdentifier() == Component.Identifier.Axis.X || comp.getIdentifier() == Component.Identifier.Axis.RX) {
                steerInput = comp.getPollData();
            }
            // Buttons
            if (comp.getIdentifier() == Component.Identifier.Button.Y) { // Triangle
                buttonYPressed = (comp.getPollData() == 1.0f);
            }
            if (comp.getIdentifier() == Component.Identifier.Button.B) { // Circle
                buttonBPressed = (comp.getPollData() == 1.0f);
            }
        }



        // Emergency Management (Toggle on single press)
        if (buttonYPressed && !lastButtonYState) {
            isEmergencyActive = !isEmergencyActive;
            client.publish(emergencyTopic, Boolean.toString(isEmergencyActive), 1, false);
            System.out.println(">>> [PS5] Emergency: " + (isEmergencyActive ? "Activated" : "Disabled"));
        }
        lastButtonYState = buttonYPressed;

        // Mine Management (Single press)
        mineDropSignal = false; // Reset by default for animation
        if (buttonBPressed && !lastButtonBState) {
            client.publish(mineTopic, "{\"action\":\"drop\"}", 1, false);
            mineDropSignal = true; // Signal for GUI animation
            System.out.println(">>> [PS5] Mine Dropped!");
        }
        lastButtonBState = buttonBPressed;

        // Speed & Steering Management (Sent to vehicles)
        handleSpeed(speedInput);
        handleSteer(steerInput);

        // GUI state publication
        publishStateToGUI(speedInput, steerInput);
    }

    /**
     * Publishes the consolidated state of the controller to the GUI topic.
     */
    
    private void publishStateToGUI(float rawSpeed, float rawSteer) {
        // Normalize speed for display (0-900)
        int displaySpeed = (int) (rawSpeed * 900);

        // Build JSON payload
        String jsonState = String.format(
                "{\"speed\": %d, \"steering\": %.2f, \"emergency\": %b, \"mine\": %b}",
                displaySpeed,
                rawSteer,
                isEmergencyActive,
                mineDropSignal
        );

        // Send on the state topic listened by ControllerService -> ControllerGUI
        client.publish(stateTopic, jsonState, 0, false);
    }

    private void handleSpeed(float input) {
        if (Math.abs(input) < 0.05) input = 0;
        int targetSpeed = (int) (input * 900);

        // Filter to prevent MQTT spam if speed hasn't changed significantly
        if (Math.abs(targetSpeed - lastSpeed) > 10) {
            lastSpeed = targetSpeed;
            // Actual vehicle call
            RemoteControl.setSpeed(targetSpeed, 600, simpleID, client);
        }
    }

    private void handleSteer(float input) {
        if (Math.abs(input) < 0.3) {
            laneChangeReady = true;
            return;
        }
        if (laneChangeReady) {
            if (input < -0.8) {
                RemoteControl.laneChange(300, 300, -68, 0, simpleID, client); // Left
                System.out.println(">>> Lane Change : Left");
                laneChangeReady = false;
            } else if (input > 0.8) {
                RemoteControl.laneChange(300, 300, 68, 0, simpleID, client); // Right
                System.out.println(">>> Lane Change : Right");
                laneChangeReady = false;
            }
        }
    }

    private Controller findController() {
        try {
            for (Controller c : ControllerEnvironment.getDefaultEnvironment().getControllers()) {
                if (c.getType() == Controller.Type.GAMEPAD ||
                        c.getName().toLowerCase().contains("sony") ||
                        c.getName().toLowerCase().contains("wireless")) {
                    return c;
                }
            }
        } catch (Exception e) { e.printStackTrace(); }
        return null;
    }
}