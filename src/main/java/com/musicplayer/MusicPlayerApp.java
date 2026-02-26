package com.musicplayer;

import com.musicplayer.controller.MainController;
import com.musicplayer.model.AppSettings;
import com.musicplayer.service.PersistenceService;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.IOException;
import java.io.InputStream;
import java.util.logging.Logger;

/**
 * JavaFX Application entry point for Music Player V2.
 *
 * <p>
 * Responsibilities:
 * <ul>
 * <li>Load the FXML layout and obtain the {@link MainController}</li>
 * <li>Restore window geometry from persisted settings</li>
 * <li>Apply the saved theme to the scene</li>
 * <li>Set the application icon</li>
 * <li>Register a window-close handler to save state before exit</li>
 * </ul>
 * </p>
 */
public class MusicPlayerApp extends Application {

    private static final Logger LOG = Logger.getLogger(MusicPlayerApp.class.getName());

    @Override
    public void start(Stage primaryStage) throws IOException {
        // Load FXML — the FXMLLoader creates and calls initialize() on MainController
        FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/com/musicplayer/fxml/main.fxml"));
        javafx.scene.layout.Pane root = loader.load();
        MainController controller = loader.getController();

        // Load persisted settings for window geometry
        PersistenceService persistence = new PersistenceService();
        AppSettings settings = persistence.loadSettings();

        // Create scene with persisted dimensions
        Scene scene = new Scene(root, settings.getWindowWidth(), settings.getWindowHeight());

        // Hand the scene to the controller (keyboard shortcuts + theme)
        controller.setScene(scene);

        // Configure the primary stage
        primaryStage.setTitle("Music Player V2");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(720);
        primaryStage.setMinHeight(480);

        // Restore window position (centre if first run)
        if (settings.getWindowX() >= 0 && settings.getWindowY() >= 0) {
            primaryStage.setX(settings.getWindowX());
            primaryStage.setY(settings.getWindowY());
        }

        // Set application icon
        try (InputStream iconStream = getClass().getResourceAsStream("/com/musicplayer/images/app_icon.png")) {
            if (iconStream != null) {
                primaryStage.getIcons().add(new Image(iconStream));
            }
        }

        // Save state when the user closes the window
        primaryStage.setOnCloseRequest(e -> controller.onWindowClose(primaryStage));

        primaryStage.show();

        // Apply theme and restore last playlist after scene is visible
        controller.postSceneInit();
    }

    /**
     * Application main method — delegates to JavaFX launch machinery.
     * Use {@link Launcher#main} for fat-jar compatibility.
     *
     * @param args command-line arguments (not used)
     */
    public static void main(String[] args) {
        launch(args);
    }
}
