package ui.passenger;

import controller.WaitlistController;
import javafx.scene.Node;
import javafx.scene.control.TableView;
import model.Flight;
import model.WaitlistEntry;
import model.enums.WaitlistStatus;
import ui.MainView;
import ui.Screen;
import ui.components.Ui;
import util.DateTimeUtil;
import util.Money;

import java.util.List;

/** Waitlist: the entries of the passenger; a seat is booked and paid automatically when one is freed. */
public class WaitlistView implements Screen {

    private final WaitlistController waitlistController = new WaitlistController();
    private final TableView<WaitlistEntry> table = Ui.table();
    private final Node view;

    public WaitlistView() {
        table.getColumns().addAll(List.of(Ui.column("Entry", WaitlistEntry::waitlistId),
                Ui.column("Flight", WaitlistEntry::flightNumber),
                Ui.column("Departure", e -> DateTimeUtil.dateTime(e.departureDateTime())),
                Ui.column("Joined", e -> DateTimeUtil.dateTime(e.joinDate())),
                Ui.column("Status", WaitlistEntry::status),
                Ui.column("Place in queue", e -> e.status() == WaitlistStatus.ACTIVE
                        ? Ui.call(() -> waitlistController.getPosition(e)) : ""),
                Ui.column("Reservation", WaitlistEntry::reservationId)));
        var leave = Ui.button("Leave waitlist", "danger", () -> {
            WaitlistEntry e = table.getSelectionModel().getSelectedItem();
            if (e != null && Ui.confirm("Leave waitlist", "Leave the waitlist for " + e.flightNumber() + "?")
                    && Ui.run(() -> waitlistController.leaveWaitlist(e))) {
                refresh();
            }
        });
        view = Ui.page("Waitlist", "Full flights can be joined from the search results. When a seat is freed, the first "
                + "passenger in the queue is booked and paid from the wallet automatically.", Ui.card(table, leave));
        refresh();
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        List<WaitlistEntry> entries = Ui.call(waitlistController::getMyEntries);
        if (entries != null) {
            table.getItems().setAll(entries);
        }
    }

    /** Join from a full flight in the search results. */
    static void join(Flight flight) {
        WaitlistController controller = new WaitlistController();
        var info = Ui.call(() -> controller.getJoinInfo(flight));
        if (info == null) {
            return;
        }
        if (Ui.confirm("Join the waitlist for " + flight.getFlightNumber(), "Fare: " + Money.format(info.fare())
                + "\nWallet balance: " + Money.format(info.walletBalance()) + "\nPassengers waiting: " + info.queueSize()
                + "\n\nWhen a seat is free it is booked and paid from your wallet automatically.")) {
            WaitlistEntry e = Ui.call(() -> controller.joinWaitlist(flight));
            if (e != null) {
                Ui.info("Waitlist", "You are on the waitlist (" + e.waitlistId() + ").");
                MainView.select("waitlist");
            }
        }
    }
}
