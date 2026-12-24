package persistence;

import model.Transaction;
import model.enums.TransactionType;
import util.IDGenerator;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** Class diagram: TransactionPersistenceHandler. Transactions are append-only. */
public class TransactionPersistenceHandler implements PersistenceHandler<Transaction, String> {

    private static final String SELECT_BY_ID = "SELECT * FROM transactions WHERE transaction_id = ?";
    private static final String SELECT_BY_WALLET =
            "SELECT * FROM transactions WHERE wallet_id = ? ORDER BY date_time DESC, transaction_id DESC";
    private static final String SELECT_BY_RESERVATION =
            "SELECT * FROM transactions WHERE reservation_id = ? ORDER BY date_time, transaction_id";

    /** Gives the transaction its id and inserts it. Must run inside the caller's transaction. */
    @Override
    public void save(Transaction t) {
        t.assignId(IDGenerator.nextTransactionId());
        Rows.update("INSERT INTO transactions (transaction_id, wallet_id, reservation_id, type, amount, description) "
                        + "VALUES (?,?,?,?,?,?)",
                t.getTransactionId(), t.getWalletId(), t.getReservationId(), t.getType().name(), t.getAmount(),
                t.getDescription());
    }

    @Override
    public void update(Transaction t) {
        throw new UnsupportedOperationException("Transactions cannot be edited.");
    }

    @Override
    public void delete(String id) {
        throw new UnsupportedOperationException("Transactions cannot be deleted.");
    }

    @Override
    public Transaction findById(String id) {
        return Rows.one(SELECT_BY_ID, TransactionPersistenceHandler::map, id);
    }

    @Override
    public List<Transaction> findAll() {
        return Rows.query("SELECT * FROM transactions ORDER BY date_time DESC", TransactionPersistenceHandler::map);
    }

    public List<Transaction> findByWallet(String walletId) {
        return Rows.query(SELECT_BY_WALLET, TransactionPersistenceHandler::map, walletId);
    }

    public List<Transaction> findByReservation(String reservationId) {
        return Rows.query(SELECT_BY_RESERVATION, TransactionPersistenceHandler::map, reservationId);
    }

    private static Transaction map(ResultSet rs) throws SQLException {
        return new Transaction(rs.getString("transaction_id"), TransactionType.valueOf(rs.getString("type")),
                rs.getDouble("amount"), Rows.dateTime(rs, "date_time"), rs.getString("wallet_id"),
                rs.getString("reservation_id"), rs.getString("description"));
    }
}
