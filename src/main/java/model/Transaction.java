package model;

import model.enums.TransactionType;

import java.time.LocalDateTime;

/** Class diagram: Transaction. Created by Wallet.deduct and Wallet.credit (GRASP Creator, SD7 2.1.5.1). */
public class Transaction {

    private String transactionId;
    private final TransactionType type;
    private final double amount;
    private final LocalDateTime dateTime;

    // Not in the class diagram: columns of the transactions table.
    private final String walletId;
    private final String reservationId;
    private final String description;

    /** SD7 2.1.5.1 <<create>> Transaction(Payment, totalAmount). */
    Transaction(TransactionType type, double amount, String walletId, String reservationId, String description) {
        this(null, type, amount, LocalDateTime.now(), walletId, reservationId, description);
    }

    /** Used when a transaction is loaded from the database. */
    public Transaction(String transactionId, TransactionType type, double amount, LocalDateTime dateTime,
                       String walletId, String reservationId, String description) {
        if (amount <= 0) {
            throw new IllegalArgumentException("A transaction amount must be positive.");
        }
        this.transactionId = transactionId;
        this.type = type;
        this.amount = amount;
        this.dateTime = dateTime;
        this.walletId = walletId;
        this.reservationId = reservationId;
        this.description = description;
    }

    public void assignId(String transactionId) {
        if (this.transactionId != null) {
            throw new IllegalStateException("The transaction already has an id.");
        }
        this.transactionId = transactionId;
    }

    public String getTransactionId() { return transactionId; }
    public TransactionType getType() { return type; }
    public double getAmount() { return amount; }
    public LocalDateTime getDateTime() { return dateTime; }
    public String getWalletId() { return walletId; }
    public String getReservationId() { return reservationId; }
    public String getDescription() { return description; }
}
