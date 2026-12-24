package ui.components;

import controller.NotificationController;
import javafx.scene.Node;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import model.Notification;
import ui.MainView;
import ui.Screen;
import util.DateTimeUtil;

import java.util.List;

/** Notifications of the logged-in user (every role). Unread ones are highlighted. */
public class NotificationsView implements Screen {

    private final NotificationController controller = new NotificationController();
    private final TableView<Notification> table = Ui.table();
    private final Node view;

    public NotificationsView() {
        table.getColumns().addAll(List.of(Ui.column("When", n -> DateTimeUtil.dateTime(n.createdAt())),
                Ui.column("Title", Notification::title), Ui.column("Message", Notification::message)));
        table.setRowFactory(t -> new TableRow<>() {
            @Override
            protected void updateItem(Notification n, boolean empty) {
                super.updateItem(n, empty);
                getStyleClass().remove("notification-unread");
                if (!empty && n != null && !n.read()) {
                    getStyleClass().add("notification-unread");
                }
            }
        });
        table.setPrefHeight(480);
        var read = Ui.button("Mark as read", "secondary", () -> {
            Notification n = table.getSelectionModel().getSelectedItem();
            if (n != null && Ui.run(() -> controller.markRead(n))) {
                refresh();
            }
        });
        var all = Ui.button("Mark all as read", "secondary", () -> {
            if (Ui.run(controller::markAllRead)) {
                refresh();
            }
        });
        var delete = Ui.button("Delete", "danger", () -> {
            Notification n = table.getSelectionModel().getSelectedItem();
            if (n != null && Ui.run(() -> controller.delete(n))) {
                refresh();
            }
        });
        view = Ui.page("Notifications", null, Ui.card(table, Ui.row(read, all, delete)));
        refresh();
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        List<Notification> list = Ui.call(controller::getMyNotifications);
        if (list != null) {
            table.getItems().setAll(list);
        }
        MainView.refreshTopBar();
    }
}
