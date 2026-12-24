package ui.passenger;

import controller.ComplaintController;
import controller.FlightController;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import model.Airline;
import model.Complaint;
import ui.Screen;
import ui.components.Ui;
import util.DateTimeUtil;

import java.util.List;

/** Passenger complaints: submit one about an airline and follow the answers. */
public class ComplaintView implements Screen {

    private final ComplaintController complaintController = new ComplaintController();
    private final TableView<Complaint> table = Ui.table();
    private final Node view;

    public ComplaintView() {
        ComboBox<Airline> airline = new ComboBox<>();
        List<Airline> airlines = Ui.call(() -> new FlightController().getAirlines());
        if (airlines != null) {
            airline.getItems().setAll(airlines);
        }
        airline.setPromptText("Airline");
        TextField subject = new TextField();
        subject.setPromptText("Subject");
        TextArea message = new TextArea();
        message.setPromptText("Describe the problem (at least 10 characters)");
        message.setPrefRowCount(4);
        var submit = Ui.button("Submit complaint", "primary", () -> {
            Complaint c = Ui.call(() -> complaintController.submit(airline.getValue(), subject.getText(), message.getText()));
            if (c != null) {
                Ui.info("Complaint submitted", "Your complaint " + c.complaintId() + " was sent to the airline.");
                subject.clear();
                message.clear();
                refresh();
            }
        });
        table.getColumns().addAll(List.of(Ui.column("Id", Complaint::complaintId),
                Ui.column("Airline", Complaint::airlineName), Ui.column("Subject", Complaint::subject),
                Ui.column("Status", Complaint::status), Ui.column("Created", c -> DateTimeUtil.dateTime(c.createdAt())),
                Ui.column("Response", Complaint::response)));
        view = Ui.page("Complaints", null, Ui.card(Ui.h2("New complaint"), Ui.row(airline, subject), message, submit),
                Ui.card(Ui.h2("My complaints"), table));
        refresh();
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        List<Complaint> list = Ui.call(complaintController::getMyComplaints);
        if (list != null) {
            table.getItems().setAll(list);
        }
    }
}
