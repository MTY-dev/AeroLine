package ui.components;

import controller.ComplaintController;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import model.Complaint;
import model.enums.ComplaintStatus;
import ui.Screen;
import util.DateTimeUtil;

import java.util.List;

/** Admin (all airlines) and manager (own airline): read and resolve complaints. */
public class ComplaintsView implements Screen {

    private final ComplaintController controller = new ComplaintController();
    private final TableView<Complaint> table = Ui.table();
    private final ComboBox<ComplaintStatus> status = new ComboBox<>();
    private final Node view;

    public ComplaintsView() {
        status.getItems().setAll(ComplaintStatus.values());
        status.setValue(ComplaintStatus.OPEN);
        status.setOnAction(e -> refresh());
        table.getColumns().addAll(List.of(Ui.column("Id", Complaint::complaintId),
                Ui.column("Passenger", Complaint::passengerName), Ui.column("Airline", Complaint::airlineName),
                Ui.column("Subject", Complaint::subject), Ui.column("Message", Complaint::message),
                Ui.column("Created", c -> DateTimeUtil.dateTime(c.createdAt())), Ui.column("Response", Complaint::response)));
        TextArea response = new TextArea();
        response.setPromptText("Response to the passenger");
        response.setPrefRowCount(3);
        var resolve = Ui.button("Resolve", "primary", () -> {
            Complaint c = table.getSelectionModel().getSelectedItem();
            if (c == null) {
                Ui.error("Resolve", "Select a complaint first.");
            } else if (Ui.call(() -> controller.resolve(c, response.getText())) != null) {
                response.clear();
                refresh();
            }
        });
        view = Ui.page("Complaints", null, Ui.card(Ui.row(Ui.h2("Show"), status), table, response, resolve));
        refresh();
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        List<Complaint> list = Ui.call(() -> controller.list(status.getValue()));
        if (list != null) {
            table.getItems().setAll(list);
        }
    }
}
