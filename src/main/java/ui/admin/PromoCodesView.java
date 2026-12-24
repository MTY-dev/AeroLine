package ui.admin;

import controller.DiscountController;
import javafx.scene.Node;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import model.PromoCode;
import model.enums.DiscountType;
import ui.Screen;
import ui.components.Ui;
import util.DateTimeUtil;

import java.time.LocalDate;
import java.util.List;

/** Admin: promo codes used in SD6 (codes are generated; type, value, validity and usage limit are set here). */
public class PromoCodesView implements Screen {

    private final DiscountController controller = new DiscountController();
    private final TableView<PromoCode> table = Ui.table();
    private final Node view;

    public PromoCodesView() {
        table.getColumns().addAll(List.of(Ui.column("Code", PromoCode::getCode), Ui.column("Type", PromoCode::getDiscountType),
                Ui.column("Value", p -> p.getDiscountType() == DiscountType.PERCENTAGE ? p.getDiscountValue() + "%"
                        : "PKR " + (long) p.getDiscountValue()),
                Ui.column("Valid", p -> DateTimeUtil.date(p.getValidFrom()) + " - " + DateTimeUtil.date(p.getValidTo())),
                Ui.column("Used", p -> p.getTimesUsed() + " / " + p.getUsageLimit()),
                Ui.column("Active", p -> p.isActive() ? "Yes" : "No")));
        table.setPrefHeight(440);
        view = Ui.page("Promo codes", "Passengers enter a code on the payment screen.", Ui.card(table, Ui.row(
                Ui.button("New code", "primary", () -> form(null)),
                Ui.button("Edit", "secondary", () -> {
                    PromoCode p = table.getSelectionModel().getSelectedItem();
                    if (p != null) {
                        form(p);
                    }
                }),
                Ui.button("Delete", "danger", () -> {
                    PromoCode p = table.getSelectionModel().getSelectedItem();
                    if (p != null && Ui.confirm("Delete", "Delete " + p.getCode() + "?")
                            && Ui.run(() -> controller.deletePromoCode(p))) {
                        refresh();
                    }
                }))));
        refresh();
    }

    private void form(PromoCode existing) {
        Dialog<ButtonType> d = Ui.dialog(existing == null ? "New promo code" : "Edit " + existing.getCode());
        ComboBox<DiscountType> type = new ComboBox<>();
        type.getItems().setAll(DiscountType.values());
        type.setValue(existing == null ? DiscountType.PERCENTAGE : existing.getDiscountType());
        TextField value = new TextField(existing == null ? "" : String.valueOf(existing.getDiscountValue()));
        DatePicker from = new DatePicker(existing == null ? LocalDate.now() : existing.getValidFrom());
        DatePicker to = new DatePicker(existing == null ? LocalDate.now().plusMonths(1) : existing.getValidTo());
        TextField limit = new TextField(existing == null ? "100" : String.valueOf(existing.getUsageLimit()));
        CheckBox active = new CheckBox("Active");
        active.setSelected(existing == null || existing.isActive());
        active.setDisable(existing == null);
        d.getDialogPane().setContent(Ui.form("Type", type, "Value", value, "Valid from", from, "Valid to", to,
                "Usage limit", limit, "", active));
        d.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            double v;
            int l;
            try {
                v = Double.parseDouble(value.getText().trim());
                l = Integer.parseInt(limit.getText().trim());
            } catch (NumberFormatException ex) {
                Ui.error("Promo code", "Value and usage limit must be numbers.");
                e.consume();
                return;
            }
            PromoCode saved = existing == null
                    ? Ui.call(() -> controller.createPromoCode(type.getValue(), v, from.getValue(), to.getValue(), l))
                    : Ui.call(() -> controller.updatePromoCode(existing, type.getValue(), v, from.getValue(),
                    to.getValue(), l, active.isSelected()));
            if (saved == null) {
                e.consume();
            } else if (existing == null) {
                Ui.info("Promo code created", "The new code is " + saved.getCode() + ".");
            }
        });
        Ui.showAndWait(d);
        refresh();
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        List<PromoCode> list = Ui.call(controller::listPromoCodes);
        if (list != null) {
            table.getItems().setAll(list);
        }
    }
}
