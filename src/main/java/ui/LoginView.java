package ui;

import controller.AuthController;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import ui.components.Ui;

/** Login screen (every role). New passengers can register from here. */
public class LoginView {

    private final AuthController auth = new AuthController();

    public Parent getView() {
        Label brand = Ui.styled(new Label("✈ AeroLine"), "h1");
        TextField login = new TextField();
        login.setPromptText("Email (or username for the Admin)");
        PasswordField password = new PasswordField();
        password.setPromptText("Password");
        Button signIn = Ui.styled(new Button("Sign in"), "primary");
        signIn.setMaxWidth(Double.MAX_VALUE);
        signIn.setDefaultButton(true);
        signIn.setOnAction(e -> {
            if (Ui.call(() -> auth.login(login.getText(), password.getText())) != null) {
                AeroLineApp.showMain();
            }
        });
        Hyperlink register = new Hyperlink("New passenger? Create an account");
        register.setOnAction(e -> new RegisterView().show());

        VBox card = Ui.styled(new VBox(14, brand, Ui.muted("Flight Reservation System"), login, password, signIn,
                register), "login-card");
        card.setMaxWidth(380);
        card.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        card.setAlignment(Pos.CENTER_LEFT);
        StackPane root = Ui.styled(new StackPane(card), "login-bg");
        root.setPadding(new Insets(40));
        return root;
    }
}
