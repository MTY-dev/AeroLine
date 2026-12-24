package ui.passenger;

import controller.FlightController;
import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import model.Flight;
import model.FlightHistory;
import ui.Screen;
import ui.components.FlightCard;
import ui.components.Ui;
import util.DateTimeUtil;

import java.time.LocalDate;
import java.util.List;

/** SD11 Track Flight Status: the :FlightStatusUI lifeline. */
public class FlightStatusUI implements Screen {

    private final FlightController flightController = new FlightController();
    private final TextField flightNumber = new TextField();
    private final DatePicker date = new DatePicker(LocalDate.now());
    private final VBox result = new VBox(12);
    private final Node view;

    public FlightStatusUI() {
        view = Ui.page("Track flight status", "Enter a flight number and its date.", requestFlightNumber(), result);
    }

    @Override
    public Node getView() {
        return view;
    }

    /** SD11 1.1 requestFlightNumber() (after 1: selectTrackFlightStatus()). */
    public Node requestFlightNumber() {
        flightNumber.setPromptText("e.g. PK302");
        var track = Ui.button("Track", "primary", () -> enterFlightNumber(flightNumber.getText()));
        track.setDefaultButton(true);
        return Ui.card(Ui.row(new Label("Flight number"), flightNumber, new Label("Date"), date, track));
    }

    /** SD11 2 with the date picked on the screen. */
    public void enterFlightNumber(String number, LocalDate day) {
        flightNumber.setText(number);
        date.setValue(day);
        enterFlightNumber(number);
    }

    /** SD11 2: enterFlightNumber(flightNumber) -> 2.1 trackFlightStatus(flightNumber). */
    public void enterFlightNumber(String number) {
        try {
            Flight flight = flightController.trackFlightStatus(number, date.getValue());
            if (flight == null) {
                displayFlightNotFound();
            } else {
                displayFlightStatus(flight);
            }
        } catch (IllegalArgumentException e) {
            displayInvalidInput(e.getMessage());
        } catch (RuntimeException e) {
            Ui.run(() -> {
                throw e;
            });
        }
    }

    /** SD11 2.1.4 displayFlightStatus(flight). */
    public void displayFlightStatus(Flight flight) {
        Label status = Ui.styled(new Label(flight.getStatus().toString()), "status");
        List<FlightHistory> history = Ui.call(() -> flightController.getStatusHistory(flight));
        TableView<FlightHistory> log = Ui.table();
        log.setPrefHeight(180);
        log.getColumns().addAll(List.of(Ui.column("When", h -> DateTimeUtil.dateTime(h.getChangeDate())),
                Ui.column("Change", h -> h.isReschedule() ? "Rescheduled" : h.getOldStatus() + " → " + h.getNewStatus())));
        if (history != null) {
            log.getItems().setAll(history);
        }
        result.getChildren().setAll(FlightCard.of(flight), Ui.card(Ui.h2("Current status"), status,
                Ui.muted("Last update: " + DateTimeUtil.dateTime(flight.getLastStatusUpdate())), Ui.h2("Status log"), log));
    }

    /** SD11 2.1.5 displayFlightNotFound(). */
    public void displayFlightNotFound() {
        result.getChildren().setAll(Ui.card(Ui.h2("Flight not found"),
                Ui.muted("No flight " + flightNumber.getText().trim().toUpperCase() + " on " + DateTimeUtil.date(date.getValue())
                        + ". Check the number and the date.")));
    }

    /** SD11 2.1.6 displayInvalidInput(). */
    public void displayInvalidInput(String reason) {
        result.getChildren().setAll(Ui.card(Ui.h2("Invalid input"), Ui.styled(new Label(reason), "error-text")));
    }
}
