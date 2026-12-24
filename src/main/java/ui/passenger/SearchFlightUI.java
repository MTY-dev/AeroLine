package ui.passenger;

import controller.FlightController;
import controller.FlightController.SortOption;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import model.Airline;
import model.Airport;
import model.DayFare;
import model.Flight;
import model.FlightOffer;
import model.FlightSearchCriteria;
import ui.MainView;
import ui.Screen;
import ui.components.FlightCard;
import ui.components.Ui;
import util.DateTimeUtil;
import util.Money;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * SD1 Search Flight: the :SearchFlightUI lifeline. Each display… method is the SD message of the same name.
 * Selected flights can be compared (SD2) or reserved (SD3).
 */
public class SearchFlightUI implements Screen {

    private final FlightController flightController = new FlightController();

    private final ComboBox<Airport> from = new ComboBox<>();
    private final ComboBox<Airport> to = new ComboBox<>();
    private final DatePicker date = new DatePicker(LocalDate.now().plusDays(1));
    private final Spinner<Integer> passengers = new Spinner<>(1, 9, 1);
    private final ComboBox<Airline> airline = new ComboBox<>();
    private final TextField maxPrice = new TextField();
    private final ComboBox<SortOption> sort = new ComboBox<>();
    private final VBox results = new VBox(10);
    private final FlowPane flexible = new FlowPane(8, 8);
    private final List<Flight> compareSelection = new ArrayList<>();
    private final Button compareButton = Ui.styled(new Button("Compare selected (0)"), "secondary");
    private final Node view;

    public SearchFlightUI() {
        view = displaySearchForm();
    }

    @Override
    public Node getView() {
        return view;
    }

    /** SD1 1.1 displaySearchForm() (after 1: selectSearchFlight()). */
    public Node displaySearchForm() {
        List<Airport> airports = Ui.call(flightController::getAirports);
        if (airports != null) {
            from.getItems().setAll(airports);
            to.getItems().setAll(airports);
        }
        List<Airline> airlines = Ui.call(flightController::getAirlines);
        airline.getItems().add(null);
        if (airlines != null) {
            airline.getItems().addAll(airlines);
        }
        airline.setPromptText("Any airline");
        maxPrice.setPromptText("Any price");
        from.setPromptText("From");
        to.setPromptText("To");
        sort.getItems().setAll(SortOption.values());
        sort.setValue(SortOption.CHEAPEST);
        sort.setOnAction(e -> searchFlight());

        Button search = Ui.button("Search flights", "primary", this::searchFlight);
        search.setDefaultButton(true);
        Button flex = Ui.button("Flexible dates (±3 days)", "secondary", this::showFlexibleDates);
        compareButton.setDisable(true);
        compareButton.setOnAction(e -> {
            List<Integer> ids = compareSelection.stream().map(Flight::getFlightId).toList();
            MainView.show(new CompareFlightUI(ids).getView());
        });

        VBox form = Ui.card(Ui.h2("Where do you want to fly?"),
                Ui.row(new Label("From"), from, new Label("To"), to, new Label("Date"), date,
                        new Label("Passengers"), passengers),
                Ui.row(new Label("Airline"), airline, new Label("Max fare (PKR)"), maxPrice, new Label("Sort"), sort,
                        Ui.spacer(), flex, search),
                flexible);
        return Ui.page("Search flights", "Find available flights by route and date, compare up to three, and reserve.",
                form, Ui.row(Ui.h2("Results"), Ui.spacer(), compareButton), results);
    }

    /** SD1 2: searchFlight(departureAirport, destinationAirport, departureDate) as one SSD event. */
    public void searchFlight(String departureAirport, String destinationAirport, LocalDate departureDate) {
        from.getItems().stream().filter(a -> a.getAirportCode().equals(departureAirport)).findFirst()
                .ifPresentOrElse(from::setValue, () -> from.setValue(null));
        to.getItems().stream().filter(a -> a.getAirportCode().equals(destinationAirport)).findFirst()
                .ifPresentOrElse(to::setValue, () -> to.setValue(null));
        date.setValue(departureDate);
        searchFlight();
    }

    /** SD1 2: searchFlight(departureAirport, destinationAirport, departureDate) -> 2.1 searchFlights. */
    public void searchFlight() {
        Double price;
        try {
            price = maxPrice.getText().isBlank() ? null : Double.parseDouble(maxPrice.getText().trim());
        } catch (NumberFormatException e) {
            displayInvalidCriteria("The maximum fare must be a number.");
            return;
        }
        FlightSearchCriteria criteria = new FlightSearchCriteria(code(from), code(to), date.getValue(),
                passengers.getValue(), airline.getValue() == null ? null : airline.getValue().getAirlineId(), price,
                null, (LocalTime) null);
        try {
            List<FlightOffer> offers = flightController.searchFlights(criteria, sort.getValue());
            if (offers.isEmpty()) {
                displayNoFlightsFound();
            } else {
                displayMatchingFlights(offers);
            }
        } catch (IllegalArgumentException e) {
            displayInvalidCriteria(e.getMessage());
            return;
        } catch (RuntimeException e) {
            Ui.run(() -> {
                throw e;
            });
            return;
        }
        List<Flight> full = Ui.call(() -> flightController.findWaitlistFlights(criteria.from(), criteria.to(),
                criteria.date()));
        if (full != null && !full.isEmpty()) {
            results.getChildren().add(Ui.h2("Full flights (waitlist open)"));
            for (Flight f : full) {
                results.getChildren().add(FlightCard.of(f, Ui.button("Join waitlist", "secondary",
                        () -> WaitlistView.join(f))));
            }
        }
    }

    /** SD1 2.1.6 displayMatchingFlights(flightList). */
    public void displayMatchingFlights(List<FlightOffer> flightList) {
        results.getChildren().clear();
        results.getChildren().add(Ui.muted(flightList.size() + " flight(s) found."));
        for (FlightOffer offer : flightList) {
            Flight f = offer.flight();
            CheckBox compare = new CheckBox("Compare");
            compare.setSelected(compareSelection.stream().anyMatch(x -> x.getFlightId() == f.getFlightId()));
            compare.setOnAction(e -> toggleCompare(f, compare));
            results.getChildren().add(FlightCard.of(f, compare,
                    Ui.button("Details", "secondary", () -> selectFlight(f)),
                    Ui.button("Reserve", "primary", () -> ReservationUI.bookFlight(f))));
        }
    }

    /** SD1 2.1.7 displayNoFlightsFound(). */
    public void displayNoFlightsFound() {
        results.getChildren().setAll(Ui.card(Ui.h2("No flights found"),
                Ui.muted("There is no bookable flight on this route and date. Try the flexible dates or another day.")));
    }

    /** SD1 2.1.8 displayInvalidCriteria(). */
    public void displayInvalidCriteria(String reason) {
        Label l = Ui.styled(new Label(reason), "error-text");
        results.getChildren().setAll(Ui.card(Ui.h2("Please check the search"), l));
    }

    /** SD1 3: selectFlight(flightNumber) -> 3.1 getFlightDetails(flightNumber, date). */
    public void selectFlight(Flight chosen) {
        Flight flight = Ui.call(() -> flightController.getFlightDetails(chosen.getFlightNumber(),
                chosen.getDepartureDateTime().toLocalDate()));
        if (flight != null) {
            displayDetails(flight, true);
        }
    }

    /** SD1 3.1.3 displayDetails(flight, options): details with the options to reserve or compare. */
    public static void displayDetails(Flight flight, boolean canCompare) {
        var d = Ui.<javafx.scene.control.ButtonType>dialog(flight.getAirline().getName() + " " + flight.getFlightNumber());
        d.getDialogPane().getButtonTypes().setAll(javafx.scene.control.ButtonType.CLOSE);
        VBox content = new VBox(12, FlightCard.status(flight.getStatus()), Ui.details(
                "From", flight.getDepartureAirport().getName() + " (" + flight.getDepartureAirport().getAirportCode() + ")",
                "To", flight.getArrivalAirport().getName() + " (" + flight.getArrivalAirport().getAirportCode() + ")",
                "Departure", DateTimeUtil.dateTime(flight.getDepartureDateTime()),
                "Arrival", DateTimeUtil.dateTime(flight.getArrivalDateTime()),
                "Duration", DateTimeUtil.duration(flight.duration()),
                "Fare", Money.format(flight.getDiscountedFare()) + (flight.getFlatDiscountPercent() > 0
                        ? "  (" + (int) flight.getFlatDiscountPercent() + "% off " + Money.format(flight.getFare()) + ")" : ""),
                "Seats left", flight.getAvailableSeatCount() + " of " + flight.getTotalSeats()),
                Ui.row(Ui.button("Reserve this flight", "primary", () -> {
                    d.close();
                    ReservationUI.bookFlight(flight);
                })));
        if (canCompare) {
            content.getChildren().add(Ui.muted("Tick \"Compare\" on up to three flights and press Compare selected."));
        }
        d.getDialogPane().setContent(content);
        Ui.showAndWait(d);
    }

    private void toggleCompare(Flight f, CheckBox box) {
        if (box.isSelected()) {
            if (compareSelection.size() >= 3) {
                box.setSelected(false);
                Ui.error("Compare flights", "You can compare at most three flights.");
                return;
            }
            compareSelection.add(f);
        } else {
            compareSelection.removeIf(x -> x.getFlightId() == f.getFlightId());
        }
        compareButton.setText("Compare selected (" + compareSelection.size() + ")");
        compareButton.setDisable(compareSelection.size() < 2);
    }

    /** Cheapest fare per day around the chosen date; clicking a day searches it. */
    private void showFlexibleDates() {
        List<DayFare> days = Ui.call(() -> flightController.flexibleDates(code(from), code(to), date.getValue()));
        flexible.getChildren().clear();
        if (days == null) {
            return;
        }
        if (days.isEmpty()) {
            flexible.getChildren().add(Ui.muted("No flights on this route in the 7 days around this date."));
        }
        for (DayFare day : days) {
            Button b = Ui.button(DateTimeUtil.date(day.date()) + "\nfrom " + Money.format(day.cheapest()), "secondary",
                    () -> {
                        date.setValue(day.date());
                        searchFlight();
                    });
            flexible.getChildren().add(b);
        }
    }

    private static String code(ComboBox<Airport> box) {
        return box.getValue() == null ? null : box.getValue().getAirportCode();
    }
}
