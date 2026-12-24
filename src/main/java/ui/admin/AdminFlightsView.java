package ui.admin;

import controller.FlightManagementController;
import javafx.scene.Node;
import javafx.scene.control.TableView;
import model.Flight;
import ui.Screen;
import ui.components.Ui;
import ui.manager.FlightManagementUI;

import java.util.List;

/** Admin: every flight of every airline, read-only (the managers create and change flights). */
public class AdminFlightsView implements Screen {

    private final FlightManagementController controller = new FlightManagementController();
    private final TableView<Flight> table = FlightManagementUI.flightTable();
    private final Node view;

    public AdminFlightsView() {
        table.setPrefHeight(520);
        view = Ui.page("Flights", "All flights (read only).", Ui.card(table,
                Ui.row(Ui.button("Status history", "secondary", () -> FlightManagementUI.showHistory(controller,
                        table.getSelectionModel().getSelectedItem())))));
        refresh();
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        List<Flight> flights = Ui.call(controller::listFlights);
        if (flights != null) {
            table.getItems().setAll(flights);
        }
    }
}
