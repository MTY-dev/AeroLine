package ui.admin;

import controller.DiscountController;
import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import model.FlatDiscount;
import ui.Screen;
import ui.components.Ui;
import util.DateTimeUtil;

import java.util.List;

/** Admin: flat discounts by travel date (applied to every fare in the period; the best one wins). */
public class FlatDiscountView implements Screen {

    private final DiscountController controller = new DiscountController();
    private final TableView<FlatDiscount> table = Ui.table();
    private final Node view;

    public FlatDiscountView() {
        TextField percent = new TextField();
        percent.setPromptText("Percent");
        DatePicker from = new DatePicker();
        DatePicker to = new DatePicker();
        var add = Ui.button("Add", "primary", () -> {
            double p;
            try {
                p = Double.parseDouble(percent.getText().trim());
            } catch (NumberFormatException e) {
                Ui.error("Flat discount", "Enter the percent as a number.");
                return;
            }
            if (Ui.run(() -> controller.createFlatDiscount(p, from.getValue(), to.getValue()))) {
                percent.clear();
                refresh();
            }
        });
        table.getColumns().addAll(List.of(Ui.column("Id", FlatDiscount::discountId),
                Ui.column("Percent", d -> d.percent() + "%"), Ui.column("From", d -> DateTimeUtil.date(d.dateFrom())),
                Ui.column("To", d -> DateTimeUtil.date(d.dateTo())), Ui.column("Active", d -> d.active() ? "Yes" : "No")));
        view = Ui.page("Flat discount", "A percentage off every fare for flights departing in the period.",
                Ui.card(Ui.row(percent, from, to, add)), Ui.card(table, Ui.row(
                        Ui.button("Activate", "secondary", () -> setActive(true)),
                        Ui.button("Deactivate", "secondary", () -> setActive(false)),
                        Ui.button("Delete", "danger", () -> {
                            FlatDiscount d = table.getSelectionModel().getSelectedItem();
                            if (d != null && Ui.run(() -> controller.deleteFlatDiscount(d))) {
                                refresh();
                            }
                        }))));
        refresh();
    }

    private void setActive(boolean active) {
        FlatDiscount d = table.getSelectionModel().getSelectedItem();
        if (d != null && Ui.run(() -> controller.setFlatDiscountActive(d, active))) {
            refresh();
        }
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        List<FlatDiscount> list = Ui.call(controller::listFlatDiscounts);
        if (list != null) {
            table.getItems().setAll(list);
        }
    }
}
