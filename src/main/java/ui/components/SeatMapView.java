package ui.components;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import model.Seat;
import model.enums.SeatClass;
import model.enums.SeatStatus;
import util.Money;

import java.util.List;
import java.util.function.Consumer;

/**
 * Seat map: six seats per row with an aisle after C. Colours: business purple, extra legroom green,
 * held by someone amber, booked red, the passenger's own choice blue.
 */
public class SeatMapView {

    private final GridPane grid = new GridPane();
    private final VBox root;
    private final String userId;
    private Consumer<Seat> onSelect = s -> { };
    private String selectedNumber;

    public SeatMapView(String userId) {
        this.userId = userId;
        grid.setHgap(6);
        grid.setVgap(6);
        grid.setPadding(new Insets(8));
        root = new VBox(10, legend(), grid);
    }

    public VBox getView() {
        return root;
    }

    public void setOnSelect(Consumer<Seat> onSelect) {
        this.onSelect = onSelect;
    }

    public void setSelected(String seatNumber) {
        this.selectedNumber = seatNumber;
    }

    public void show(List<Seat> seats) {
        grid.getChildren().clear();
        for (Seat s : seats) {
            int col = s.letter() - 'A';
            if (col >= 3) {
                col++;    // aisle
            }
            Button b = Ui.styled(new Button(s.getSeatNumber()), "seat");
            b.setPrefSize(46, 38);
            boolean mine = s.getSeatNumber().equals(selectedNumber)
                    || (s.getStatus() == SeatStatus.HELD && userId.equals(s.getHeldBy()) && selectedNumber == null);
            if (mine) {
                b.getStyleClass().add("seat-mine");
            } else if (s.getStatus() == SeatStatus.BOOKED) {
                b.getStyleClass().add("seat-booked");
                b.setDisable(true);
            } else if (s.isHeldByOther(userId)) {
                b.getStyleClass().add("seat-held");
                b.setDisable(true);
            } else if (s.getSeatClass() == SeatClass.BUSINESS) {
                b.getStyleClass().add("seat-business");
            } else if (s.isExtraLegroom()) {
                b.getStyleClass().add("seat-legroom");
            }
            b.setTooltip(new Tooltip(s.getSeatNumber() + " · " + s.getSeatClass()
                    + (s.isExtraLegroom() ? " · extra legroom" : "")
                    + (s.getSurcharge() > 0 ? " · +" + Money.format(s.getSurcharge()) : "")));
            b.setOnAction(e -> onSelect.accept(s));
            grid.add(b, col, s.row() - 1);
        }
        for (int r = 0; r < seats.stream().mapToInt(Seat::row).max().orElse(0); r++) {
            Label rowNo = Ui.muted(String.valueOf(r + 1));
            rowNo.setMinWidth(24);
            rowNo.setAlignment(Pos.CENTER);
            grid.add(rowNo, 3, r);
        }
    }

    private static javafx.scene.layout.HBox legend() {
        return new javafx.scene.layout.HBox(6, sample("Economy", null), sample("Business +PKR 15,000", "seat-business"),
                sample("Extra legroom +PKR 2,500", "seat-legroom"), sample("Held", "seat-held"),
                sample("Booked", "seat-booked"), sample("Your seat", "seat-mine"));
    }

    private static Label sample(String text, String style) {
        Label l = new Label(text);
        l.setMinWidth(Region.USE_PREF_SIZE);
        l.getStyleClass().add("seat");
        if (style != null) {
            l.getStyleClass().add(style);
        }
        l.setPadding(new Insets(4, 8, 4, 8));
        l.setStyle("-fx-background-radius: 6;" + (style == null ? "-fx-background-color: #e8f0fe;" : ""));
        return l;
    }
}
