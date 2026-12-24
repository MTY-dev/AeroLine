package ui.passenger;

import controller.WalletController;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import model.Transaction;
import model.Wallet;
import ui.MainView;
import ui.Screen;
import ui.components.Ui;
import util.DateTimeUtil;
import util.Money;

import java.util.List;

/** Wallet: balance, top-up, PIN change and transaction history. */
public class WalletView implements Screen {

    private final WalletController walletController = new WalletController();
    private final Label balance = Ui.styled(new Label(), "big");
    private final TableView<Transaction> history = Ui.table();
    private final Node view;

    public WalletView() {
        history.getColumns().addAll(List.of(Ui.column("Date", t -> DateTimeUtil.dateTime(t.getDateTime())),
                Ui.column("Id", Transaction::getTransactionId), Ui.column("Type", Transaction::getType),
                Ui.column("Amount", t -> Money.format(t.getAmount())),
                Ui.column("Reservation", Transaction::getReservationId), Ui.column("Details", Transaction::getDescription)));
        TextField amount = new TextField();
        amount.setPromptText("Amount in PKR");
        PasswordField pin = new PasswordField();
        pin.setPromptText("PIN");
        var topUp = Ui.button("Top up", "primary", () -> {
            double value;
            try {
                value = Double.parseDouble(amount.getText().trim());
            } catch (NumberFormatException e) {
                Ui.error("Top up", "Enter the amount as a number.");
                return;
            }
            if (Ui.call(() -> walletController.topUp(value, pin.getText())) != null) {
                amount.clear();
                pin.clear();
                refresh();
            }
        });
        PasswordField oldPin = new PasswordField();
        oldPin.setPromptText("Current PIN");
        PasswordField newPin = new PasswordField();
        newPin.setPromptText("New PIN");
        var change = Ui.button("Change PIN", "secondary", () -> {
            if (Ui.run(() -> walletController.changePin(oldPin.getText(), newPin.getText()))) {
                Ui.info("Wallet PIN", "Your PIN was changed.");
                oldPin.clear();
                newPin.clear();
            }
        });
        view = Ui.page("Wallet", "Payments, refunds and top-ups. Payments need your 4-digit PIN.",
                Ui.card(Ui.muted("Balance"), balance), Ui.row(Ui.card(Ui.h2("Top up"), Ui.row(amount, pin, topUp)),
                        Ui.card(Ui.h2("PIN"), Ui.row(oldPin, newPin, change))),
                Ui.card(Ui.h2("Transactions"), history));
        refresh();
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        Wallet w = Ui.call(walletController::getWallet);
        if (w != null) {
            balance.setText(Money.format(w.getBalance()));
            history.getItems().setAll(w.getTransactions());
        }
        MainView.refreshTopBar();
    }
}
