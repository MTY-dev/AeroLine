package controller;

import model.Flight;
import model.FlightOperationManager;
import model.Notification;
import model.Reservation;
import model.Transaction;
import model.User;
import model.WaitlistEntry;
import model.Wallet;
import model.enums.TransactionType;
import model.enums.UserRole;
import model.enums.WaitlistStatus;
import persistence.DashboardPersistenceHandler;
import persistence.FlightPersistenceHandler;
import persistence.NotificationPersistenceHandler;
import persistence.ReservationPersistenceHandler;
import persistence.TransactionPersistenceHandler;
import persistence.WaitlistPersistenceHandler;
import persistence.WalletPersistenceHandler;
import util.Session;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Dashboard figures for each role, all read from the database (not in the sequence diagrams). */
public class DashboardController {

    public record PassengerDashboard(double walletBalance, List<Reservation> upcoming, List<Reservation> recent,
                                     int activeWaitlist, int unread, List<Notification> latestNotifications,
                                     int completedTrips, double totalPaid, double totalRefunded) {
    }

    public record AdminDashboard(Map<String, Integer> usersByRole, int airlines, int airports, int flights,
                                 Map<String, Integer> flightsByStatus, Map<String, Integer> reservationsByStatus,
                                 int openComplaints) {
    }

    public record ManagerDashboard(String airline, Map<String, Integer> flightsByStatus,
                                   Map<String, Integer> reservationsByStatus, double revenue, double averageOccupancy,
                                   int activeWaitlist, int openComplaints, List<Flight> nextFlights) {
    }

    private final DashboardPersistenceHandler stats = new DashboardPersistenceHandler();
    private final ReservationPersistenceHandler reservations = new ReservationPersistenceHandler();
    private final WalletPersistenceHandler wallets = new WalletPersistenceHandler();
    private final TransactionPersistenceHandler transactions = new TransactionPersistenceHandler();
    private final WaitlistPersistenceHandler waitlist = new WaitlistPersistenceHandler();
    private final NotificationPersistenceHandler notifications = new NotificationPersistenceHandler();
    private final FlightPersistenceHandler flights = new FlightPersistenceHandler();

    public PassengerDashboard passenger() {
        User me = Session.requireRole(UserRole.PASSENGER);
        List<Reservation> all = reservations.findByPassenger(me.getUserId());
        LocalDateTime now = LocalDateTime.now();
        List<Reservation> upcoming = all.stream()
                .filter(r -> r.isActive() && r.getFlight().getDepartureDateTime().isAfter(now)).limit(5).toList();
        List<Reservation> recent = all.stream()
                .sorted(Comparator.comparing(Reservation::getReservationDate).reversed()).limit(5).toList();
        int completed = (int) all.stream()
                .filter(r -> r.isPaid() && r.getFlight().getDepartureDateTime().isBefore(now)).count();
        Wallet w = wallets.findByUserId(me.getUserId());
        List<Transaction> txns = transactions.findByWallet(me.getUserId());
        double paid = txns.stream().filter(t -> t.getType() == TransactionType.PAYMENT)
                .mapToDouble(Transaction::getAmount).sum();
        double refunded = txns.stream().filter(t -> t.getType() == TransactionType.REFUND)
                .mapToDouble(Transaction::getAmount).sum();
        int active = (int) waitlist.findByPassenger(me.getUserId()).stream()
                .filter(e -> e.status() == WaitlistStatus.ACTIVE).count();
        List<Notification> latest = notifications.findByUser(me.getUserId()).stream().limit(5).toList();
        return new PassengerDashboard(w == null ? 0 : w.getBalance(), upcoming, recent, active,
                notifications.unreadCount(me.getUserId()), latest, completed, paid, refunded);
    }

    public AdminDashboard admin() {
        Session.requireRole(UserRole.ADMIN);
        return new AdminDashboard(stats.usersByRole(), stats.count("airlines"), stats.count("airports"),
                stats.count("flights"), stats.flightsByStatus(null), stats.reservationsByStatus(null),
                stats.openComplaints(null));
    }

    public ManagerDashboard manager() {
        if (!(Session.requireRole(UserRole.MANAGER) instanceof FlightOperationManager m)) {
            throw new SecurityException("Manager account not found.");
        }
        int id = m.getAirline().getAirlineId();
        LocalDateTime now = LocalDateTime.now();
        List<Flight> next = flights.findByAirline(id).stream()
                .filter(f -> f.getDepartureDateTime().isAfter(now) && f.isOpenForSale()).limit(6).toList();
        return new ManagerDashboard(m.getAirline().getName(), stats.flightsByStatus(id), stats.reservationsByStatus(id),
                stats.revenue(id), stats.averageOccupancy(id), stats.activeWaitlistEntries(id),
                stats.openComplaints(id), next);
    }
}
