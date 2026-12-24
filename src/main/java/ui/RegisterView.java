package ui;

import controller.AuthController;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import model.AccountData;
import model.Passenger;
import ui.components.Ui;

/** Self-registration of a passenger (same account rules as SD8). */
public class RegisterView {

    private final AuthController auth = new AuthController();

    public void show() {
        Dialog<ButtonType> d = Ui.dialog("Create a passenger account");
        TextField name = new TextField();
        TextField email = new TextField();
        TextField phone = new TextField();
        phone.setPromptText("03001234567");
        DatePicker dob = new DatePicker();
        TextField passport = new TextField();
        passport.setPromptText("AB1234567");
        TextField cnic = new TextField();
        cnic.setPromptText("12345-1234567-1");
        PasswordField password = new PasswordField();
        password.setPromptText("8+ characters, letters and digits");
        PasswordField pin = new PasswordField();
        pin.setPromptText("4 digits");
        d.getDialogPane().setContent(Ui.form("Full name", name, "Email", email, "Phone", phone, "Date of birth", dob,
                "Passport number", passport, "CNIC", cnic, "Password", password, "Wallet PIN", pin));
        d.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            Passenger p = Ui.call(() -> auth.registerPassenger(new AccountData(null, null, name.getText(), dob.getValue(),
                    passport.getText().trim().toUpperCase(), cnic.getText().trim(), phone.getText(), email.getText().trim(),
                    null), password.getText(), pin.getText()));
            if (p == null) {
                e.consume();     // keep the dialog open so the passenger can correct the field
            } else {
                Ui.info("Account created", "Welcome, " + p.getName() + "! Your passenger id is " + p.getUserId()
                        + ". You can sign in now.");
            }
        });
        Ui.showAndWait(d);
    }
}
