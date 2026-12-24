package model;

import model.enums.AccountStatus;
import model.enums.UserRole;

import java.time.LocalDate;

/** Class diagram: FlightOperationManager. Works for one airline. */
public class FlightOperationManager extends User {

    private Airline airline;

    // Not in the class diagram: identity fields required by the flight_operation_managers table.
    private String cnic;
    private LocalDate dateOfBirth;

    public FlightOperationManager(String userId, String name, String email, String phoneNumber, String password,
                                  AccountStatus status, Airline airline, String cnic, LocalDate dateOfBirth) {
        super(userId, name, email, phoneNumber, password, status);
        this.airline = airline;
        this.cnic = cnic;
        this.dateOfBirth = dateOfBirth;
    }

    @Override
    public String getRole() {
        return "MANAGER";
    }

    @Override
    public UserRole getUserRole() {
        return UserRole.MANAGER;
    }

    /** True when the flight belongs to this manager's airline. */
    public boolean manages(Flight f) {
        return airline != null && f.getAirline() != null && airline.getAirlineId() == f.getAirline().getAirlineId();
    }

    public Airline getAirline() { return airline; }
    public String getCnic() { return cnic; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }

    public void assignAirline(Airline airline, String cnic, LocalDate dateOfBirth) {
        this.airline = airline;
        this.cnic = cnic;
        this.dateOfBirth = dateOfBirth;
    }
}
