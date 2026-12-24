package controller;

import model.Airline;
import model.Complaint;
import model.FlightOperationManager;
import model.User;
import model.enums.ComplaintStatus;
import model.enums.UserRole;
import persistence.AirlinePersistenceHandler;
import persistence.ComplaintPersistenceHandler;
import persistence.DataBaseConnection;
import persistence.UserPersistenceHandler;
import services.NotificationService;
import util.AppException;
import util.IDGenerator;
import util.Session;
import util.Validators;

import java.util.List;

/** Complaints: a passenger submits, the Admin or the airline's manager resolves (not in the sequence diagrams). */
public class ComplaintController {

    private final DataBaseConnection db = DataBaseConnection.getInstance();
    private final ComplaintPersistenceHandler complaints = new ComplaintPersistenceHandler();
    private final AirlinePersistenceHandler airlines = new AirlinePersistenceHandler();
    private final UserPersistenceHandler users = new UserPersistenceHandler();
    private final NotificationService notifier = new NotificationService();

    public Complaint submit(Airline airline, String subject, String message) {
        User me = Session.requireRole(UserRole.PASSENGER);
        String validSubject = Validators.requireText(subject, "The subject", 3, 100);
        String validMessage = Validators.requireText(message, "The complaint", 10, 1000);
        return db.inTransaction(() -> {
            Airline a = airline == null ? null : airlines.findById(airline.getAirlineId());
            if (a == null) {
                throw new IllegalArgumentException("Select the airline your complaint is about.");
            }
            String id = IDGenerator.nextComplaintId();
            complaints.save(new Complaint(id, me.getUserId(), null, a.getAirlineId(), null, validSubject,
                    validMessage, ComplaintStatus.OPEN, null, null, null, null));
            String text = "New complaint " + id + " about " + a.getName() + ": " + validSubject;
            for (String adminId : users.activeAdminIds()) {
                notifier.notifyUser(adminId, "New complaint", text, "COMPLAINT", id);
            }
            for (String managerId : users.activeManagerIdsForAirline(a.getAirlineId())) {
                notifier.notifyUser(managerId, "New complaint", text, "COMPLAINT", id);
            }
            return complaints.findById(id);
        });
    }

    public List<Complaint> getMyComplaints() {
        User me = Session.requireRole(UserRole.PASSENGER);
        return complaints.findByPassenger(me.getUserId());
    }

    public List<Complaint> list(ComplaintStatus status) {
        User me = Session.requireRole(UserRole.ADMIN, UserRole.MANAGER);
        return complaints.findByStatus(status, airlineScope(me));
    }

    public Complaint resolve(Complaint complaint, String response) {
        User me = Session.requireRole(UserRole.ADMIN, UserRole.MANAGER);
        String validResponse = Validators.requireText(response, "The response", 3, 1000);
        return db.inTransaction(() -> {
            Complaint c = complaints.findById(complaint.complaintId());
            if (c == null) {
                throw new AppException("Complaint not found.");
            }
            Integer scope = airlineScope(me);
            if (scope != null && scope != c.airlineId()) {
                throw new SecurityException("This complaint is about another airline.");
            }
            if (!complaints.resolve(c.complaintId(), validResponse, me.getUserId())) {
                throw new AppException("This complaint was already resolved by someone else.");
            }
            notifier.notifyUser(c.passengerId(), "Complaint resolved", "Your complaint " + c.complaintId() + " ("
                    + c.subject() + ") was resolved. Response: " + validResponse, "COMPLAINT", c.complaintId());
            return complaints.findById(c.complaintId());
        });
    }

    /** null for the Admin (all airlines), the manager's airline otherwise. */
    private Integer airlineScope(User me) {
        return me instanceof FlightOperationManager m ? m.getAirline().getAirlineId() : null;
    }
}
