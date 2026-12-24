package model;

import model.enums.TransactionType;
import util.Money;
import util.PasswordHasher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Class diagram: Wallet. Owns its balance and creates the matching Transaction for every change
 * (Information Expert + Creator). The diagram types transactions as List&lt;Reservation&gt;;
 * the code uses List&lt;Transaction&gt; (see UML_RUBRIC_TRACEABILITY.md).
 */
public class Wallet {

    private final String walletId;
    private double balance;
    private final List<Transaction> transactions = new ArrayList<>();

    // Not in the class diagram: payments need the wallet PIN.
    private String pinHash;

    public Wallet(String walletId, double balance, String pinHash) {
        if (balance < 0) {
            throw new IllegalArgumentException("A wallet balance cannot be negative.");
        }
        this.walletId = walletId;
        this.balance = balance;
        this.pinHash = pinHash;
    }

    public boolean hasSufficientBalance(double amount) {
        return balance + 0.0001 >= amount;
    }

    /** SD7 2.1.5 / SD4 5.1.3: takes the amount out and returns the PAYMENT transaction. */
    public Transaction deduct(double amount, Reservation r) {
        return deduct(amount, r, "Payment for " + r.getReservationId());
    }

    public Transaction deduct(double amount, Reservation r, String description) {
        if (amount <= 0) {
            throw new IllegalArgumentException("The amount must be positive.");
        }
        if (!hasSufficientBalance(amount)) {
            throw new IllegalStateException("The wallet balance is too low.");
        }
        balance = Math.max(0, Money.round2(balance - amount));
        return record(new Transaction(TransactionType.PAYMENT, Money.round2(amount), walletId,
                r == null ? null : r.getReservationId(), description));
    }

    /** SD5 3.1.3.1 / SD4 5.1.4: adds the amount. With a reservation it is a REFUND, without one a TOPUP. */
    public Transaction credit(double amount, Reservation r) {
        return credit(amount, r, r == null ? "Wallet top-up" : "Refund for " + r.getReservationId());
    }

    public Transaction credit(double amount, Reservation r, String description) {
        if (amount <= 0) {
            throw new IllegalArgumentException("The amount must be positive.");
        }
        balance = Money.round2(balance + amount);
        TransactionType type = r == null ? TransactionType.TOPUP : TransactionType.REFUND;
        return record(new Transaction(type, Money.round2(amount), walletId,
                r == null ? null : r.getReservationId(), description));
    }

    private Transaction record(Transaction t) {
        transactions.add(t);
        return t;
    }

    public boolean verifyPin(String pin) {
        return pin != null && PasswordHasher.verify(pin, pinHash);
    }

    /** newPinHash must already be hashed with PasswordHasher. */
    public void changePin(String newPinHash) {
        this.pinHash = newPinHash;
    }

    public void setTransactions(List<Transaction> loaded) {
        transactions.clear();
        transactions.addAll(loaded);
    }

    public String getWalletId() { return walletId; }
    public double getBalance() { return balance; }
    public String getPinHash() { return pinHash; }
    public List<Transaction> getTransactions() { return Collections.unmodifiableList(transactions); }
}
