package controller;

import model.Transaction;
import model.User;
import model.Wallet;
import model.enums.UserRole;
import persistence.DataBaseConnection;
import persistence.TransactionPersistenceHandler;
import persistence.WalletPersistenceHandler;
import util.AppException;
import util.Money;
import util.PasswordHasher;
import util.Session;
import util.Validators;

import java.util.List;

/** Wallet screen: balance, history, top-up and PIN change (not in the sequence diagrams). */
public class WalletController {

    private static final double MAX_TOP_UP = 500_000;

    private final DataBaseConnection db = DataBaseConnection.getInstance();
    private final WalletPersistenceHandler walletPersistence = new WalletPersistenceHandler();
    private final TransactionPersistenceHandler transactionPersistence = new TransactionPersistenceHandler();

    public Wallet getWallet() {
        User me = Session.requireRole(UserRole.PASSENGER);
        Wallet w = walletPersistence.findByUserId(me.getUserId());
        if (w == null) {
            throw new AppException("Wallet not found.");
        }
        w.setTransactions(transactionPersistence.findByWallet(w.getWalletId()));
        return w;
    }

    public List<Transaction> getTransactions() {
        User me = Session.requireRole(UserRole.PASSENGER);
        return transactionPersistence.findByWallet(me.getUserId());
    }

    /** Wallet.credit without a reservation is a TOPUP transaction. */
    public Wallet topUp(double amount, String pin) {
        User me = Session.requireRole(UserRole.PASSENGER);
        double value = Validators.requirePositiveAmount(amount, "The top-up amount");
        if (value > MAX_TOP_UP) {
            throw new IllegalArgumentException("The maximum top-up is " + Money.format(MAX_TOP_UP) + " at a time.");
        }
        return db.inTransaction(() -> {
            Wallet wallet = walletPersistence.findByUserIdForUpdate(me.getUserId());
            if (wallet == null) {
                throw new AppException("Wallet not found.");
            }
            checkPin(wallet, pin);
            Transaction t = wallet.credit(value, null);
            walletPersistence.updateBalance(wallet.getWalletId(), wallet.getBalance());
            transactionPersistence.save(t);
            return wallet;
        });
    }

    public void changePin(String oldPin, String newPin) {
        User me = Session.requireRole(UserRole.PASSENGER);
        String valid = Validators.requirePin(newPin);
        db.inTransaction(() -> {
            Wallet wallet = walletPersistence.findByUserIdForUpdate(me.getUserId());
            checkPin(wallet, oldPin);
            wallet.changePin(PasswordHasher.hash(valid));
            walletPersistence.update(wallet);
            return null;
        });
    }

    static void checkPin(Wallet wallet, String pin) {
        if (wallet == null || !wallet.verifyPin(pin)) {
            throw new AppException("Wrong wallet PIN.");
        }
    }
}
