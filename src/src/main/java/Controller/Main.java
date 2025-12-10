package Controller;

import Controller.GUI.ControllerGUI;
import javafx.application.Application;
import javafx.stage.Stage;


public class Main extends Application {
    @Override
    public void start(Stage primaryStage) {
        new ControllerGUI(primaryStage);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
