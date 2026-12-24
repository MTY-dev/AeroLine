package ui;

import controller.ApplicationController;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;
import ui.components.Ui;
import util.AppException;
import javafx.scene.image.Image;
import java.util.Objects;

/** JavaFX application: checks the database, starts the hold sweeper and opens the login screen. */
public class AeroLineApp extends Application {

    private static Stage primaryStage;
    private final ApplicationController application = new ApplicationController();

    @Override
    public void start(Stage stage) {
        primaryStage = stage;
        Image appIcon = new Image(
                Objects.requireNonNull(
                        getClass().getResourceAsStream(
                                "/images/aeroline-icon.png"
                        )
                )
        );
        primaryStage.getIcons().add(appIcon);

        stage.setTitle("AeroLine - Flight Reservation System");
        stage.setMinWidth(1100);
        stage.setMinHeight(720);
        if (!databaseReachable()) {
            return;
        }
        showLogin();
        stage.show();
    }

    @Override
    public void stop() {
        application.stop();
    }

    public static void showLogin() {
        setScene(new LoginView().getView());
    }

    public static void showMain() {
        setScene(new MainView().getView());
    }

    private static void setScene(javafx.scene.Parent root) {
        Scene scene = new Scene(root, 1240, 800);
        ui.components.ThemeManager.apply(scene);
        primaryStage.setScene(scene);
    }

    /** Lets another launcher (or the UI test) provide the window. */
    public static void useStage(Stage stage) {
        primaryStage = stage;
    }

    public static Stage stage() {
        return primaryStage;
    }

    private boolean databaseReachable() {
        try {
            application.start();
            return true;
        } catch (AppException e) {
            Ui.error("AeroLine cannot connect to the database", e.getMessage()
                    + "\n\nCheck that MySQL is running on localhost:3306, that AeroLineDB was created with the "
                    + "project scripts, and that config/aeroline.properties has the right password.");
            return false;
        }
    }
}
