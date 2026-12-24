package ui;

import controller.AuthController;
import controller.NotificationController;
import controller.WalletController;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import model.User;
import model.enums.UserRole;
import ui.admin.AdminFlightsView;
import ui.admin.FlatDiscountView;
import ui.admin.PromoCodesView;
import ui.admin.UserManagementUI;
import ui.components.ComplaintsView;
import ui.components.NotificationsView;
import ui.components.ProfileView;
import ui.components.Ui;
import ui.manager.DisruptionView;
import ui.manager.FlightManagementUI;
import ui.manager.ReportUI;
import ui.passenger.ComplaintView;
import ui.passenger.FlightStatusUI;
import ui.passenger.ReservationUI;
import ui.passenger.ReservationViewUI;
import ui.passenger.SearchFlightUI;
import ui.passenger.WaitlistView;
import ui.passenger.WalletView;
import util.Money;
import util.Session;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Main window: sidebar with the screens of the logged-in role only, top bar, content area.
 * The Admin menu has no booking, seat or payment screen.
 */
public class MainView {

    private record Item(String key, String title, Supplier<Screen> factory) {
    }

    private static MainView current;

    private final BorderPane root = new BorderPane();
    private final Map<String, Screen> screens = new LinkedHashMap<>();
    private final Map<String, Button> navButtons = new LinkedHashMap<>();
    private final Label walletLabel = Ui.styled(new Label(), "wallet");
    private final Label notificationsLabel = Ui.styled(new Label(), "badge", "badge-blue");
    private final User user = Session.requireLogin();

    public MainView() {
        current = this;
    }

    public Parent getView() {
        VBox sidebar = Ui.styled(new VBox(4), "sidebar");
        sidebar.getChildren().add(Ui.styled(new Label("✈ AeroLine"), "brand"));
        for (Item item : itemsFor(user.getUserRole())) {
            Button b = Ui.styled(new Button(item.title()), "nav");
            b.setMaxWidth(Double.MAX_VALUE);
            b.setOnAction(e -> select(item.key()));
            navButtons.put(item.key(), b);
            screens.put(item.key(), null);
            sidebar.getChildren().add(b);
            factories.put(item.key(), item.factory());
        }
        Button logout = Ui.button("Log out", "nav", () -> {
            new AuthController().logout();
            AeroLineApp.showLogin();
        });
        logout.setMaxWidth(Double.MAX_VALUE);
        VBox.setMargin(logout, new Insets(24, 0, 0, 0));
        sidebar.getChildren().add(logout);

        Label who = Ui.styled(new Label(user.getDisplayName() + "  ·  " + user.getUserRole()), "topbar-user");
        Button theme = Ui.styled(new Button(ui.components.ThemeManager.isDark() ? "Light mode" : "Dark mode"), "theme-toggle");
        theme.setOnAction(e -> {
            ui.components.ThemeManager.toggle(theme.getScene());
            theme.setText(ui.components.ThemeManager.isDark() ? "Light mode" : "Dark mode");
        });
        HBox top = Ui.styled(new HBox(12, who, Ui.spacer(), theme, notificationsLabel, walletLabel), "topbar");
        top.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        walletLabel.setVisible(user.getUserRole() == UserRole.PASSENGER);
        notificationsLabel.setOnMouseClicked(e -> select("notifications"));

        root.setLeft(sidebar);
        root.setTop(top);
        select(itemsFor(user.getUserRole()).get(0).key());
        return root;
    }

    private final Map<String, Supplier<Screen>> factories = new LinkedHashMap<>();

    /** Opens a sidebar page (created on first use, refreshed when shown again). */
    public static void select(String key) {
        MainView m = current;
        Screen s = m.screens.get(key);
        if (s == null) {
            s = m.factories.get(key).get();
            m.screens.put(key, s);
        } else {
            s.refresh();
        }
        m.navButtons.forEach((k, b) -> b.getStyleClass().remove("nav-selected"));
        m.navButtons.get(key).getStyleClass().add("nav-selected");
        m.root.setCenter(s.getView());
        refreshTopBar();
    }

    /** Shows a page that is not in the sidebar (booking flow, details). */
    public static void show(Node page) {
        current.root.setCenter(page);
        refreshTopBar();
    }

    /** Wallet balance and unread notifications in the top bar. */
    public static void refreshTopBar() {
        MainView m = current;
        if (m == null || !Session.isLoggedIn()) {
            return;
        }
        if (m.user.getUserRole() == UserRole.PASSENGER) {
            Double balance = Ui.call(() -> new WalletController().getWallet().getBalance());
            m.walletLabel.setText("Wallet  " + (balance == null ? "-" : Money.format(balance)));
        }
        Integer unread = Ui.call(() -> new NotificationController().getUnreadCount());
        m.notificationsLabel.setText("Notifications: " + (unread == null ? 0 : unread));
    }

    private static List<Item> itemsFor(UserRole role) {
        return switch (role) {
            case PASSENGER -> List.of(
                    new Item("dashboard", "Dashboard", DashboardView::new),
                    new Item("search", "Search flights", SearchFlightUI::new),
                    new Item("reservations", "My reservations", ReservationViewUI::new),
                    new Item("modify", "Modify reservation", () -> ReservationUI.modifyScreen()),
                    new Item("cancel", "Cancel reservation", () -> ReservationUI.cancelScreen()),
                    new Item("waitlist", "Waitlist", WaitlistView::new),
                    new Item("track", "Track flight status", FlightStatusUI::new),
                    new Item("wallet", "Wallet", WalletView::new),
                    new Item("notifications", "Notifications", NotificationsView::new),
                    new Item("complaints", "Complaints", ComplaintView::new),
                    new Item("profile", "My profile", ProfileView::new));
            case ADMIN -> List.of(
                    new Item("dashboard", "Dashboard", DashboardView::new),
                    new Item("accounts", "Manage users", UserManagementUI::new),
                    new Item("flights", "Flights", AdminFlightsView::new),
                    new Item("flat", "Flat discount", FlatDiscountView::new),
                    new Item("promos", "Promo codes", PromoCodesView::new),
                    new Item("complaints", "Complaints", ComplaintsView::new),
                    new Item("notifications", "Notifications", NotificationsView::new),
                    new Item("profile", "My profile", ProfileView::new));
            case MANAGER -> List.of(
                    new Item("dashboard", "Dashboard", DashboardView::new),
                    new Item("flights", "Manage flights", FlightManagementUI::new),
                    new Item("disruption", "Disruption manager", DisruptionView::new),
                    new Item("reports", "Generate reports", ReportUI::new),
                    new Item("complaints", "Complaints", ComplaintsView::new),
                    new Item("notifications", "Notifications", NotificationsView::new),
                    new Item("profile", "My profile", ProfileView::new));
        };
    }
}
