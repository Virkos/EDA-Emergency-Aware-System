package Controller;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Main launcher for Vehicle Controller Dashboard
 */
public class AppLauncher extends Application {

    private ControllerGUI controller;

    @Override
    public void start(Stage primaryStage) throws Exception {
        System.out.println("Starting Vehicle Controller Dashboard...");

        // Charger le FXML
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/main-view.fxml"));
        Parent root = loader.load();

        // Récupérer le contrôleur
        controller = loader.getController();

        // Configurer la scène
        Scene scene = new Scene(root);
        primaryStage.setTitle("Vehicle Controller Dashboard");
        primaryStage.setScene(scene);
        primaryStage.setResizable(false);

        // Gérer la fermeture
        primaryStage.setOnCloseRequest(event -> {
            System.out.println("Application closing...");
            if (controller != null) {
                controller.shutdown();
            }
        });

        primaryStage.show();
        System.out.println("Dashboard ready!");
    }

    @Override
    public void stop() {
        if (controller != null) {
            controller.shutdown();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}