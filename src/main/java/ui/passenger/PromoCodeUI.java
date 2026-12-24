package ui.passenger;

import controller.ReservationController;
import controller.ReservationController.PromoPreview;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import model.Reservation;
import ui.components.Ui;
import util.Money;

/** SD6 Apply Promo Code: the :PromoCodeUI lifeline (a dialog opened from the payment screen). */
public class PromoCodeUI {

    private final ReservationController reservationController = new ReservationController();
    private final Reservation reservation;
    private final TextField code = new TextField();
    private final Label result = new Label();
    private final Button apply = Ui.styled(new Button("Apply code"), "primary");
    private Dialog<ButtonType> dialog;
    private boolean applied;
    private String enteredCode;

    public PromoCodeUI(Reservation reservation) {
        this.reservation = reservation;
    }

    /** SD6 1: selectApplyPromoCode() -> 1.1 requestCode(). Returns true when a code was applied. */
    public boolean selectApplyPromoCode() {
        requestCode();
        Ui.showAndWait(dialog);
        return applied;
    }

    /** SD6 1.1 requestCode(). */
    public void requestCode() {
        dialog = Ui.dialog("Apply a promo code to " + reservation.getReservationId());
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);
        code.setPromptText("e.g. FLAT2000");
        code.textProperty().addListener((o, old, now) -> apply.setDisable(true));   // a changed code must be checked again
        result.setWrapText(true);
        apply.setDisable(true);
        apply.setOnAction(e -> confirmPromoCode());
        Button check = Ui.button("Check code", "secondary", () -> enterCode(code.getText()));
        dialog.getDialogPane().setContent(new VBox(12, Ui.muted("One promo code per reservation. A promo code "
                + "replaces the flat discount only when it gives more."), Ui.row(code, check), result, apply));
    }

    /** SD6 2: enterCode(promoCode) -> 2.1 validatePromoCode(reservation, code). */
    public void enterCode(String promoCode) {
        enteredCode = promoCode;
        code.setText(promoCode);
        try {
            PromoPreview preview = reservationController.validatePromoCode(reservation, promoCode);
            displayNewTotal(preview.discount(), preview.newTotal());
        } catch (util.AppException | IllegalArgumentException | SecurityException e) {
            displayError(e.getMessage());
        }
    }

    /** SD6 2.1.11 displayNewTotal(discount, totalAmount). */
    public void displayNewTotal(double discount, double totalAmount) {
        result.getStyleClass().remove("error-text");
        result.setText("Discount " + Money.format(discount) + ". New total: " + Money.format(totalAmount) + ".");
        apply.setDisable(false);
    }

    /** SD6 2.1.12 / 2.1.13 displayError(reason). */
    public void displayError(String reason) {
        if (!result.getStyleClass().contains("error-text")) {
            result.getStyleClass().add("error-text");
        }
        result.setText(reason);
        apply.setDisable(true);
    }

    /** SD6 3: confirmPromoCode() -> 3.1 applyPromoCode(reservation, code). */
    public void confirmPromoCode() {
        Boolean ok = Ui.call(() -> reservationController.applyPromoCode(reservation, enteredCode));
        if (Boolean.TRUE.equals(ok)) {
            applied = true;
            Reservation updated = Ui.call(() -> reservationController.getReservationDetails(reservation.getReservationId()));
            displayUpdatedSummary(updated == null ? 0 : updated.getFinalAmount());
        }
    }

    /** SD6 3.1.4 displayUpdatedSummary(finalAmount). */
    public void displayUpdatedSummary(double finalAmount) {
        Ui.info("Promo code applied", "The new amount to pay is " + Money.format(finalAmount) + ".");
        dialog.close();
    }
}
