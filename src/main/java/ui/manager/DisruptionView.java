package ui.manager;

import controller.DisruptionController;
import controller.FlightManagementController;
import javafx.scene.Node;
import javafx.scene.control.TableView;
import model.Flight;
import model.enums.FlightStatus;
import ui.Screen;
import ui.components.Ui;
import util.Money;

import java.util.List;

/** Disruption manager: passengers of delayed and cancelled flights, alternative offers and bulk refunds. */
public class DisruptionView implements Screen {

    private final FlightManagementController flightController = new FlightManagementController();
    private final DisruptionController disruptionController = new DisruptionController();
    private final TableView<Flight> flights = FlightManagementUI.flightTable();
    private final TableView<DisruptionController.DisruptionCase> cases = Ui.table();
    private final Node view;

    public DisruptionView() {
        flights.setPrefHeight(220);
        flights.getSelectionModel().selectedItemProperty().addListener((o, old, f) -> showCases(f));
        cases.getColumns().addAll(List.of(Ui.column("Reservation", c -> c.reservation().getReservationId()),
                Ui.column("Traveler", c -> c.reservation().getTraveler().name()),
                Ui.column("Seat", c -> c.reservation().getSeat().getSeatNumber()),
                Ui.column("Status", c -> c.reservation().getStatus()),
                Ui.column("Paid", c -> Money.format(c.reservation().isPaid() ? c.reservation().getFinalAmount() : 0)),
                Ui.column("Open offers", DisruptionController.DisruptionCase::openOffers)));
        view = Ui.page("Disruption manager", "Delayed and cancelled flights of your airline. Paid passengers get up to "
                        + "three alternative flights at no extra cost.",
                Ui.card(Ui.h2("Delayed and cancelled flights"), flights),
                Ui.card(Ui.h2("Affected reservations"), cases, Ui.row(
                        Ui.button("Offer alternatives again", "secondary", () -> {
                            Flight f = flights.getSelectionModel().getSelectedItem();
                            Integer n = f == null ? null : Ui.call(() -> disruptionController.notifyAffected(f));
                            if (n != null) {
                                Ui.info("Disruption", n + " reservation(s) still on this flight were processed.");
                                showCases(f);
                            }
                        }),
                        Ui.button("Refund everyone left", "danger", () -> {
                            Flight f = flights.getSelectionModel().getSelectedItem();
                            if (f != null && Ui.confirm("Refund", "Cancel and fully refund every reservation still on "
                                    + f.getFlightNumber() + "?")) {
                                Integer n = Ui.call(() -> disruptionController.refundUnresolved(f));
                                if (n != null) {
                                    Ui.info("Refunded", n + " reservation(s) were cancelled and refunded.");
                                    showCases(f);
                                }
                            }
                        }))));
        refresh();
    }

    private void showCases(Flight f) {
        if (f == null) {
            cases.getItems().clear();
            return;
        }
        var list = Ui.call(() -> disruptionController.getAffected(f));
        if (list != null) {
            cases.getItems().setAll(list);
        }
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        List<Flight> list = Ui.call(flightController::listFlights);
        if (list != null) {
            flights.getItems().setAll(list.stream().filter(f -> f.getStatus() == FlightStatus.DELAYED
                    || f.getStatus() == FlightStatus.CANCELLED).toList());
        }
    }
}
