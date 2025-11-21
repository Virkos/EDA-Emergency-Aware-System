package RemoteControl;

import net.java.games.input.Component;
import net.java.games.input.Controller;
import net.java.games.input.ControllerEnvironment;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class GamepadService {

    // --- 1. NATIVE LIBRARY EXTRACTOR (Fixes UnsatisfiedLinkError) ---
    static {
        try {
            // REMOVED the "jinput.useDefaultPlugin = false" line as it breaks Linux detection!

            String osName = System.getProperty("os.name").toLowerCase();
            String nativeLibName = null;

            if (osName.contains("win")) {
                nativeLibName = "jinput-dx8_64.dll";
            } else if (osName.contains("mac")) {
                nativeLibName = "libjinput-osx.jnilib";
            } else if (osName.contains("nux") || osName.contains("nix")) {
                nativeLibName = "libjinput-linux64.so";
            }

            if (nativeLibName != null) {
                Path tempDir = Files.createTempDirectory("jinput-natives");
                tempDir.toFile().deleteOnExit();

                // Look for the file in the classpath
                try (InputStream is = GamepadService.class.getResourceAsStream("/" + nativeLibName)) {
                    if (is != null) {
                        Path tempFile = tempDir.resolve(nativeLibName);
                        Files.copy(is, tempFile, StandardCopyOption.REPLACE_EXISTING);
                        // Tell JInput where to find it
                        System.setProperty("net.java.games.input.librarypath", tempDir.toAbsolutePath().toString());
                        System.out.println(">>> [JInput] Native library extracted to: " + tempFile);
                    } else {
                        System.out.println(">>> [JInput] Warning: Could not find " + nativeLibName + " in JAR.");
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private final MqttCustomClient client;
    private final String simpleID;
    private boolean running = true;
    private int lastSpeed = 0;
    private boolean laneChangeReady = true;

    public GamepadService(MqttCustomClient client) {
        this.client = client;
        this.simpleID = client.getSimpleID();
    }

    public void start() {
        Thread.ofVirtual().start(this::gamepadLoop);
    }

    private void gamepadLoop() {
        Controller controller = findController();
        if (controller == null) {
            System.out.println(">>> [JInput] No Gamepad found. Controller support disabled.");
            return;
        }

        System.out.println(">>> [JInput] Gamepad Connected: " + controller.getName());

        while (running && client.client.isConnected()) {
            if (!controller.poll()) {
                System.out.println(">>> [JInput] Controller disconnected!");
                break;
            }
            processInput(controller);
            try { Thread.sleep(20); } catch (InterruptedException e) { break; }
        }
    }

    private Controller findController() {
        System.out.println("--- DEBUG: SCANNING DEVICES ---");
        try {
            Controller[] controllers = ControllerEnvironment.getDefaultEnvironment().getControllers();

            if (controllers.length == 0) {
                System.out.println(">>> [JInput] Found 0 devices. (Driver issue?)");
            }

            for (Controller c : controllers) {
                System.out.println("Found: '" + c.getName() + "' [Type: " + c.getType() + "]");

                // Relaxed Filter: Accept generic gamepads
                if (c.getType() == Controller.Type.GAMEPAD ||
                        c.getType() == Controller.Type.STICK ||
                        c.getName().toLowerCase().contains("sony") ||
                        c.getName().toLowerCase().contains("wireless") ||
                        c.getName().toLowerCase().contains("js") ||
                        (c.getType() == Controller.Type.UNKNOWN && c.getComponents().length > 5)) {

                    System.out.println(">>> MATCH FOUND! Selecting: " + c.getName());
                    return c;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        System.out.println("--- END SCAN ---");
        return null;
    }

    private void processInput(Controller controller) {
        float speedInput = 0;
        float steerInput = 0;

        for (Component comp : controller.getComponents()) {
            if (comp.getIdentifier() == Component.Identifier.Axis.Y) {
                speedInput = comp.getPollData();
            }
            if (comp.getIdentifier() == Component.Identifier.Axis.RX ||
                    comp.getIdentifier() == Component.Identifier.Axis.Z) {
                steerInput = comp.getPollData();
            }
            if (comp.getIdentifier() == Component.Identifier.Button._0) {
                if (comp.getPollData() == 1.0f) {
                    RemoteControl.setSpeed(0, 2000, simpleID, client);
                    System.out.println(">>> GAMEPAD: EMERGENCY STOP");
                }
            }
        }
        handleSpeed(speedInput);
        handleLaneChange(steerInput);
    }

    private void handleSpeed(float input) {
        if (Math.abs(input) < 0.1) input = 0;
        int targetSpeed = (int) (-input * 500);
        if (Math.abs(targetSpeed - lastSpeed) > 10) {
            lastSpeed = targetSpeed;
            RemoteControl.setSpeed(targetSpeed, 300, simpleID, client);
        }
    }

    private void handleLaneChange(float input) {
        if (Math.abs(input) < 0.5) {
            laneChangeReady = true;
            return;
        }
        if (laneChangeReady) {
            if (input < -0.8) {
                System.out.println(">>> Gamepad: Lane Left");
                RemoteControl.laneChange(300, 300, -15, 0, simpleID, client);
                laneChangeReady = false;
            } else if (input > 0.8) {
                System.out.println(">>> Gamepad: Lane Right");
                RemoteControl.laneChange(300, 300, 15, 0, simpleID, client);
                laneChangeReady = false;
            }
        }
    }
}