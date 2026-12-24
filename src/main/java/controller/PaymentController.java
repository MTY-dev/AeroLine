package controller;

import model.Reservation;
import model.Transaction;
import model.User;
import model.Wallet;
import model.enums.ReservationStatus;
import model.enums.UserRole;
import persistence.DataBaseConnection;
import persistence.ReservationPersistenceHandler;
import persistence.TransactionPersistenceHandler;
import persistence.WalletPersistenceHandler;
import services.NotificationService;
import util.AppException;
import util.Money;
import util.Session;

/** Class diagram: PaymentController (GRASP Controller). SD7 Make Payment and the refund step of SD5. */
public class PaymentController {

    /** SD7 1.1.5 displayPaymentSummary(totalAmount, walletBalance). */
    public record PaymentSummary(Reservation reservation, double totalAmount, double walletBalance) {
    }

    /** SD7 [insufficient balance] -> 2.1.9 displayInsufficientBalance. */
    public static class InsufficientBalanceException extends AppException {
        public InsufficientBalanceException(String message) {
            super(message);
        }
    }

    /** SD7 [expired payment] -> 2.1.10 displayPaymentNotPossible. */
    public static class PaymentExpiredException extends AppException {
        public PaymentExpiredException(String message) {
            super(message);
        }
    }

    private final DataBaseConnection db = DataBaseConnection.getInstance();
    private final ReservationPersistenceHandler reservationPersistence = new ReservationPersistenceHandler();
    private final WalletPersistenceHandler walletPersistence = new WalletPersistenceHandler();
    private final TransactionPersistenceHandler transactionPersistence = new TransactionPersistenceHandler();
    private final NotificationService notifier = new NotificationService();

    /** SD7 1.1 getPaymentSummary(reservation): 1.1.1 calculateFinalAmount, 1.1.3 getBalance. */
    public PaymentSummary getPaymentSummary(Reservation reservation) {
        User me = Session.requireRole(UserRole.PASSENGER);
        Reservation r = ownPending(reservation.getReservationId(), me, false);
        double totalAmount = r.calculateFinalAmount();
        Wallet wallet = walletPersistence.findByUserId(me.getUserId());
        if (wallet == null) {
            throw new AppException("Wallet not found.");
        }
        return new PaymentSummary(r, totalAmount, wallet.getBalance());
    }

    /**
     * SD7 2.1 makePayment(reservation): 2.1.1 isPaymentExpired, 2.1.3 hasSufficientBalance,
     * 2.1.5 deduct (creates the Transaction, 2.1.5.1), 2.1.7 confirm. All steps commit together.
     * The wallet PIN is checked before money moves.
     */
    public Transaction makePayment(Reservation reservation, String pin) {
        User me = Session.requireRole(UserRole.PASSENGER);
        return db.inTransaction(() -> {
            Reservation r = ownPending(reservation.getReservationId(), me, true);
            if (r.isPaymentExpired()) {
                throw new PaymentExpiredException("The payment time limit has expired. The seat will be released.");
            }
            Wallet wallet = walletPersistence.findByUserIdForUpdate(me.getUserId());
            if (wallet == null) {
                throw new AppException("Wallet not found.");
            }
            WalletController.checkPin(wallet, pin);
            double totalAmount = r.calculateFinalAmount();
            if (!wallet.hasSufficientBalance(totalAmount)) {
                throw new InsufficientBalanceException("Your wallet balance (" + Money.format(wallet.getBalance())
                        + ") is lower than "
                        + Money.format(totalAmount) + ". Top up your wallet and try again. "
                        + "The reservation stays pending until its time limit ends.");
            }
            Transaction transaction = wallet.deduct(totalAmount, r);
            walletPersistence.updateBalance(wallet.getWalletId(), wallet.getBalance());
            transactionPersistence.save(transaction);
            r.confirm();
            reservationPersistence.update(r);
            notifier.notifyPassenger(r.getPassenger(), "Reservation confirmed", "Reservation " + r.getReservationId()
                    + " on " + r.getFlight().getFlightNumber() + " (seat " + r.getSeat().getSeatNumber()
                    + ") is confirmed. Paid: " + Money.format(totalAmount) + ".", "BOOKING", r.getReservationId());
            return transaction;
        });
    }

    /**
     * SD5 3.1.3 refund(reservation, refundAmount): 3.1.3.1 credit on the passenger's wallet.
     * Runs inside the caller's transaction (cancellation, airline cancellation), never on its own.
     */
    public Transaction refund(Reservation r, double amount) {
        db.requireTransaction();
        Wallet wallet = walletPersistence.findByUserIdForUpdate(r.getPassenger().getUserId());
        if (wallet == null) {
            throw new AppException("Wallet not found.");
        }
        Transaction transaction = wallet.credit(amount, r);
        walletPersistence.updateBalance(wallet.getWalletId(), wallet.getBalance());
        transactionPersistence.save(transaction);
        return transaction;
    }

    private Reservation ownPending(String reservationId, User me, boolean lock) {
        Reservation r = lock ? reservationPersistence.findByIdForUpdate(reservationId)
                : reservationPersistence.findById(reservationId);
        if (r == null) {
            throw new AppException("Reservation not found.");
        }
        if (!r.getPassenger().getUserId().equals(me.getUserId())) {
            throw new SecurityException("You can only pay for your own reservations.");
        }
        if (r.getStatus() != ReservationStatus.PENDING) {
            throw new AppException(r.isPaid() ? "This reservation is already paid."
                    : "This reservation is cancelled, so payment is not possible.");
        }
        return r;
    }
}
