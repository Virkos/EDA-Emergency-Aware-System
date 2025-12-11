package Mine;

import com.fasterxml.jackson.databind.ObjectMapper;
import utils.MqttCustomClient;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.Ellipse2D;

public class MineServiceGUI {

    private static final String INTENT_TOPIC = "MineService/I/";
    private static final String CLIENT_TYPE = "MineServiceGUI";

    private final JLabel statusLabel;
    private final JComboBox<String> targetGroupDropdown;

    private final ObjectMapper mapper = new ObjectMapper();
    private MqttCustomClient client;

    public record MinePayload(String target) {}
    public record IntentMessage(String type, MinePayload payload) {}

    public MineServiceGUI() {
        JFrame frame = new JFrame("Mine Service GUI");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(520, 520);
        frame.setLocationRelativeTo(null);
        frame.getContentPane().setBackground(Color.WHITE);
        frame.setLayout(new GridBagLayout());

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(12, 12, 12, 12);
        gbc.gridx = 0;
        gbc.fill = GridBagConstraints.NONE;

        JLabel title = new JLabel("Mine Trigger", SwingConstants.CENTER);
        title.setFont(new Font("Arial", Font.BOLD, 22));
        title.setForeground(new Color(40, 40, 40));

        gbc.gridy = 0;
        gbc.anchor = GridBagConstraints.NORTH;
        frame.add(title, gbc);

        JPanel targetPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        targetPanel.setOpaque(false);

        JLabel targetLabel = new JLabel("Target:");
        targetLabel.setFont(new Font("Arial", Font.PLAIN, 14));

        targetGroupDropdown = new JComboBox<>(new String[]{"Group1", "Group2"});
        targetGroupDropdown.setFont(new Font("Arial", Font.PLAIN, 14));

        targetPanel.add(targetLabel);
        targetPanel.add(targetGroupDropdown);

        gbc.gridy = 1;
        gbc.anchor = GridBagConstraints.CENTER;
        frame.add(targetPanel, gbc);

        // Big corny green button
        RoundButton mineButton = new RoundButton("MINE");
        mineButton.setPreferredSize(new Dimension(280, 280));
        mineButton.setBackground(new Color(0, 180, 0));
        mineButton.setForeground(Color.WHITE);
        mineButton.setFont(new Font("Arial", Font.BOLD, 46));
        mineButton.addActionListener(e -> triggerMine());

        gbc.gridy = 2;
        gbc.weighty = 1.0;
        gbc.anchor = GridBagConstraints.CENTER;
        frame.add(mineButton, gbc);

        statusLabel = new JLabel("Status: Initializing...", SwingConstants.CENTER);
        statusLabel.setFont(new Font("Arial", Font.PLAIN, 14));
        statusLabel.setForeground(Color.GRAY);

        gbc.gridy = 3;
        gbc.weighty = 0.0;
        gbc.anchor = GridBagConstraints.SOUTH;
        gbc.insets = new Insets(0, 0, 20, 0);
        frame.add(statusLabel, gbc);

        frame.setVisible(true);

        connectMqtt();
    }

    private void connectMqtt() {
        try {
            client = new MqttCustomClient(CLIENT_TYPE, "mine");
            statusLabel.setText("Status: ready");
            statusLabel.setForeground(new Color(0, 150, 0));
        } catch (Exception e) {
            statusLabel.setText("Status: error (MQTT)");
            statusLabel.setForeground(Color.RED);
            e.printStackTrace();
        }
    }

    private void triggerMine() {
        if (client == null) {
            statusLabel.setText("Status: error (no MQTT connection)");
            statusLabel.setForeground(Color.RED);
            return;
        }

        String target = (String) targetGroupDropdown.getSelectedItem();

        try {
            IntentMessage message = new IntentMessage("mine", new MinePayload(target));
            String json = mapper.writeValueAsString(message);

            client.publish(INTENT_TOPIC, json, 1, false);

            statusLabel.setText("Status: mine placed on " + target);
            statusLabel.setForeground(new Color(0, 120, 0));
            Toolkit.getDefaultToolkit().beep();
        } catch (Exception e) {
            statusLabel.setText("Status: error (publish failed)");
            statusLabel.setForeground(Color.RED);
            e.printStackTrace();
        }
    }

    /**
     * Circular Swing button (same idea as EmergencyGUI).
     */
    class RoundButton extends JButton {
        public RoundButton(String label) {
            super(label);
            setContentAreaFilled(false);
            setFocusPainted(false);
            setBorderPainted(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            if (getModel().isArmed()) {
                g2.setColor(getBackground().darker());
            } else {
                g2.setColor(getBackground());
            }

            g2.fillOval(0, 0, getWidth() - 1, getHeight() - 1);

            // Optional: subtle outline to make it extra “button-y”
            g2.setColor(new Color(0, 0, 0, 35));
            g2.setStroke(new BasicStroke(3f));
            g2.drawOval(1, 1, getWidth() - 3, getHeight() - 3);

            super.paintComponent(g);
        }

        @Override
        public boolean contains(int x, int y) {
            Shape shape = new Ellipse2D.Float(0, 0, getWidth(), getHeight());
            return shape.contains(x, y);
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(MineServiceGUI::new);
    }
}
