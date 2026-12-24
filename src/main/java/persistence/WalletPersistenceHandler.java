package persistence;

import model.Wallet;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/**
 * Class diagram: WalletPersistenceHandler. A wallet's id is its owner's user id,
 * so "find by user" uses wallet_id (the diagram's user_id column).
 */
public class WalletPersistenceHandler implements PersistenceHandler<Wallet, String> {

    private static final String SELECT_BY_ID = "SELECT * FROM wallets WHERE wallet_id = ?";
    private static final String SELECT_BY_USER = "SELECT * FROM wallets WHERE wallet_id = ?";
    private static final String UPDATE_BALANCE = "UPDATE wallets SET balance = ? WHERE wallet_id = ?";

    @Override
    public void save(Wallet w) {
        Rows.update("INSERT INTO wallets (wallet_id, balance, pin_hash) VALUES (?,?,?)",
                w.getWalletId(), w.getBalance(), w.getPinHash());
    }

    @Override
    public void update(Wallet w) {
        Rows.update("UPDATE wallets SET balance = ?, pin_hash = ? WHERE wallet_id = ?",
                w.getBalance(), w.getPinHash(), w.getWalletId());
    }

    public void updateBalance(String walletId, double balance) {
        Rows.update(UPDATE_BALANCE, balance, walletId);
    }

    @Override
    public void delete(String id) {
        Rows.update("DELETE FROM wallets WHERE wallet_id = ?", id);
    }

    @Override
    public Wallet findById(String id) {
        return Rows.one(SELECT_BY_ID, WalletPersistenceHandler::map, id);
    }

    public Wallet findByUserId(String userId) {
        return Rows.one(SELECT_BY_USER, WalletPersistenceHandler::map, userId);
    }

    /** Locks the wallet row so two payments cannot spend the same money. */
    public Wallet findByUserIdForUpdate(String userId) {
        return Rows.one(SELECT_BY_USER + " FOR UPDATE", WalletPersistenceHandler::map, userId);
    }

    @Override
    public List<Wallet> findAll() {
        return Rows.query("SELECT * FROM wallets ORDER BY wallet_id", WalletPersistenceHandler::map);
    }

    private static Wallet map(ResultSet rs) throws SQLException {
        return new Wallet(rs.getString("wallet_id"), rs.getDouble("balance"), rs.getString("pin_hash"));
    }
}
