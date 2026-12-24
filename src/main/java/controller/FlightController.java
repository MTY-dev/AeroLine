package controller;

import model.Airline;
import model.Airport;
import model.DayFare;
import model.Flight;
import model.FlightHistory;
import model.FlightOffer;
import model.FlightSearchCriteria;
import model.ScoredFlight;
import model.enums.UserRole;
import persistence.AirlinePersistenceHandler;
import persistence.AirportPersistenceHandler;
import persistence.FlightHistoryPersistenceHandler;
import persistence.FlightPersistenceHandler;
import services.PricingService;
import util.AppException;
import util.Session;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Class diagram: FlightController (GRASP Controller). Handles SD1 Search Flight, SD2 Compare Flights
 * and SD11 Track Flight Status for the passenger screens.
 */
public class FlightController {

    public enum SortOption {
        CHEAPEST("Cheapest"), FASTEST("Fastest"), EARLIEST("Earliest departure"), BEST_VALUE("Best value");

        private final String label;

        SortOption(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final FlightPersistenceHandler flightPersistence = new FlightPersistenceHandler();
    private final FlightHistoryPersistenceHandler historyPersistence = new FlightHistoryPersistenceHandler();
    private final AirportPersistenceHandler airportPersistence = new AirportPersistenceHandler();
    private final AirlinePersistenceHandler airlinePersistence = new AirlinePersistenceHandler();
    private final PricingService pricing = new PricingService();

    // ---------- SD1 Search Flight ----------

    /**
     * SD1 2.1 searchFlights(from, to, date): 2.1.1 validateCriteria, 2.1.2 search,
     * loop 2.1.4 isBookable for every flight. Returns the bookable flights (empty = "no flights found").
     */
    public List<Flight> searchFlights(String from, String to, LocalDate date) {
        Session.requireRole(UserRole.PASSENGER);
        if (!validateCriteria(from, to, date)) {
            throw new IllegalArgumentException(
                    "Select two different airports and a departure date that is today or later.");
        }
        List<Flight> flightList = flightPersistence.search(from, to, date);
        List<Flight> bookable = new ArrayList<>();
        for (Flight flight : flightList) {
            if (flight.isBookable()) {
                bookable.add(flight);
            }
        }
        return bookable;
    }

    /**
     * The search screen's extra filters (passengers, airline, price, time window) and sort order,
     * applied to the result of searchFlights(from, to, date).
     */
    public List<FlightOffer> searchFlights(FlightSearchCriteria c, SortOption sort) {
        if (c == null) {
            throw new IllegalArgumentException("Enter the search criteria.");
        }
        if (c.passengers() < 1 || c.passengers() > 9) {
            throw new IllegalArgumentException("The number of passengers must be between 1 and 9.");
        }
        List<FlightOffer> offers = new ArrayList<>();
        for (Flight f : searchFlights(c.from(), c.to(), c.date())) {
            boolean ok = f.getAvailableSeatCount() >= c.passengers()
                    && (c.airlineId() == null || f.getAirline().getAirlineId() == c.airlineId())
                    && (c.maxPrice() == null || f.getFare() <= c.maxPrice())
                    && (c.timeFrom() == null || !f.getDepartureDateTime().toLocalTime().isBefore(c.timeFrom()))
                    && (c.timeTo() == null || !f.getDepartureDateTime().toLocalTime().isAfter(c.timeTo()));
            if (ok) {
                offers.add(new FlightOffer(f, f.getDiscountedFare(), f.getFare()));
            }
        }
        sortOffers(offers, sort == null ? SortOption.CHEAPEST : sort);
        return offers;
    }

    /** Full flights on the route and date whose waitlist is still open (shown under the search results). */
    public List<Flight> findWaitlistFlights(String from, String to, LocalDate date) {
        Session.requireRole(UserRole.PASSENGER);
        if (!validateCriteria(from, to, date)) {
            return List.of();
        }
        return flightPersistence.search(from, to, date).stream().filter(Flight::isWaitlistOpen).toList();
    }

    /** SD1 3.1 / SD2 2.1: 3.1.1 findByNumber(flightNumber, date). */
    public Flight getFlightDetails(String flightNumber, LocalDate date) {
        Session.requireLogin();
        Flight flight = flightPersistence.findByNumber(flightNumber, date);
        if (flight == null) {
            throw new AppException("Flight " + flightNumber + " was not found on that date.");
        }
        return flight;
    }

    private boolean validateCriteria(String from, String to, LocalDate date) {
        return from != null && to != null && !from.isBlank() && !to.isBlank() && !from.equals(to)
                && date != null && !date.isBefore(LocalDate.now());
    }

    // ---------- SD2 Compare Flights ----------

    /**
     * SD2 1.1 compareFlights(flightIds): 1.1.1 validateSelection, then for every id 1.1.2 findById and
     * 1.1.4 isBookable. Returns the flights that can still be booked.
     */
    public List<Flight> compareFlights(List<Integer> flightIds) {
        Session.requireRole(UserRole.PASSENGER);
        validateSelection(flightIds);
        List<Flight> flightList = new ArrayList<>();
        for (int flightId : flightIds) {
            Flight flight = flightPersistence.findById(flightId);
            if (flight != null && flight.isBookable()) {
                flightList.add(flight);
            }
        }
        if (flightList.size() < 2) {
            throw new AppException("At least two of the selected flights must still be available.");
        }
        return flightList;
    }

    /** compareFlights plus the "Best value" score from the passenger's slider weights (0-100 each). */
    public List<ScoredFlight> compareFlights(List<Integer> flightIds, int priceWeight, int durationWeight,
                                             int timeWeight) {
        List<FlightOffer> offers = compareFlights(flightIds).stream()
                .map(f -> new FlightOffer(f, f.getDiscountedFare(), f.getFare())).toList();
        return pricing.score(new ArrayList<>(offers), priceWeight, durationWeight, timeWeight);
    }

    private void validateSelection(List<Integer> flightIds) {
        if (flightIds == null || flightIds.size() < 2) {
            throw new IllegalArgumentException("Select at least two flights to compare.");
        }
        if (flightIds.size() > 3) {
            throw new IllegalArgumentException("You can compare at most three flights.");
        }
    }

    // ---------- SD11 Track Flight Status ----------

    /** SD11 2.1 trackFlightStatus(flightNumber): today's flight with this number. */
    public Flight trackFlightStatus(String flightNumber) {
        return trackFlightStatus(flightNumber, LocalDate.now());
    }

    /** SD11 2.1: 2.1.1 validateInput, 2.1.2 findByNumber(flightNumber, date); null = flight not found. */
    public Flight trackFlightStatus(String flightNumber, LocalDate date) {
        Session.requireRole(UserRole.PASSENGER);
        String number = flightNumber == null ? "" : flightNumber.trim().toUpperCase();
        if (!validateInput(number) || date == null) {
            throw new IllegalArgumentException("Enter a valid flight number, for example PK302, and a date.");
        }
        return flightPersistence.findByNumber(number, date);
    }

    private boolean validateInput(String flightNumber) {
        return flightNumber.matches("[A-Z]{2}\\d{3,4}");
    }

    /** Status log shown under the tracked flight. */
    public List<FlightHistory> getStatusHistory(Flight flight) {
        Session.requireLogin();
        return historyPersistence.findByFlight(flight.getFlightId());
    }

    // ---------- lookups for the screens ----------

    public List<Airport> getAirports() {
        Session.requireLogin();
        return airportPersistence.findAll();
    }

    public List<Airline> getAirlines() {
        Session.requireLogin();
        return airlinePersistence.findAll();
    }

    public Flight getFlight(int flightId) {
        Session.requireLogin();
        Flight f = flightPersistence.findById(flightId);
        if (f == null) {
            throw new AppException("Flight not found.");
        }
        return f;
    }

    /** Cheapest fare per day, three days before and after the chosen date (never in the past). */
    public List<DayFare> flexibleDates(String from, String to, LocalDate date) {
        Session.requireRole(UserRole.PASSENGER);
        if (!validateCriteria(from, to, date)) {
            throw new IllegalArgumentException("Select two different airports and a date that is today or later.");
        }
        LocalDate start = date.minusDays(3).isBefore(LocalDate.now()) ? LocalDate.now() : date.minusDays(3);
        return flightPersistence.cheapestPerDay(from, to, start, date.plusDays(3));
    }

    private void sortOffers(List<FlightOffer> offers, SortOption sort) {
        switch (sort) {
            case CHEAPEST -> offers.sort(Comparator.comparingDouble(FlightOffer::price));
            case FASTEST -> offers.sort(Comparator.comparing(o -> o.flight().duration()));
            case EARLIEST -> offers.sort(Comparator.comparing(o -> o.flight().getDepartureDateTime()));
            case BEST_VALUE -> {
                if (offers.size() > 1) {
                    List<ScoredFlight> scored = new ArrayList<>(pricing.score(offers, 40, 40, 20));
                    scored.sort(Comparator.comparingDouble(ScoredFlight::score).reversed());
                    offers.clear();
                    scored.forEach(s -> offers.add(s.offer()));
                }
            }
        }
    }
}
