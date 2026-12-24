package ui.components;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import model.Flight;
import model.enums.FlightStatus;
import util.DateTimeUtil;
import util.Money;

/** One flight as a card: airline, times, route, duration, status, price and seats left, plus action buttons. */
public final class FlightCard {

    private FlightCard() {
    }

    public static HBox of(Flight f, Node... actions) {
        Label airline = Ui.h2(f.getAirline().getName() + "  " + f.getFlightNumber());
        Label times = new Label(DateTimeUtil.time(f.getDepartureDateTime()) + "  →  "
                + DateTimeUtil.time(f.getArrivalDateTime()));
        times.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");
        Label route = Ui.muted(f.getDepartureAirport() + "  →  " + f.getArrivalAirport() + "   ·   "
                + DateTimeUtil.date(f.getDepartureDateTime()) + "   ·   " + DateTimeUtil.duration(f.duration()));
        VBox left = new VBox(4, Ui.row(airline, status(f.getStatus())), times, route);

        Label price = Ui.styled(new Label(Money.format(f.getDiscountedFare())), "price");
        VBox right = new VBox(2, price);
        if (f.getDiscountedFare() < f.getFare()) {
            right.getChildren().add(Ui.styled(new Label(Money.format(f.getFare())), "old-price"));
        }
        right.getChildren().add(Ui.muted(f.getAvailableSeatCount() + " seats left"));
        right.setAlignment(Pos.CENTER_RIGHT);

        HBox actionsBox = new HBox(8, actions);
        actionsBox.setAlignment(Pos.CENTER_RIGHT);
        HBox card = Ui.styled(new HBox(18, left, Ui.spacer(), right, actionsBox), "flight-card");
        card.setAlignment(Pos.CENTER_LEFT);
        return card;
    }

    public static Label status(FlightStatus s) {
        String color = switch (s) {
            case SCHEDULED -> "badge-green";
            case DELAYED -> "badge-amber";
            case CANCELLED -> "badge-red";
            case DEPARTED, ARRIVED -> "badge-blue";
        };
        return badge(s.toString(), color);
    }

    public static Label badge(String text, String color) {
        return Ui.styled(new Label(text), "badge", color);
    }
}
