package ui.passenger;

import controller.DisruptionController;
import controller.ReservationController;
import javafx.scene.Node;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.image.ImageView;
import javafx.scene.layout.VBox;
import model.Passenger;
import model.Reservation;
import model.ReservationChange;
import model.enums.ReservationStatus;
import services.BoardingPassService.BoardingPass;
import services.QrCodeGenerator;
import ui.Screen;
import ui.components.FlightCard;
import ui.components.Ui;
import util.DateTimeUtil;
import util.Money;
import util.Session;

import java.util.List;

/** SD10 View Reservations: the :ReservationViewUI lifeline, plus the actions on one reservation. */
public class ReservationViewUI implements Screen {

    private final ReservationController reservationController = new ReservationController();
    private final DisruptionController disruptionController = new DisruptionController();
    private final Passenger passenger = (Passenger) Session.requireLogin();
    private final TableView<Reservation> table = reservationTable();
    private final VBox list = new VBox(12);
    private final VBox details = new VBox(12);
    private final Node view;

    public ReservationViewUI() {
        table.getSelectionModel().selectedItemProperty().addListener((o, old, r) -> {
            if (r != null) {
                selectReservation(r.getReservationId());
            }
        });
        view = Ui.page("My reservations", "Click a reservation to see its details and what you can do with it.",
                list, details);
        selectViewReservations();
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        selectViewReservations();
    }

    /** SD10 1: selectViewReservations() -> 1.1 viewReservations(passenger). */
    public void selectViewReservations() {
        List<Reservation> reservationList = Ui.call(() -> reservationController.viewReservations(passenger));
        if (reservationList == null) {
            return;
        }
        if (reservationList.isEmpty()) {
            displayNoReservations();
        } else {
            displayReservationList(reservationList);
        }
    }

    /** SD10 1.1.3 displayReservationList(reservationList). */
    public void displayReservationList(List<Reservation> reservationList) {
        table.getItems().setAll(reservationList);
        list.getChildren().setAll(Ui.card(table));
        details.getChildren().clear();
    }

    /** SD10 1.1.4 displayNoReservations(). */
    public void displayNoReservations() {
        list.getChildren().setAll(Ui.card(Ui.h2("No reservations yet"),
                Ui.muted("Search for a flight to make your first reservation.")));
        details.getChildren().clear();
    }

    /** SD10 2: selectReservation(reservationId) -> 2.1 getReservationDetails(reservationId). */
    public void selectReservation(String reservationId) {
        Reservation r = Ui.call(() -> reservationController.getReservationDetails(reservationId));
        if (r != null) {
            displayReservationDetails(r);
        }
    }

    /** SD10 2.1.3 displayReservationDetails(reservation). */
    public void displayReservationDetails(Reservation r) {
        VBox card = Ui.card(Ui.row(Ui.h2("Reservation " + r.getReservationId()), statusBadge(r.getStatus())),
                Ui.details("Traveler", r.getTraveler().name() + " (" + r.getTraveler().passport() + ")",
                        "Seat", r.getSeat().getSeatNumber() + " · " + r.getSeat().getSeatClass(),
                        "Booked on", DateTimeUtil.dateTime(r.getReservationDate()),
                        "Fare", Money.format(r.getFare()), "Discount", Money.format(r.getDiscountAmount())
                                + (r.getPromoCode() != null ? " (" + r.getPromoCode().getCode() + ")" : ""),
                        "Amount", Money.format(r.getFinalAmount()),
                        r.getStatus() == ReservationStatus.PENDING ? "Pay before" : "Cancellation fee",
                        r.getStatus() == ReservationStatus.PENDING ? DateTimeUtil.dateTime(r.getPaymentDeadline())
                                : Money.format(r.getCancellationFee())));
        var actions = Ui.row();
        if (r.getStatus() == ReservationStatus.PENDING) {
            actions.getChildren().add(Ui.button("Pay now", "primary", () -> {
                new PaymentUI(r).selectMakePayment();
                refreshDetails(r);
            }));
            actions.getChildren().add(Ui.button("Apply promo code", "secondary", () -> {
                new PromoCodeUI(r).selectApplyPromoCode();
                refreshDetails(r);
            }));
        }
        if (r.isEligibleForChange()) {
            actions.getChildren().add(Ui.button("Modify", "secondary", () -> ReservationUI.openFor(r, true)));
        }
        if (r.isEligibleForCancellation()) {
            actions.getChildren().add(Ui.button("Cancel", "danger", () -> ReservationUI.openFor(r, false)));
        }
        if (r.isPaid()) {
            actions.getChildren().add(Ui.button("Boarding pass", "secondary", () -> showBoardingPass(r)));
        }
        card.getChildren().add(actions);

        List<ReservationChange> changes = Ui.call(() -> reservationController.getChangeHistory(r));
        if (changes != null && !changes.isEmpty()) {
            TableView<ReservationChange> history = Ui.table();
            history.setPrefHeight(140);
            history.getColumns().addAll(List.of(Ui.column("Date", c -> DateTimeUtil.dateTime(c.getChangeDate())),
                    Ui.column("Type", ReservationChange::getChangeType),
                    Ui.column("From", c -> c.getOldFlightNumber() + " " + c.getOldSeatNumber()),
                    Ui.column("To", c -> c.getNewFlightNumber() + " " + c.getNewSeatNumber()),
                    Ui.column("Fare difference", c -> Money.format(c.getFareDifference()))));
            history.getItems().setAll(changes);
            card.getChildren().addAll(Ui.h2("Change history"), history);
        }
        var offers = r.isPaid() ? Ui.call(() -> disruptionController.getOffers(r)) : null;
        if (offers != null && !offers.isEmpty()) {
            card.getChildren().add(Ui.h2("Alternative flights offered (no extra cost)"));
            for (var o : offers) {
                card.getChildren().add(FlightCard.of(o.flight(),
                        Ui.button("Accept", "primary", () -> {
                            if (Ui.call(() -> disruptionController.acceptOffer(o.offer())) != null) {
                                Ui.info("Moved", "Your reservation moved to " + o.flight().getFlightNumber() + ".");
                                selectViewReservations();
                            }
                        }),
                        Ui.button("Decline", "secondary", () -> {
                            Ui.run(() -> disruptionController.declineOffer(o.offer()));
                            refreshDetails(r);
                        })));
            }
        }
        details.getChildren().setAll(FlightCard.of(r.getFlight()), card);
    }

    private void refreshDetails(Reservation r) {
        selectViewReservations();
        selectReservation(r.getReservationId());
    }

    private void showBoardingPass(Reservation r) {
        BoardingPass pass = Ui.call(() -> reservationController.getBoardingPass(r));
        if (pass == null) {
            return;
        }
        var d = Ui.<ButtonType>dialog("Boarding pass");
        d.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);
        VBox box = new VBox(12, Ui.details("Passenger", pass.travelerName(), "Passport", pass.passport(),
                "Flight", pass.airline() + " " + pass.flightNumber(), "From → To", pass.from() + " → " + pass.to(),
                "Departure", DateTimeUtil.dateTime(pass.departure()), "Boarding", DateTimeUtil.time(pass.boardingTime()),
                "Gate", pass.gate(), "Seat", pass.seat() + " · " + pass.seatClass()));
        java.awt.image.BufferedImage qr = QrCodeGenerator.isAvailable() ? QrCodeGenerator.generate(pass.qrText(), 180) : null;
        if (qr != null) {
            box.getChildren().add(new ImageView(Ui.toFx(qr)));
        } else {
            box.getChildren().add(Ui.muted(pass.qrText()));
        }
        box.getChildren().add(Ui.row(
                Ui.button("Download PDF", "primary", () -> saveBoardingPassPdf(r, pass)),
                Ui.button("Print", "secondary", () -> {
                    byte[] pdf = Ui.call(() -> reservationController.getBoardingPassPdf(r));
                    if (pdf != null) {
                        Ui.run(() -> services.PdfTools.print(pdf, "Boarding pass " + pass.reservationId()));
                    }
                })));
        d.getDialogPane().setContent(box);
        Ui.showAndWait(d);
    }

    private void saveBoardingPassPdf(Reservation r, BoardingPass pass) {
        byte[] pdf = Ui.call(() -> reservationController.getBoardingPassPdf(r));
        if (pdf == null) {
            return;
        }
        javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
        fc.setInitialFileName("boarding-pass-" + pass.reservationId() + ".pdf");
        fc.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("PDF", "*.pdf"));
        java.io.File f = fc.showSaveDialog(null);
        if (f != null && Ui.call(() -> { services.PdfTools.save(pdf, f); return f; }) != null) {
            Ui.info("Saved", "Boarding pass saved to " + f.getName() + ".");
        }
    }

    /** Reservation table shared with the modify and cancel screens. */
    static TableView<Reservation> reservationTable() {
        TableView<Reservation> t = Ui.table();
        t.getColumns().addAll(List.of(Ui.column("Reservation", Reservation::getReservationId),
                Ui.column("Flight", r -> r.getFlight().getFlightNumber()),
                Ui.column("Route", r -> r.getFlight().getDepartureAirport().getAirportCode() + " → "
                        + r.getFlight().getArrivalAirport().getAirportCode()),
                Ui.column("Departure", r -> DateTimeUtil.dateTime(r.getFlight().getDepartureDateTime())),
                Ui.column("Seat", r -> r.getSeat().getSeatNumber()),
                Ui.column("Traveler", r -> r.getTraveler().name()),
                Ui.column("Amount", r -> Money.format(r.getFinalAmount())),
                Ui.column("Status", Reservation::getStatus)));
        return t;
    }

    private static Label statusBadge(ReservationStatus s) {
        return FlightCard.badge(s.toString(), switch (s) {
            case PENDING -> "badge-amber";
            case CONFIRMED -> "badge-green";
            case MODIFIED -> "badge-blue";
            case CANCELLED -> "badge-red";
        });
    }
}
