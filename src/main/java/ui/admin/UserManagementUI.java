package ui.admin;

import controller.UserManagementController;
import javafx.scene.Node;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import model.AccountData;
import model.Airline;
import model.FlightOperationManager;
import model.Passenger;
import model.User;
import model.enums.AccountStatus;
import model.enums.UserRole;
import ui.Screen;
import ui.components.Ui;
import util.DateTimeUtil;

import java.util.List;

/** SD8 Manage Users: the :UserManagementUI lifeline (Admin). */
public class UserManagementUI implements Screen {

    private final UserManagementController userController = new UserManagementController();
    private final TableView<User> table = Ui.table();
    private final ComboBox<UserRole> roleFilter = new ComboBox<>();
    private final ComboBox<AccountStatus> statusFilter = new ComboBox<>();
    private final TextField search = new TextField();
    private final Node view;

    public UserManagementUI() {
        view = displayManagementOptions();
        refresh();
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        List<User> users = Ui.call(() -> userController.search(roleFilter.getValue(), statusFilter.getValue(),
                search.getText()));
        if (users != null) {
            table.getItems().setAll(users);
        }
    }

    /** SD8 1.1 displayManagementOptions() (after 1: selectManageUsers()). */
    public Node displayManagementOptions() {
        roleFilter.getItems().add(null);
        roleFilter.getItems().addAll(UserRole.values());
        roleFilter.setPromptText("All roles");
        statusFilter.getItems().add(null);
        statusFilter.getItems().addAll(AccountStatus.values());
        statusFilter.setPromptText("Any status");
        search.setPromptText("Search id, name, email");
        roleFilter.setOnAction(e -> refresh());
        statusFilter.setOnAction(e -> refresh());
        search.setOnAction(e -> refresh());
        table.getColumns().addAll(List.of(Ui.column("Id", User::getUserId), Ui.column("Role", User::getUserRole),
                Ui.column("Name", User::getDisplayName), Ui.column("Email", User::getEmail),
                Ui.column("Phone", User::getPhoneNumber), Ui.column("Status", User::getStatus),
                Ui.column("Created", u -> DateTimeUtil.dateTime(u.getCreatedAt()))));
        table.setPrefHeight(440);
        return Ui.page("Manage users", "Add, edit, deactivate or delete accounts.",
                Ui.card(Ui.row(roleFilter, statusFilter, search, Ui.button("Search", "secondary", this::refresh),
                        Ui.spacer(), Ui.button("Add user", "primary", this::selectAddUser)), table,
                        Ui.row(Ui.button("Edit", "secondary", this::edit),
                                Ui.button("Activate", "secondary", () -> setStatus(AccountStatus.ACTIVE)),
                                Ui.button("Deactivate", "secondary", () -> setStatus(AccountStatus.INACTIVE)),
                                Ui.button("Reset password", "secondary", this::resetPassword),
                                Ui.button("Delete", "danger", this::delete))));
    }

    /** SD8 2: selectAddUser() -> 2.1 displayUserForm(). */
    public void selectAddUser() {
        displayUserForm(null);
    }

    /** SD8 2.1 displayUserForm(): the fields follow the role (passenger, manager, admin). */
    public void displayUserForm(User existing) {
        Dialog<ButtonType> d = Ui.dialog(existing == null ? "Add user" : "Edit " + existing.getUserId());
        ComboBox<UserRole> role = new ComboBox<>();
        role.getItems().setAll(UserRole.values());
        role.setValue(existing == null ? UserRole.PASSENGER : existing.getUserRole());
        role.setDisable(existing != null);
        TextField name = new TextField(existing == null ? "" : existing.getName());
        TextField email = new TextField(existing == null ? "" : existing.getEmail());
        TextField phone = new TextField(existing == null ? "" : existing.getPhoneNumber());
        TextField username = new TextField(existing == null ? "" : existing.getUsername());
        DatePicker dob = new DatePicker();
        TextField passport = new TextField();
        TextField cnic = new TextField();
        ComboBox<Airline> airline = new ComboBox<>();
        List<Airline> airlines = Ui.call(userController::getAirlines);
        if (airlines != null) {
            airline.getItems().setAll(airlines);
        }
        if (existing instanceof Passenger p) {
            dob.setValue(p.getDateOfBirth());
            passport.setText(p.getPassportNumber());
            cnic.setText(p.getCnic());
        } else if (existing instanceof FlightOperationManager m) {
            dob.setValue(m.getDateOfBirth());
            cnic.setText(m.getCnic());
            airline.getItems().stream().filter(a -> a.getAirlineId() == m.getAirline().getAirlineId()).findFirst()
                    .ifPresent(airline::setValue);
        }
        PasswordField password = new PasswordField();
        PasswordField pin = new PasswordField();
        Runnable roleFields = () -> {
            UserRole r = role.getValue();
            boolean admin = r == UserRole.ADMIN;
            name.setDisable(admin);
            email.setDisable(admin);
            phone.setDisable(admin);
            username.setDisable(!admin);
            dob.setDisable(admin);
            passport.setDisable(r != UserRole.PASSENGER);
            cnic.setDisable(admin);
            airline.setDisable(r != UserRole.MANAGER);
            pin.setDisable(r != UserRole.PASSENGER || existing != null);
            password.setDisable(existing != null);
        };
        role.setOnAction(e -> roleFields.run());
        roleFields.run();
        d.getDialogPane().setContent(Ui.form("Role", role, "Name", name, "Email", email, "Phone", phone,
                "Username (Admin)", username, "Date of birth", dob, "Passport", passport, "CNIC", cnic,
                "Airline (manager)", airline, "Password", password, "Wallet PIN (passenger)", pin));
        d.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            AccountData details = new AccountData(existing == null ? null : existing.getUserId(), username.getText(),
                    name.getText(), dob.getValue(), passport.getText().trim().toUpperCase(), cnic.getText().trim(),
                    phone.getText(), email.getText().trim(), airline.getValue() == null ? null
                    : airline.getValue().getAirlineId());
            boolean ok = existing == null
                    ? enterUserDetails(name.getText(), email.getText().trim(), phone.getText(), role.getValue(), details,
                    password.getText(), pin.getText())
                    : Ui.call(() -> userController.updateAccount(details)) != null;
            if (!ok) {
                e.consume();
            }
        });
        Ui.showAndWait(d);
        refresh();
    }

    /** SD8 3: enterUserDetails(name, email, phoneNumber, role) -> 3.1 addAccount(name, email, phoneNumber, role). */
    public boolean enterUserDetails(String name, String email, String phoneNumber, UserRole role, AccountData details,
                                    String password, String pin) {
        try {
            User user = userController.addAccount(name, email, phoneNumber, role, details, password, pin);
            displayUserCreationConfirmation(user.getUserId());
            return true;
        } catch (util.AppException | IllegalArgumentException | SecurityException e) {
            displayError(e.getMessage());
            return false;
        }
    }

    /** SD8 3.1.6 displayUserCreationConfirmation(userId). */
    public void displayUserCreationConfirmation(String userId) {
        Ui.info("User created", "The account " + userId + " was created and is Active.");
    }

    /** SD8 3.1.7 displayError(reason). */
    public void displayError(String reason) {
        Ui.error("The account was not created", reason);
    }

    private User selected() {
        User u = table.getSelectionModel().getSelectedItem();
        if (u == null) {
            Ui.error("Select an account", "Click an account in the table first.");
        }
        return u;
    }

    private void edit() {
        User u = selected();
        if (u != null) {
            User full = Ui.call(() -> userController.getAccount(u.getUserId()));
            if (full != null) {
                displayUserForm(full);
            }
        }
    }

    private void setStatus(AccountStatus status) {
        User u = selected();
        if (u != null && Ui.run(() -> userController.setStatus(u, status))) {
            refresh();
        }
    }

    private void resetPassword() {
        User u = selected();
        if (u == null) {
            return;
        }
        TextInputDialog d = new TextInputDialog();
        d.setHeaderText("New password for " + u.getUserId());
        Ui.showAndWait(d).ifPresent(p -> {
            if (Ui.run(() -> userController.resetPassword(u, p))) {
                Ui.info("Password", "The password was reset.");
            }
        });
    }

    private void delete() {
        User u = selected();
        if (u != null && Ui.confirm("Delete account", "Delete " + u.getUserId() + "? This cannot be undone.")
                && Ui.run(() -> userController.deleteAccount(u.getUserId()))) {
            refresh();
        }
    }
}
