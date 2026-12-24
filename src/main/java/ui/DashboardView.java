package ui;

import controller.DashboardController;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.chart.PieChart;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.layout.VBox;
import model.Flight;
import model.Notification;
import model.Reservation;
import model.User;
import ui.components.StatCard;
import ui.components.Ui;
import ui.manager.FlightManagementUI;
import util.DateTimeUtil;
import util.Money;
import util.Session;

import java.util.List;
import java.util.Map;

/** Role dashboard (passenger, admin, manager). Every figure comes from the database through DashboardController. */
public class DashboardView implements Screen {

    private final DashboardController controller = new DashboardController();
    private final VBox content = new VBox(16);
    private final Node view;

    public DashboardView() {
        User me = Session.requireLogin();
        view = Ui.page("Dashboard", null, content);
        refresh();
        if (content.getChildren().isEmpty()) {
            content.getChildren().add(Ui.muted("The dashboard could not be loaded."));
        }
        content.getChildren().add(0, hero("Welcome, " + me.getDisplayName(), switch (me.getUserRole()) {
            case PASSENGER -> "Search flights, manage your trips and your wallet.";
            case ADMIN -> "Accounts, discounts and the whole system at a glance.";
            case MANAGER -> "Your airline's flights, bookings and revenue.";
        }));
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        Node hero = content.getChildren().isEmpty() ? null : content.getChildren().get(0);
        content.getChildren().clear();
        if (hero != null) {
            content.getChildren().add(hero);
        }
        switch (Session.requireLogin().getUserRole()) {
            case PASSENGER -> passenger();
            case ADMIN -> admin();
            case MANAGER -> manager();
        }
    }

    private void passenger() {
        DashboardController.PassengerDashboard d = Ui.call(controller::passenger);
        if (d == null) {
            return;
        }
        TableView<Reservation> upcoming = reservations(d.upcoming());
        TableView<Reservation> recent = reservations(d.recent());
        TableView<Notification> notes = Ui.table();
        notes.setPrefHeight(170);
        notes.getColumns().addAll(List.of(Ui.column("When", n -> DateTimeUtil.dateTime(n.createdAt())),
                Ui.column("Title", Notification::title), Ui.column("Message", Notification::message)));
        notes.getItems().setAll(d.latestNotifications());
        content.getChildren().addAll(
                StatCard.row(StatCard.of("Wallet balance", Money.format(d.walletBalance())),
                        StatCard.of("Upcoming trips", String.valueOf(d.upcoming().size())),
                        StatCard.of("Active waitlist entries", String.valueOf(d.activeWaitlist())),
                        StatCard.of("Unread notifications", String.valueOf(d.unread())),
                        StatCard.of("Completed trips", String.valueOf(d.completedTrips())),
                        StatCard.of("Total paid", Money.format(d.totalPaid())),
                        StatCard.of("Total refunded", Money.format(d.totalRefunded()))),
                Ui.row(Ui.button("Search flights", "primary", () -> MainView.select("search")),
                        Ui.button("My reservations", "secondary", () -> MainView.select("reservations")),
                        Ui.button("Wallet", "secondary", () -> MainView.select("wallet"))),
                Ui.card(Ui.h2("Upcoming reservations"), d.upcoming().isEmpty() ? Ui.muted("No upcoming trips.") : upcoming),
                Ui.card(Ui.h2("Recent bookings"), d.recent().isEmpty() ? Ui.muted("No bookings yet.") : recent),
                Ui.card(Ui.h2("Latest notifications"), notes));
    }

    private void admin() {
        DashboardController.AdminDashboard d = Ui.call(controller::admin);
        if (d == null) {
            return;
        }
        int users = d.usersByRole().values().stream().mapToInt(Integer::intValue).sum();
        content.getChildren().addAll(
                StatCard.row(StatCard.of("Total users", String.valueOf(users)),
                        StatCard.of("Passengers", String.valueOf(d.usersByRole().getOrDefault("PASSENGER", 0))),
                        StatCard.of("Flight managers", String.valueOf(d.usersByRole().getOrDefault("MANAGER", 0))),
                        StatCard.of("Airlines", String.valueOf(d.airlines())),
                        StatCard.of("Airports", String.valueOf(d.airports())),
                        StatCard.of("Flights", String.valueOf(d.flights())),
                        StatCard.of("Open complaints", String.valueOf(d.openComplaints()))),
                Ui.row(Ui.button("Manage users", "primary", () -> MainView.select("accounts")),
                        Ui.button("Promo codes", "secondary", () -> MainView.select("promos"))),
                Ui.row(Ui.card(Ui.h2("Flights by status"), pie(d.flightsByStatus())),
                        Ui.card(Ui.h2("Reservations by status"), pie(d.reservationsByStatus()))));
    }

    private void manager() {
        DashboardController.ManagerDashboard d = Ui.call(controller::manager);
        if (d == null) {
            return;
        }
        int reservations = d.reservationsByStatus().values().stream().mapToInt(Integer::intValue).sum();
        TableView<Flight> next = FlightManagementUI.flightTable();
        next.setPrefHeight(230);
        next.getItems().setAll(d.nextFlights());
        content.getChildren().addAll(
                StatCard.row(StatCard.of("Airline", d.airline()),
                        StatCard.of("Flights", String.valueOf(d.flightsByStatus().values().stream()
                                .mapToInt(Integer::intValue).sum())),
                        StatCard.of("Reservations", String.valueOf(reservations)),
                        StatCard.of("Revenue", Money.format(d.revenue())),
                        StatCard.of("Average occupancy", String.format("%.1f %%", d.averageOccupancy())),
                        StatCard.of("Active waitlist", String.valueOf(d.activeWaitlist())),
                        StatCard.of("Open complaints", String.valueOf(d.openComplaints()))),
                Ui.row(Ui.button("Manage flights", "primary", () -> MainView.select("flights")),
                        Ui.button("Generate reports", "secondary", () -> MainView.select("reports"))),
                Ui.row(Ui.card(Ui.h2("Flights by status"), pie(d.flightsByStatus())),
                        Ui.card(Ui.h2("Reservations by status"), pie(d.reservationsByStatus()))),
                Ui.card(Ui.h2("Next flights"), next));
    }

    private static Node hero(String title, String subtitle) {
        Label t = Ui.styled(new Label(title), "hero-title");
        Label s = Ui.styled(new Label(subtitle), "hero-sub");
        return Ui.styled(new VBox(6, t, s), "hero");
    }

    private static Node pie(Map<String, Integer> data) {
        if (data.isEmpty()) {
            return Ui.muted("No data yet.");
        }
        PieChart chart = new PieChart(FXCollections.observableArrayList(data.entrySet().stream()
                .map(e -> new PieChart.Data(e.getKey() + " (" + e.getValue() + ")", e.getValue())).toList()));
        chart.setLegendVisible(false);
        chart.setAnimated(false);
        chart.setPrefSize(420, 260);
        return chart;
    }

    private static TableView<Reservation> reservations(List<Reservation> list) {
        TableView<Reservation> t = Ui.table();
        t.setPrefHeight(190);
        t.getColumns().addAll(List.of(Ui.column("Reservation", Reservation::getReservationId),
                Ui.column("Flight", r -> r.getFlight().getFlightNumber()),
                Ui.column("Route", r -> r.getFlight().getDepartureAirport().getAirportCode() + " → "
                        + r.getFlight().getArrivalAirport().getAirportCode()),
                Ui.column("Departure", r -> DateTimeUtil.dateTime(r.getFlight().getDepartureDateTime())),
                Ui.column("Seat", r -> r.getSeat().getSeatNumber()), Ui.column("Status", Reservation::getStatus)));
        t.getItems().setAll(list);
        return t;
    }
}
