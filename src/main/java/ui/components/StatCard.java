package ui.components;

import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

/** Dashboard figure: a value with its label. */
public final class StatCard {

    private StatCard() {
    }

    public static VBox of(String label, String value) {
        return Ui.styled(new VBox(4, Ui.styled(new Label(value), "stat-value"), Ui.styled(new Label(label), "stat-label")),
                "stat-card");
    }

    /** A wrapping row of stat cards. */
    public static FlowPane row(VBox... cards) {
        FlowPane p = new FlowPane(14, 14, cards);
        return p;
    }
}
