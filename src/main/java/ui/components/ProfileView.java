package ui.components;

import controller.AuthController;
import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import model.AccountData;
import model.Admin;
import model.FlightOperationManager;
import model.Passenger;
import model.User;
import ui.Screen;

/** My profile: own details and password (every role). A manager cannot change airline, CNIC or date of birth. */
public class ProfileView implements Screen {

    private final AuthController auth = new AuthController();
    private final Node view;

    public ProfileView() {
        User u = auth.getProfile();
        TextField username = new TextField(u.getUsername());
        TextField name = new TextField(u.getName());
        TextField email = new TextField(u.getEmail());
        TextField phone = new TextField(u.getPhoneNumber());
        TextField passport = new TextField();
        TextField cnic = new TextField();
        DatePicker dob = new DatePicker();
        GridPane form;
        if (u instanceof Admin) {
            form = Ui.form("Username", username);
        } else if (u instanceof Passenger p) {
            passport.setText(p.getPassportNumber());
            cnic.setText(p.getCnic());
            dob.setValue(p.getDateOfBirth());
            form = Ui.form("Name", name, "Email", email, "Phone", phone, "Passport", passport, "CNIC", cnic,
                    "Date of birth", dob);
        } else {
            FlightOperationManager m = (FlightOperationManager) u;
            form = Ui.form("Name", name, "Email", email, "Phone", phone);
            form.add(Ui.muted("Airline: " + m.getAirline().getName() + " · CNIC " + m.getCnic()
                    + " (changed by the Admin)"), 1, 3);
        }
        var save = Ui.button("Save", "primary", () -> {
            if (Ui.call(() -> auth.updateOwnProfile(new AccountData(u.getUserId(), username.getText(), name.getText(),
                    dob.getValue(), passport.getText().trim().toUpperCase(), cnic.getText().trim(), phone.getText(),
                    email.getText().trim(), null))) != null) {
                Ui.info("Profile", "Your details were saved.");
            }
        });
        PasswordField oldPassword = new PasswordField();
        PasswordField newPassword = new PasswordField();
        var change = Ui.button("Change password", "secondary", () -> {
            if (Ui.run(() -> auth.changePassword(oldPassword.getText(), newPassword.getText()))) {
                Ui.info("Password", "Your password was changed.");
                oldPassword.clear();
                newPassword.clear();
            }
        });
        view = Ui.page("My profile", u.getUserId() + " · " + u.getUserRole(), Ui.card(Ui.h2("Details"), form, save),
                Ui.card(Ui.h2("Password"), Ui.form("Current password", oldPassword, "New password", newPassword), change));
    }

    @Override
    public Node getView() {
        return view;
    }
}
