package ui.manager;

import controller.FlightManagementController;
import javafx.scene.Node;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import model.Airport;
import model.Flight;
import model.FlightDetails;
import model.FlightHistory;
import model.enums.FlightStatus;
import ui.Screen;
import ui.components.SeatMapView;
import ui.components.Ui;
import util.DateTimeUtil;
import util.Money;
import util.Session;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

/** SD9 Manage Flights: the :FlightManagementUI lifeline (Flight Operation Manager). */
public class FlightManagementUI implements Screen {

    private final FlightManagementController flightController = new FlightManagementController();
    private final TableView<Flight> table = flightTable();
    private final Node view;

    public FlightManagementUI() {
        view = displayFlightOperations();
        refresh();
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        List<Flight> flights = Ui.call(flightController::listFlights);
        if (flights != null) {
            table.getItems().setAll(flights);
        }
    }

    /** SD9 1.1 displayFlightOperations() (after 1: selectManageFlights()). */
    public Node displayFlightOperations() {
        table.setPrefHeight(470);
        return Ui.page("Manage flights", "Flights of your airline. New flights get the next flight number of the airline.",
                Ui.card(Ui.row(Ui.button("Create flight", "primary", this::selectCreateFlight), Ui.spacer()), table,
                        Ui.row(Ui.button("Edit / reschedule", "secondary", this::edit),
                                Ui.button("Change status", "secondary", this::changeStatus),
                                Ui.button("Cancel flight", "danger", this::cancel),
                                Ui.button("Remove", "secondary", this::remove),
                                Ui.button("Status history", "secondary", () -> showHistory(flightController, selected())),
                                Ui.button("Seat map", "secondary", this::seatMap))));
    }

    /** SD9 2: selectCreateFlight() -> 2.1 displayFlightForm(). */
    public void selectCreateFlight() {
        displayFlightForm(null);
    }

    /** SD9 2.1 displayFlightForm(): new flight, or edit of an existing one. */
    public void displayFlightForm(Flight existing) {
        Dialog<ButtonType> d = Ui.dialog(existing == null ? "Create flight" : "Edit " + existing.getFlightNumber());
        ComboBox<Airport> from = new ComboBox<>();
        ComboBox<Airport> to = new ComboBox<>();
        List<Airport> airports = Ui.call(flightController::getAirports);
        if (airports != null) {
            from.getItems().setAll(airports);
            to.getItems().setAll(airports);
        }
        DatePicker depDate = new DatePicker(LocalDate.now().plusDays(7));
        TextField depTime = new TextField("10:00");
        DatePicker arrDate = new DatePicker(LocalDate.now().plusDays(7));
        TextField arrTime = new TextField("12:00");
        TextField fare = new TextField();
        Spinner<Integer> seats = new Spinner<>(6, 300, 120, 6);
        if (existing != null) {
            select(from, existing.getDepartureAirport().getAirportCode());
            select(to, existing.getArrivalAirport().getAirportCode());
            depDate.setValue(existing.getDepartureDateTime().toLocalDate());
            depTime.setText(existing.getDepartureDateTime().toLocalTime().toString());
            arrDate.setValue(existing.getArrivalDateTime().toLocalDate());
            arrTime.setText(existing.getArrivalDateTime().toLocalTime().toString());
            fare.setText(String.valueOf((long) existing.getFare()));
            seats.getValueFactory().setValue(existing.getTotalSeats());
            seats.setDisable(true);
        }
        d.getDialogPane().setContent(Ui.form("From", from, "To", to, "Departure date", depDate,
                "Departure time (HH:mm)", depTime, "Arrival date", arrDate, "Arrival time (HH:mm)", arrTime,
                "Fare (PKR)", fare, "Total seats", seats));
        d.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            FlightDetails details;
            try {
                details = new FlightDetails(from.getValue() == null ? null : from.getValue().getAirportCode(),
                        to.getValue() == null ? null : to.getValue().getAirportCode(),
                        LocalDateTime.of(depDate.getValue(), LocalTime.parse(depTime.getText().trim())),
                        LocalDateTime.of(arrDate.getValue(), LocalTime.parse(arrTime.getText().trim())),
                        Double.parseDouble(fare.getText().trim()), seats.getValue());
            } catch (RuntimeException ex) {
                displayError("Enter both dates, the times as HH:mm and the fare as a number.");
                e.consume();
                return;
            }
            boolean ok = existing == null ? enterFlightDetails(details)
                    : Ui.call(() -> flightController.updateFlight(existing, details)) != null;
            if (!ok) {
                e.consume();
            }
        });
        Ui.showAndWait(d);
        refresh();
    }

    /** SD9 3: enterFlightDetails(details) -> 3.1 createFlight(details). */
    public boolean enterFlightDetails(FlightDetails details) {
        try {
            Flight flight = flightController.createFlight(details);
            displayFlightCreationDetails(flight.getFlightNumber());
            return true;
        } catch (util.AppException | IllegalArgumentException | SecurityException e) {
            displayError(e.getMessage());
            return false;
        }
    }

    /** SD9 3.1.6 displayFlightCreationDetails(flightNumber). */
    public void displayFlightCreationDetails(String flightNumber) {
        Ui.info("Flight created", "Flight " + flightNumber + " was created with status Scheduled and all its seats.");
    }

    /** SD9 3.1.7 displayError(reason). */
    public void displayError(String reason) {
        Ui.error("The flight was not saved", reason);
    }

    private Flight selected() {
        Flight f = table.getSelectionModel().getSelectedItem();
        if (f == null) {
            Ui.error("Select a flight", "Click a flight in the table first.");
        }
        return f;
    }

    private void edit() {
        Flight f = selected();
        if (f != null) {
            displayFlightForm(f);
        }
    }


    private void changeStatus() {
        Flight f = selected();
        if (f == null) {
            return;
        }
        List<FlightStatus> next = Arrays.stream(FlightStatus.values()).filter(f::canChangeTo).toList();
        if (next.isEmpty()) {
            Ui.info("Change status", "A " + f.getStatus() + " flight cannot change any more.");
            return;
        }
        ChoiceDialog<FlightStatus> d = new ChoiceDialog<>(next.get(0), next);
        d.setHeaderText(f.getFlightNumber() + " is " + f.getStatus() + ". New status:");
        Ui.showAndWait(d).ifPresent(s -> {
            if (s == FlightStatus.CANCELLED) {
                cancel();
            } else if (Ui.call(() -> flightController.changeStatus(f, s)) != null) {
                refresh();
            }
        });
    }

    private void cancel() {
        Flight f = selected();
        if (f != null && Ui.confirm("Cancel " + f.getFlightNumber(), "Paid passengers get alternative flights "
                + "offered; everyone else is cancelled and refunded in full. Continue?")
                && Ui.run(() -> flightController.cancelFlight(f))) {
            Ui.info("Flight cancelled", f.getFlightNumber() + " is cancelled. See the Disruption manager for the passengers.");
            refresh();
        }
    }

    private void remove() {
        Flight f = selected();
        if (f != null && Ui.confirm("Remove " + f.getFlightNumber(), "Remove this flight? Only flights without "
                + "reservations can be removed.") && Ui.run(() -> flightController.removeFlight(f))) {
            refresh();
        }
    }

    private void seatMap() {
        Flight f = selected();
        if (f == null) {
            return;
        }
        var seats = Ui.call(() -> flightController.getSeats(f));
        if (seats != null) {
            SeatMapView map = new SeatMapView(Session.requireLogin().getUserId());
            map.show(seats);
            var d = Ui.<ButtonType>dialog("Seat map " + f.getFlightNumber());
            d.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);
            var scroll = new javafx.scene.control.ScrollPane(map.getView());
            scroll.setPrefSize(520, 560);
            d.getDialogPane().setContent(scroll);
            Ui.showAndWait(d);
        }
    }

    /** Status history of a flight (also used by the Admin flights screen). */
    public static void showHistory(FlightManagementController controller, Flight f) {
        if (f == null) {
            return;
        }
        List<FlightHistory> history = Ui.call(() -> controller.getHistory(f));
        if (history == null) {
            return;
        }
        TableView<FlightHistory> t = Ui.table();
        t.getColumns().addAll(List.of(Ui.column("When", h -> DateTimeUtil.dateTime(h.getChangeDate())),
                Ui.column("Change", h -> h.isReschedule() ? "Rescheduled" : h.getOldStatus() + " → " + h.getNewStatus()),
                Ui.column("By", FlightHistory::getChangedBy)));
        t.getItems().setAll(history);
        var d = Ui.<ButtonType>dialog("Status history " + f.getFlightNumber());
        d.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);
        d.getDialogPane().setContent(t);
        Ui.showAndWait(d);
    }

    public static TableView<Flight> flightTable() {
        TableView<Flight> t = Ui.table();
        t.getColumns().addAll(List.of(Ui.column("Flight", Flight::getFlightNumber),
                Ui.column("Airline", f -> f.getAirline().getCode()),
                Ui.column("Route", f -> f.getDepartureAirport().getAirportCode() + " → " + f.getArrivalAirport().getAirportCode()),
                Ui.column("Departure", f -> DateTimeUtil.dateTime(f.getDepartureDateTime())),
                Ui.column("Arrival", f -> DateTimeUtil.dateTime(f.getArrivalDateTime())),
                Ui.column("Fare", f -> Money.format(f.getFare())),
                Ui.column("Seats", f -> f.getAvailableSeatCount() + " / " + f.getTotalSeats()),
                Ui.column("Status", Flight::getStatus)));
        return t;
    }

    private static void select(ComboBox<Airport> box, String code) {
        box.getItems().stream().filter(a -> a.getAirportCode().equals(code)).findFirst().ifPresent(box::setValue);
    }
}
