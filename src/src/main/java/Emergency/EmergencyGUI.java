package Emergency;

import RemoteControl.MqttCustomClient;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.Ellipse2D;

/**
 * Graphical User Interface acting as a virtual "Panic Button" for the Hyperdrive system.
 * <p>
 * This application simulates a physical emergency stop switch. When the large red button
 * is pressed, it publishes a high-priority "panic" event to the MQTT broker. This event
 * is intended to be intercepted by the {@link EmergencyService} to halt all vehicles.
 * </p>
 */
public class EmergencyGUI {

    /** The MQTT client wrapper used to publish the alert. */
    private MqttCustomClient mqttClient;

    /** Unique identifier for this interface (simulates a specific Remote Control unit). */
    private final String GUI_ID = "PanicButton";

    /** Label to display the current connection status to the user. */
    private JLabel statusLabel;
    static boolean isEmergencyActive  = false;

    /**
     * Initializes the Emergency GUI.
     * <p>
     * Sets up the JFrame, the custom circular Stop button, and the layout.
     * Automatically initiates the asynchronous connection to the MQTT broker upon launch.
     * </p>
     */
    public EmergencyGUI() {

        JFrame frame = new JFrame("Emergency GUI");
        frame.setSize(500, 500);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLocationRelativeTo(null);
        frame.getContentPane().setBackground(Color.WHITE);
        frame.setLayout(new GridBagLayout());

        // We use a custom class (defined below) for the circular shape
        RoundButton panicButton = new RoundButton("STOP");
        panicButton.setPreferredSize(new Dimension(250, 250)); // Make it big
        panicButton.setBackground(Color.RED);
        panicButton.setForeground(Color.WHITE);
        panicButton.setFont(new Font("Arial", Font.BOLD, 40));

        panicButton.addActionListener(e -> triggerEmergency());

        statusLabel = new JLabel("Status: Initializing...", SwingConstants.CENTER);
        statusLabel.setFont(new Font("Arial", Font.PLAIN, 14));
        statusLabel.setForeground(Color.GRAY);

        GridBagConstraints gbc = new GridBagConstraints();

        // Add button (centered)
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weighty = 1.0; // Take up vertical space
        gbc.anchor = GridBagConstraints.CENTER;
        frame.add(panicButton, gbc);

        // Add label (bottom)
        gbc.gridy = 1;
        gbc.weighty = 0.1; // Take up a little space at bottom
        gbc.anchor = GridBagConstraints.SOUTH;
        gbc.insets = new Insets(0, 0, 20, 0); // Padding at bottom
        frame.add(statusLabel, gbc);

        frame.setVisible(true);

        connectMqtt();
    }

    /**
     * Custom Swing component representing a circular button.
     * <p>
     * Overrides painting and hit detection to ensure the button looks and behaves
     * like a circle rather than a rectangle.
     * </p>
     */
    class RoundButton extends JButton {

        /**
         * Constructs a round button with the specified label.
         *
         * @param label The text to display on the button.
         */
        public RoundButton(String label) {
            super(label);
            // These settings remove the standard square button look
            setContentAreaFilled(false);
            setFocusPainted(false);
            setBorderPainted(false);
        }

        /**
         * Paints the circular background of the button.
         *
         * @param g The Graphics context.
         */
        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            // Change color if pressed
            if (getModel().isArmed()) {
                g2.setColor(getBackground().darker());
            } else {
                g2.setColor(getBackground());
            }

            // Draw the circle
            g2.fillOval(0, 0, getSize().width - 1, getSize().height - 1);

            // Let the standard JButton draw the text on top of our circle
            super.paintComponent(g);
        }

        /**
         * Determines if a point is within the bounds of the circular button.
         * <p>
         * Ensures that clicks in the corners of the bounding box (outside the circle)
         * do not trigger the button.
         * </p>
         *
         * @param x The x coordinate of the point.
         * @param y The y coordinate of the point.
         * @return True if the point is inside the ellipse; false otherwise.
         */
        @Override
        public boolean contains(int x, int y) {
            Shape shape = new Ellipse2D.Float(0, 0, getWidth(), getHeight());
            return shape.contains(x, y);
        }
    }

    /**
     * Establishes the connection to the MQTT broker asynchronously.
     * <p>
     * Updates the UI status label on the Event Dispatch Thread (EDT) upon
     * success or failure.
     * <strong>Crucial:</strong> This also instantiates and starts the {@link EmergencyService}.
     * </p>
     */
    private void connectMqtt() {
        new Thread(() -> {
            try {
                statusLabel.setText("Status: Connecting...");
                mqttClient = new MqttCustomClient("EmergencyService");

                System.out.println("Initializing Emergency service...");
                EmergencyService service = new EmergencyService(mqttClient);
                service.startService();

                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("Status: ready");
                    statusLabel.setForeground(new Color(0, 150, 0));
                });
            } catch (Exception e) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("Status: error");
                    statusLabel.setForeground(Color.RED);
                });
                e.printStackTrace();
            }
        }).start();
    }

    /**
     * Triggers the emergency stop protocol.
     * <p>
     * Publishes a message to the topic <code>RemoteControl/{GUI_ID}/E/vehicles/panic</code>.
     * The payload contains a command for 0 velocity and max acceleration (instant stop).
     * This message is intended to be intercepted by the EmergencyService mediator.
     * </p>
     */
    private void triggerEmergency() {
        if (mqttClient == null) {
            JOptionPane.showMessageDialog(null, "Error: No MQTT Connection!");
            return;
        }
        if (!isEmergencyActive) {
            isEmergencyActive = true;
            String topic = "EmergencyService/" + GUI_ID + "/E/vehicles/panic";
            String payload = "{\"velocity\": 0, \"acceleration\": 2000}";

            String lightTopic = "EmergencyService/" + GUI_ID + "/E/vehicles/lights";
            String lightPayload = "{ \"tail\": { \"effect\": \"steady\", \"start\": 15, \"end\": 15, \"frequency\": 0 } }";
            try {
                mqttClient.publish(topic, payload, 1, false);
                mqttClient.publish(lightTopic, lightPayload, 1, false);
                System.out.println(">>> Panic signal sent : " + topic);
                System.out.println(">>> Emergency Lights sent : " + lightTopic);

                // Visual feedback on button click (optional beep)
                statusLabel.setText("Status: Emergency activated");
                statusLabel.setForeground(Color.RED);
                Toolkit.getDefaultToolkit().beep();

            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        else {
            isEmergencyActive = false;
            statusLabel.setForeground(Color.GREEN);
            statusLabel.setText("Status: Emergency disabled");
            Toolkit.getDefaultToolkit().beep();

            String lightTopic = "EmergencyService/" + GUI_ID + "/E/vehicles/lights";
            String lightPayload = "{ \"tail\": { \"effect\": \"fade\", \"start\": 15, \"end\": 0, \"frequency\": 0 } }";

            mqttClient.publish(lightTopic, lightPayload, 1, false);
        }
    }

    /**
     * Application entry point.
     * <p>
     * Launches the Emergency GUI on the Swing Event Dispatch Thread.
     * </p>
     *
     * @param args Command line arguments (not used).
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(EmergencyGUI::new);
    }
}