package Controller;

import Controller.ControllerGUI;
import javafx.application.Application;
import javafx.stage.Stage;


public class Main extends Application {
    public static void main(String[] args) {
    }

    @Override
    public void start(Stage stage) {

        ControllerGUI gui         = new ControllerGUI(stage);
        ControllerService service = new ControllerService(gui);

        gui.setService(service);
    }
}
