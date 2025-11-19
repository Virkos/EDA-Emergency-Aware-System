package RemoteControl;

public class Launcher {

    public static void main(String[] args) {
        // Cette astuce force la JVM à charger les librairies JavaFX
        // avant de lancer la vraie application.
        RemoteControlMain.main(args);
    }
}