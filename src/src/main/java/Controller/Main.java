package Controller;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class Main extends Application {

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        try {
            // 1. Charger la vue depuis le fichier FXML
            // Le "/" au début est important pour chercher dans le dossier resources (classpath root)
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/main-view.fxml"));
            Parent root = loader.load();

            // 2. Récupérer l'instance du contrôleur créée par le loader
            ControllerGUI gui = loader.getController();

            // 3. Créer la scène
            Scene scene = new Scene(root);
            stage.setTitle("Controller GUI");
            stage.setScene(scene);
            stage.show();

            // 4. Gérer la fermeture de l'application proprement
            stage.setOnCloseRequest(event -> {
                if (gui != null) {
                    gui.shutdown();
                }
                javafx.application.Platform.exit();
                System.exit(0);
            });

        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
        }
    }
}