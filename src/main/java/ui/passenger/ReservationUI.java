package ui.passenger;

import controller.ReservationController;
import controller.ReservationController.ChangeOptions;
import controller.ReservationController.ChangeQuote;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import model.CancellationPolicy;
import model.Flight;
import model.Passenger;
import model.Reservation;
import model.Seat;
import model.TravelerDetails;
import model.enums.ChangeType;
import ui.MainView;
import ui.Screen;
import ui.components.FlightCard;
import ui.components.SeatMapView;
import ui.components.Ui;
import util.DateTimeUtil;
import util.Money;
import util.Session;

import java.util.List;

/**
 * The :ReservationUI lifeline of SD3 Make Reservation, SD4 Modify Reservation and SD5 Cancel Reservation.
 * Each flow has its own page; the display… methods are the SD messages of the same name.
 */
public class ReservationUI implements Screen {

    private enum Mode { BOOK, MODIFY, CANCEL }

    private final ReservationController reservationController = new ReservationController();
    private final Passenger currentPassenger = (Passenger) Session.requireLogin();
    private final Mode mode;
    private final VBox body = new VBox(14);
    private Node view;

    // SD3 state
    private Flight flight;
    private Seat seat;
    private SeatMapView seatMap;
    private final VBox summary = new VBox(10);

    // SD4 / SD5 state
    private Reservation reservation;
    private ChangeType changeType;
    private Flight newFlight;
    private Seat newSeat;

    private ReservationUI(Mode mode) {
        this.mode = mode;
    }

    /** SD3 1: selectReservedFlight(flightNumber) from the search or compare screen. */
    public static ReservationUI bookFlight(Flight f) {
        ReservationUI ui = new ReservationUI(Mode.BOOK);
        ui.flight = f;
        ui.view = Ui.page("Reserve " + f.getFlightNumber(), "Pick a seat, check the summary and confirm. "
                + "Pay within " + Reservation.PAYMENT_MINUTES + " minutes to keep the seat.", ui.body);
        ui.selectReservedFlight();
        MainView.show(ui.view);
        return ui;
    }

    /** Sidebar "Modify reservation" (SD4 1: selectModifyReservation()). */
    public static ReservationUI modifyScreen() {
        ReservationUI ui = new ReservationUI(Mode.MODIFY);
        ui.view = Ui.page("Modify reservation", "Change the seat or move to another flight on the same route. "
                + "A higher fare is paid from your wallet, a lower one is refunded.", ui.body);
        ui.selectModifyReservation();
        return ui;
    }

    /** Sidebar "Cancel reservation" (SD5 1: selectCancelReservation()). */
    public static ReservationUI cancelScreen() {
        ReservationUI ui = new ReservationUI(Mode.CANCEL);
        ui.view = Ui.page("Cancel reservation", "Fees: 10% more than 72 hours before departure, 30% from 24 to 72 hours, "
                + "60% below 24 hours. Cancellation closes 2 hours before departure.", ui.body);
        ui.selectCancelReservation();
        return ui;
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        if (mode == Mode.MODIFY) {
            selectModifyReservation();
        } else if (mode == Mode.CANCEL) {
            selectCancelReservation();
        }
    }

    // =====================================================================
    // SD3 Make Reservation
    // =====================================================================

    /** SD3 1.1 getAvailableSeats(flight). */
    private void selectReservedFlight() {
        try {
            List<Seat> seatList = reservationController.getAvailableSeats(flight);
            displaySeatDetails(seatList);
        } catch (util.AppException e) {
            displayFlightUnavailable(e.getMessage());
        }
    }

    /** SD3 1.1.5 displaySeatDetails(seatList). The map also draws taken seats so the cabin is clear. */
    public void displaySeatDetails(List<Seat> seatList) {
        seatMap = new SeatMapView(currentPassenger.getUserId());
        seatMap.setOnSelect(s -> selectSeat(s.getSeatNumber()));
        List<Seat> all = Ui.call(() -> reservationController.getSeatMap(flight));
        seatMap.show(all == null ? seatList : all);
        summary.getChildren().setAll(Ui.muted(seatList.size() + " seats available. Click a seat."));
        body.getChildren().setAll(FlightCard.of(flight),
                Ui.row(Ui.card(Ui.h2("Choose your seat"), seatMap.getView()), Ui.card(Ui.h2("Summary"), summary)),
                Ui.button("Back to search", "secondary", () -> MainView.select("search")));
    }

    /** SD3 1.1.6 displayFlightUnavailable(). */
    public void displayFlightUnavailable(String reason) {
        body.getChildren().setAll(Ui.card(Ui.h2("This flight cannot be booked"), Ui.muted(reason)),
                Ui.button("Back to search", "secondary", () -> MainView.select("search")));
    }

    /** SD3 2: selectSeat(seatNumber) -> 2.1 selectSeat(flight, seatNumber). */
    public void selectSeat(String seatNumber) {
        try {
            seat = reservationController.selectSeat(flight, seatNumber);
            seatMap.setSelected(seat.getSeatNumber());
            List<Seat> all = Ui.call(() -> reservationController.getSeatMap(flight));
            if (all != null) {
                seatMap.show(all);
            }
            displayReservationSummary(seat);
        } catch (util.AppException | IllegalArgumentException | SecurityException e) {
            displayError(e.getMessage());
        }
    }

    /** SD3 2.1.7 displayReservationSummary(details), with the traveler choice. */
    public void displayReservationSummary(Seat chosen) {
        double fare = flight.getFare() + chosen.getSurcharge();
        double discount = fare * flight.getFlatDiscountPercent() / 100.0;
        CheckBox self = new CheckBox("I am the traveler");
        self.setSelected(true);
        TextField name = new TextField();
        TextField passport = new TextField();
        TextField phone = new TextField();
        TextField email = new TextField();
        GridPane traveler = Ui.form("Name", name, "Passport", passport, "Phone", phone, "Email", email);
        traveler.setVisible(false);
        traveler.managedProperty().bind(traveler.visibleProperty());
        self.setOnAction(e -> traveler.setVisible(!self.isSelected()));
        Button confirm = Ui.button("Confirm reservation", "primary", () -> confirmReservation(self.isSelected()
                ? null : new TravelerDetails(false, name.getText(), passport.getText().trim().toUpperCase(),
                phone.getText(), email.getText().trim())));
        summary.getChildren().setAll(Ui.details("Flight", flight.getFlightNumber(),
                        "Departure", DateTimeUtil.dateTime(flight.getDepartureDateTime()),
                        "Seat", chosen.getSeatNumber() + " (" + chosen.getSeatClass()
                                + (chosen.isExtraLegroom() ? ", extra legroom" : "") + ")",
                        "Fare", Money.format(fare), "Discount", Money.format(discount),
                        "To pay", Money.format(fare - discount)),
                Ui.muted("The seat is held for you for 10 minutes."), self, traveler, confirm);
    }

    /** SD3 2.1.8 displayError(reason): seat not available or duplicate reservation. */
    public void displayError(String reason) {
        Ui.error("Seat selection", reason);
    }

    /** SD3 3: confirmReservation() -> 3.1 makeReservation(currentPassenger, flight, seat). */
    public void confirmReservation(TravelerDetails traveler) {
        if (seat == null) {
            displayError("Select a seat first.");
            return;
        }
        Reservation r = Ui.call(() -> reservationController.makeReservation(currentPassenger, flight, seat, traveler));
        if (r != null) {
            displayPendingReservation(r);
        }
    }

    /** SD3 3.1.3 displayPendingReservation(reservation). */
    public void displayPendingReservation(Reservation r) {
        reservation = r;
        MainView.refreshTopBar();
        summary.getChildren().setAll(FlightCard.badge("Pending payment", "badge-amber"),
                Ui.details("Reservation", r.getReservationId(), "Seat", r.getSeat().getSeatNumber(),
                        "Traveler", r.getTraveler().name(), "Pay before", DateTimeUtil.dateTime(r.getPaymentDeadline())),
                Ui.button("Proceed to payment", "primary", this::proceedToPayment));
    }

    /** SD3 4: proceedToPayment() -> 4.1 getPaymentAmount(reservation). */
    public void proceedToPayment() {
        Double totalAmount = Ui.call(() -> reservationController.getPaymentAmount(reservation));
        if (totalAmount != null) {
            displayPaymentAmount(totalAmount);
        }
    }

    /** SD3 4.1.3 displayPaymentAmount(totalAmount); the payment itself is SD7 (PaymentUI). */
    public void displayPaymentAmount(double totalAmount) {
        summary.getChildren().add(Ui.details("Amount to pay", Money.format(totalAmount)));
        new PaymentUI(reservation).selectMakePayment();
        MainView.select("reservations");
    }

    // =====================================================================
    // SD4 Modify Reservation
    // =====================================================================

    /** SD4 1: selectModifyReservation() -> 1.1 viewReservations + loop isEligibleForChange. */
    public void selectModifyReservation() {
        List<Reservation> eligibleList = Ui.call(() -> reservationController.getModifiableReservations(currentPassenger));
        if (eligibleList != null) {
            displayEligibleReservations(eligibleList);
        }
    }

    /** SD4 1.1.3 / SD5 1.1.3 displayEligibleReservations(eligibleList). */
    public void displayEligibleReservations(List<Reservation> eligibleList) {
        TableView<Reservation> table = ReservationViewUI.reservationTable();
        table.getItems().setAll(eligibleList);
        table.setPrefHeight(260);
        Button next = Ui.button(mode == Mode.MODIFY ? "Modify selected" : "Cancel selected", "primary", () -> {
            Reservation r = table.getSelectionModel().getSelectedItem();
            if (r == null) {
                Ui.error("Select a reservation", "Click a reservation in the table first.");
            } else {
                selectReservation(r.getReservationId());
            }
        });
        String empty = mode == Mode.MODIFY
                ? "No reservation can be modified now (only paid ones, until 6 hours before departure)."
                : "No reservation can be cancelled now.";
        body.getChildren().setAll(Ui.card(Ui.h2("Your eligible reservations"),
                eligibleList.isEmpty() ? Ui.muted(empty) : table, next));
    }

    /** SD4 2 / SD5 2: selectReservation(reservationId). */
    public void selectReservation(String reservationId) {
        if (mode == Mode.MODIFY) {
            Reservation r = Ui.call(() -> reservationController.getReservationDetails(reservationId));
            if (r != null) {
                reservation = r;
                displayReservationDetails(r);
            }
        } else {
            Reservation r = Ui.call(() -> reservationController.getReservationDetails(reservationId));
            if (r != null) {
                reservation = r;
                CancellationPolicy.Quote quote = Ui.call(() -> reservationController.getCancellationDetails(r));
                if (quote != null) {
                    displayCancellationDetails(quote);
                }
            }
        }
    }

    /** Opens the modify or cancel flow for one reservation (from My reservations). */
    public static ReservationUI openFor(Reservation r, boolean modify) {
        ReservationUI ui = modify ? modifyScreen() : cancelScreen();
        MainView.show(ui.getView());
        ui.selectReservation(r.getReservationId());
        return ui;
    }

    /** SD4 2.1.1 displayReservationDetails(reservation, options). */
    public void displayReservationDetails(Reservation r) {
        ToggleGroup group = new ToggleGroup();
        RadioButton seatChange = new RadioButton("Change seat (same flight)");
        RadioButton flightChange = new RadioButton("Change flight (same route)");
        seatChange.setToggleGroup(group);
        flightChange.setToggleGroup(group);
        seatChange.setSelected(true);
        body.getChildren().setAll(FlightCard.of(r.getFlight()),
                Ui.card(Ui.h2("Reservation " + r.getReservationId()), Ui.details("Seat", r.getSeat().getSeatNumber(),
                        "Paid", Money.format(r.getFinalAmount()), "Traveler", r.getTraveler().name()),
                        seatChange, flightChange,
                        Ui.button("Show options", "primary", () -> selectModification(seatChange.isSelected()
                                ? ChangeType.SEAT : ChangeType.FLIGHT))),
                Ui.button("Back", "secondary", this::selectModifyReservation));
    }

    /** SD4 3: selectModification(changeType) -> 3.1 getChangeOptions(reservation, changeType). */
    public void selectModification(ChangeType type) {
        changeType = type;
        ChangeOptions options = Ui.call(() -> reservationController.getChangeOptions(reservation, type));
        if (options != null) {
            displayOptions(options);
        }
    }

    /** SD4 3.1.3 displayOptions(options): a seat map, or the other flights on the route. */
    public void displayOptions(ChangeOptions options) {
        VBox box = new VBox(12);
        if (changeType == ChangeType.SEAT) {
            newFlight = reservation.getFlight();
            box.getChildren().addAll(Ui.h2("Choose a new seat"), seatMapFor(newFlight));
        } else {
            box.getChildren().add(Ui.h2("Choose another flight"));
            if (options.flights().isEmpty()) {
                box.getChildren().add(Ui.muted("No other open flight on this route."));
            }
            for (Flight f : options.flights()) {
                box.getChildren().add(FlightCard.of(f, Ui.button("Choose", "primary", () -> {
                    newFlight = f;
                    List<Seat> seats = Ui.call(() -> reservationController.getAvailableSeats(f));
                    if (seats != null) {
                        box.getChildren().setAll(Ui.h2("Choose a seat on " + f.getFlightNumber()), seatMapFor(f));
                    }
                })));
            }
        }
        body.getChildren().setAll(FlightCard.of(reservation.getFlight()), Ui.card(box),
                Ui.button("Back", "secondary", () -> displayReservationDetails(reservation)));
    }

    private Node seatMapFor(Flight f) {
        SeatMapView map = new SeatMapView(currentPassenger.getUserId());
        List<Seat> all = Ui.call(() -> reservationController.getSeatMap(f));
        map.setSelected(f.getFlightId() == reservation.getFlight().getFlightId()
                ? reservation.getSeat().getSeatNumber() : null);
        map.show(all == null ? List.of() : all);
        map.setOnSelect(s -> selectNewFlight(s));
        return map.getView();
    }

    /** SD4 4: selectNewFlight(newSelection) -> 4.1 checkChange(reservation, changeType, flight, seat). */
    public void selectNewFlight(Seat chosenSeat) {
        newSeat = chosenSeat;
        try {
            ChangeQuote quote = reservationController.checkChange(reservation, changeType, newFlight, chosenSeat);
            displayFareDifference(quote);
        } catch (util.AppException | IllegalArgumentException | SecurityException e) {
            displayError(e.getMessage());
        }
    }

    /** SD4 4.1.7 displayFareDifference(fareDifference). */
    public void displayFareDifference(ChangeQuote q) {
        String diff = q.difference() > 0 ? "You pay " + Money.format(q.difference()) + " from your wallet."
                : q.difference() < 0 ? "You get " + Money.format(-q.difference()) + " back to your wallet."
                : "No fare difference.";
        if (Ui.confirm("Confirm the change", q.oldFlightNumber() + " seat " + q.oldSeat() + "  →  "
                + q.newFlightNumber() + " seat " + q.newSeat() + "\nNew amount: " + Money.format(q.newAmount())
                + "\n" + diff)) {
            confirmModification(q.difference());
        }
    }

    /** SD4 5: confirmModification() -> 5.1 modifyReservation(reservation, changeType, flight, seat). */
    public void confirmModification(double difference) {
        String pin = null;
        if (difference > 0) {
            pin = Ui.askPin("Enter your wallet PIN to pay " + Money.format(difference) + ".").orElse(null);
            if (pin == null) {
                return;
            }
        }
        String finalPin = pin;
        Reservation r = Ui.call(() -> reservationController.modifyReservation(reservation, changeType, newFlight,
                newSeat, finalPin));
        if (r != null) {
            displayConfirmation(r);
        }
    }

    // =====================================================================
    // SD5 Cancel Reservation
    // =====================================================================

    /** SD5 1: selectCancelReservation() -> 1.1 viewReservations + loop isEligibleForCancellation. */
    public void selectCancelReservation() {
        List<Reservation> eligibleList = Ui.call(() -> reservationController.getCancellableReservations(currentPassenger));
        if (eligibleList != null) {
            displayEligibleReservations(eligibleList);
        }
    }

    /** SD5 2.1.3 displayCancellationDetails(refundAmount). */
    public void displayCancellationDetails(CancellationPolicy.Quote quote) {
        body.getChildren().setAll(FlightCard.of(reservation.getFlight()),
                Ui.card(Ui.h2("Cancel " + reservation.getReservationId() + "?"),
                        Ui.details("Paid", Money.format(reservation.isPaid() ? reservation.getFinalAmount() : 0),
                                "Fee", Money.format(quote.fee()) + " (" + quote.percent() + "%)",
                                "Refund", Money.format(quote.refund())),
                        Ui.muted(quote.message()),
                        Ui.row(Ui.button("Confirm cancellation", "danger", this::confirmCancellation),
                                Ui.button("Keep reservation", "secondary", this::selectCancelReservation))));
    }

    /** SD5 3: confirmCancellation() -> 3.1 cancelReservation(reservation). */
    public void confirmCancellation() {
        Reservation r = Ui.call(() -> reservationController.cancelReservation(reservation));
        if (r != null) {
            displayConfirmation(r);
        }
    }

    /** SD4 5.1.5 / SD5 3.1.5 displayConfirmation(reservation). */
    public void displayConfirmation(Reservation r) {
        MainView.refreshTopBar();
        String text = mode == Mode.MODIFY
                ? "Reservation " + r.getReservationId() + " now has seat " + r.getSeat().getSeatNumber() + " on "
                + r.getFlight().getFlightNumber() + ". New amount: " + Money.format(r.getFinalAmount()) + "."
                : "Reservation " + r.getReservationId() + " is cancelled. Any refund is in your wallet.";
        body.getChildren().setAll(Ui.card(FlightCard.badge(mode == Mode.MODIFY ? "Modified" : "Cancelled",
                mode == Mode.MODIFY ? "badge-green" : "badge-red"), new Label(text),
                Ui.button("My reservations", "primary", () -> MainView.select("reservations"))));
    }
}
