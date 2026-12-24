package model;

import model.enums.AccountStatus;
import model.enums.ReservationStatus;
import model.enums.UserRole;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Class diagram: Passenger. Creates its own reservations (GRASP Creator). */
public class Passenger extends User {

    private String passportNumber;
    private Wallet wallet;
    private final List<Reservation> reservations = new ArrayList<>();

    // Not in the class diagram: identity fields required by the passengers table.
    private String cnic;
    private LocalDate dateOfBirth;

    public Passenger(String userId, String name, String email, String phoneNumber, String password,
                     AccountStatus status, String passportNumber, String cnic, LocalDate dateOfBirth) {
        super(userId, name, email, phoneNumber, password, status);
        this.passportNumber = passportNumber;
        this.cnic = cnic;
        this.dateOfBirth = dateOfBirth;
    }

    /** SD3 3.1.1: the passenger books the seat for himself or herself. */
    public Reservation createReservation(Flight f, Seat s) {
        return createReservation(f, s, TravelerDetails.forSelf(this));
    }

    /** SD3 3.1.1.1 <<create>> Reservation(flight, seat, Pending) and 3.1.1.2 reserve(). The traveler may be someone else. */
    public Reservation createReservation(Flight f, Seat s, TravelerDetails traveler) {
        Reservation reservation = new Reservation(this, f, s, ReservationStatus.PENDING, traveler);
        s.reserve();
        reservations.add(reservation);
        return reservation;
    }

    /** SD3 2.1.5: true when this passenger already flies on f (an active reservation for his or her own passport). */
    public boolean hasActiveReservationOn(Flight f) {
        return reservations.stream().anyMatch(r -> r.isActive()
                && r.getFlight().getFlightId() == f.getFlightId()
                && passportNumber.equalsIgnoreCase(r.getTraveler().passport()));
    }

    @Override
    public String getRole() {
        return UserRole.PASSENGER.name();
    }

    @Override
    public UserRole getUserRole() {
        return UserRole.PASSENGER;
    }

    public String getPassportNumber() { return passportNumber; }
    public String getCnic() { return cnic; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public Wallet getWallet() { return wallet; }
    public List<Reservation> getReservations() { return Collections.unmodifiableList(reservations); }

    public void setWallet(Wallet wallet) { this.wallet = wallet; }

    /** Loaded by the controller from ReservationPersistenceHandler.findByPassenger. */
    public void setReservations(List<Reservation> list) {
        reservations.clear();
        reservations.addAll(list);
        for (Reservation r : list) {
            r.attachPassenger(this);
        }
    }

    public void updateIdentity(String passportNumber, String cnic, LocalDate dateOfBirth) {
        this.passportNumber = passportNumber;
        this.cnic = cnic;
        this.dateOfBirth = dateOfBirth;
    }
}
