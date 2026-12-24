package ui.passenger;

import controller.PaymentController;
import controller.PaymentController.PaymentSummary;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import model.Reservation;
import model.Transaction;
import ui.MainView;
import ui.components.Ui;
import util.Money;

import java.time.LocalDateTime;

/** SD7 Make Payment: the :PaymentUI lifeline (a dialog opened from the booking flow or My reservations). */
public class PaymentUI {

    private final PaymentController paymentController = new PaymentController();
    private final Reservation reservation;
    private Dialog<ButtonType> dialog;
    private final VBox content = new VBox(12);
    private Timeline countdown;

    public PaymentUI(Reservation reservation) {
        this.reservation = reservation;
    }

    /** SD7 1: selectMakePayment(reservationId) -> 1.1 getPaymentSummary(reservation). */
    public void selectMakePayment() {
        dialog = Ui.dialog("Pay reservation " + reservation.getReservationId());
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().setPrefWidth(460);
        if (loadSummary()) {
            dialog.setOnHidden(e -> {
                if (countdown != null) {
                    countdown.stop();
                }
                MainView.refreshTopBar();
            });
            Ui.showAndWait(dialog);
        }
    }

    private boolean loadSummary() {
        PaymentSummary summary = Ui.call(() -> paymentController.getPaymentSummary(reservation));
        if (summary == null) {
            return false;
        }
        displayPaymentSummary(summary.totalAmount(), summary.walletBalance(), summary.reservation());
        return true;
    }

    /** SD7 1.1.5 displayPaymentSummary(totalAmount, walletBalance). */
    public void displayPaymentSummary(double totalAmount, double walletBalance, Reservation r) {
        Label timer = Ui.styled(new Label(), "countdown");
        if (countdown != null) {
            countdown.stop();
        }
        countdown = new Timeline(new KeyFrame(Duration.seconds(1), e -> timer.setText(remaining(r))));
        countdown.setCycleCount(Timeline.INDEFINITE);
        countdown.play();
        timer.setText(remaining(r));
        Button pay = Ui.button("Pay " + Money.format(totalAmount), "primary", this::confirmPayment);
        Button promo = Ui.button("Apply promo code", "secondary", () -> {
            if (new PromoCodeUI(r).selectApplyPromoCode()) {
                loadSummary();
            }
        });
        promo.setDisable(r.getPromoCode() != null);
        content.getChildren().setAll(Ui.details("Flight", r.getFlight().getFlightNumber(),
                        "Seat", r.getSeat().getSeatNumber(), "Fare", Money.format(r.getFare()),
                        "Discount", Money.format(r.getDiscountAmount())
                                + (r.getPromoCode() != null ? "  (" + r.getPromoCode().getCode() + ")" : ""),
                        "Total", Money.format(totalAmount), "Wallet balance", Money.format(walletBalance)),
                timer, Ui.row(promo, pay));
    }

    /** SD7 2: confirmPayment() -> 2.1 makePayment(reservation). The wallet PIN is asked first. */
    public void confirmPayment() {
        String pin = Ui.askPin("Enter your wallet PIN to pay.").orElse(null);
        if (pin == null) {
            return;
        }
        try {
            Transaction t = paymentController.makePayment(reservation, pin);
            displayPaymentConfirmation(t);
        } catch (PaymentController.InsufficientBalanceException e) {
            displayInsufficientBalance(e.getMessage());
        } catch (PaymentController.PaymentExpiredException e) {
            displayPaymentNotPossible(e.getMessage());
        } catch (RuntimeException e) {
            Ui.run(() -> {
                throw e;
            });
        }
    }

    /** SD7 2.1.8 displayPaymentConfirmation(transaction). */
    public void displayPaymentConfirmation(Transaction t) {
        Ui.info("Payment successful", "Reservation " + reservation.getReservationId() + " is confirmed.\n"
                + "Transaction " + t.getTransactionId() + ": " + Money.format(t.getAmount()) + " paid from your wallet.");
        dialog.close();
    }

    /** SD7 2.1.9 displayInsufficientBalance(). */
    public void displayInsufficientBalance(String message) {
        Ui.error("Insufficient balance", message);
    }

    /** SD7 2.1.10 displayPaymentNotPossible(). */
    public void displayPaymentNotPossible(String message) {
        Ui.error("Payment not possible", message);
        dialog.close();
    }

    private static String remaining(Reservation r) {
        if (r.getPaymentDeadline() == null) {
            return "";
        }
        long s = java.time.Duration.between(LocalDateTime.now(), r.getPaymentDeadline()).getSeconds();
        return s <= 0 ? "The payment time has run out." : String.format("Time left to pay: %d:%02d", s / 60, s % 60);
    }
}
