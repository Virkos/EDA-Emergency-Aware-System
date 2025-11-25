package RemoteControl;

/**
 * A simple application launcher class.
 * <p>
 * Its sole purpose is to call the main method of {@link RemoteControlMain}.
 * This pattern is often used to resolve issues with launching JavaFX applications
 * under certain build configurations (e.g., to force the JVM to load JavaFX libraries).
 * </p>
 */
public class Launcher {

    /**
     * The main method that launches the {@link RemoteControlMain} application.
     *
     * @param args Command line arguments passed to the application.
     */
    public static void main(String[] args) {
        RemoteControlMain.main(args);
    }
}