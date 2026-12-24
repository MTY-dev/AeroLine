package ui.passenger;

import controller.FlightController;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Slider;
import javafx.scene.layout.VBox;
import model.Flight;
import model.ScoredFlight;
import ui.MainView;
import ui.components.FlightCard;
import ui.components.Ui;

import java.util.List;

/** SD2 Compare Flights: the :CompareFlightUI lifeline. */
public class CompareFlightUI {

    private final FlightController flightController = new FlightController();
    private final List<Integer> flightIds;
    private final Slider price = new Slider(0, 100, 40);
    private final Slider duration = new Slider(0, 100, 40);
    private final Slider time = new Slider(0, 100, 20);
    private final VBox results = new VBox(10);

    public CompareFlightUI(List<Integer> flightIds) {
        this.flightIds = flightIds;
    }

    public Node getView() {
        for (Slider s : List.of(price, duration, time)) {
            s.setShowTickLabels(true);
            s.setMajorTickUnit(25);
            s.valueChangingProperty().addListener((o, was, now) -> {
                if (!now) {
                    selectFlightsToCompare();
                }
            });
        }
        selectFlightsToCompare();
        return Ui.page("Compare flights", "Move the sliders to say what matters most; the best value flight is marked.",
                Ui.card(Ui.h2("What matters to you?"), Ui.row(new Label("Price"), price, new Label("Duration"), duration,
                        new Label("Departure time"), time)),
                results, Ui.button("Back to search", "secondary", () -> MainView.select("search")));
    }

    /** SD2 1: selectFlightsToCompare(flightNumbers) -> 1.1 compareFlights(flightIds). */
    public void selectFlightsToCompare() {
        try {
            List<ScoredFlight> compared = flightController.compareFlights(flightIds, (int) price.getValue(),
                    (int) duration.getValue(), (int) time.getValue());
            displayComparedResults(compared);
        } catch (IllegalArgumentException | util.AppException e) {
            displaySelectionError(e.getMessage());
        }
    }

    /** SD2 1.1.6 displayComparedResults(flightList). */
    public void displayComparedResults(List<ScoredFlight> flightList) {
        results.getChildren().clear();
        for (ScoredFlight s : flightList) {
            Flight f = s.offer().flight();
            ProgressBar bar = new ProgressBar(s.score() / 100.0);
            bar.setPrefWidth(160);
            VBox score = new VBox(4, new Label("Score " + s.score()), bar);
            if (s.best()) {
                score.getChildren().add(0, FlightCard.badge("★ Best value", "badge-green"));
            }
            results.getChildren().add(FlightCard.of(f, score,
                    Ui.button("Choose", "primary", () -> selectPreferredFlight(f))));
            if (s.best()) {
                results.getChildren().add(Ui.muted(s.reason()));
            }
        }
    }

    /** SD2 1.1.7 displaySelectionError(). */
    public void displaySelectionError(String reason) {
        results.getChildren().setAll(Ui.card(Ui.h2("These flights cannot be compared"),
                Ui.styled(new Label(reason), "error-text")));
    }

    /** SD2 2: selectPreferredFlight(flightNumber) -> 2.1 getFlightDetails -> 2.1.3 displayDetails(flight). */
    public void selectPreferredFlight(Flight chosen) {
        Flight flight = Ui.call(() -> flightController.getFlightDetails(chosen.getFlightNumber(),
                chosen.getDepartureDateTime().toLocalDate()));
        if (flight != null) {
            SearchFlightUI.displayDetails(flight, false);
        }
    }
}
