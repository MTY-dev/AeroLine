package persistence;

import config.AppConfig;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Statement;

/**
 * Class diagram: DataBaseConnection (GoF Singleton). The only place that talks to JDBC.
 *
 * One instance for the application; each thread (the JavaFX thread and the background sweeper)
 * gets its own java.sql.Connection, so a transaction on one thread never mixes with another.
 * URL, user and password come from AppConfig (environment variables or config/aeroline.properties).
 */
public final class DataBaseConnection {

    private static DataBaseConnection instance;

    private final String DB_Url;
    private final ThreadLocal<Connection> current = new ThreadLocal<>();
    private final ThreadLocal<Integer> depth = ThreadLocal.withInitial(() -> 0);

    @FunctionalInterface
    public interface Work<T> {
        T run();
    }

    private DataBaseConnection() {
        this.DB_Url = AppConfig.dbUrl();
    }

    public static synchronized DataBaseConnection getInstance() {
        if (instance == null) {
            instance = new DataBaseConnection();
        }
        return instance;
    }

    /** Opens this thread's connection, or replaces it when the server dropped it. */
    public void connect() {
        try {
            Connection c = current.get();
            if (c != null && depth.get() > 0) {
                return;                      // inside a transaction: keep the same connection
            }
            if (c == null || !c.isValid(2)) {
                closeQuietly(c);
                current.set(DriverManager.getConnection(DB_Url, AppConfig.dbUser(), AppConfig.dbPassword()));
            }
        } catch (SQLException e) {
            throw PersistenceException.from(e);
        }
    }

    /** Closes this thread's connection (called when the application exits). */
    public void close() {
        closeQuietly(current.get());
        current.remove();
        depth.remove();
    }

    /** Starts a transaction. A nested call joins the transaction that is already open. */
    public void beginTransaction() {
        connect();
        try {
            if (depth.get() == 0) {
                current.get().setAutoCommit(false);
            }
            depth.set(depth.get() + 1);
        } catch (SQLException e) {
            throw PersistenceException.from(e);
        }
    }

    /** Commits when the outermost transaction ends. */
    public void commit() {
        int d = depth.get();
        if (d <= 0) {
            return;
        }
        depth.set(d - 1);
        if (d == 1) {
            try {
                Connection c = current.get();
                c.commit();
                c.setAutoCommit(true);
            } catch (SQLException e) {
                throw PersistenceException.from(e);
            }
        }
    }

    /** Undoes the whole transaction, nested parts included. */
    public void rollback() {
        depth.set(0);
        Connection c = current.get();
        try {
            if (c != null && !c.getAutoCommit()) {
                c.rollback();
                c.setAutoCommit(true);
            }
        } catch (SQLException e) {
            System.err.println("Rollback failed: " + e.getMessage());
        }
    }

    public boolean isInTransaction() {
        return depth.get() > 0;
    }

    /** Runs work as one unit: commit on success, rollback on any exception (business rule exceptions too). */
    public <T> T inTransaction(Work<T> work) {
        beginTransaction();
        try {
            T result = work.run();
            commit();
            return result;
        } catch (RuntimeException | Error e) {
            rollback();
            throw e;
        }
    }

    /** INSERT, UPDATE or DELETE with ? parameters. Returns the number of changed rows. */
    public int executeUpdate(String sql, Object... params) {
        connect();
        try (PreparedStatement ps = current.get().prepareStatement(sql)) {
            bind(ps, params);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw PersistenceException.from(e);
        }
    }

    /** SELECT with ? parameters. Closing the returned ResultSet also closes its statement. */
    public ResultSet executeQuery(String sql, Object... params) {
        connect();
        try {
            PreparedStatement ps = current.get().prepareStatement(sql);
            bind(ps, params);
            ps.closeOnCompletion();
            return ps.executeQuery();
        } catch (SQLException e) {
            throw PersistenceException.from(e);
        }
    }

    /** INSERT into a table with an AUTO_INCREMENT key; returns the new key. */
    public int executeInsert(String sql, Object... params) {
        connect();
        try (PreparedStatement ps = current.get().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(ps, params);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("No generated key returned.");
                }
                return keys.getInt(1);
            }
        } catch (SQLException e) {
            throw PersistenceException.from(e);
        }
    }

    /** Lets one step of a transaction fail without undoing the rest (used by waitlist auto-booking). */
    public Savepoint setSavepoint() {
        requireTransaction();
        try {
            return current.get().setSavepoint();
        } catch (SQLException e) {
            throw PersistenceException.from(e);
        }
    }

    public void rollbackTo(Savepoint savepoint) {
        try {
            current.get().rollback(savepoint);
        } catch (SQLException e) {
            throw PersistenceException.from(e);
        }
    }

    public void releaseSavepoint(Savepoint savepoint) {
        try {
            current.get().releaseSavepoint(savepoint);
        } catch (SQLException e) {
            throw PersistenceException.from(e);
        }
    }

    public void requireTransaction() {
        if (!isInTransaction()) {
            throw new IllegalStateException("This step must run inside a transaction.");
        }
    }

    private static void bind(PreparedStatement ps, Object[] params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            ps.setObject(i + 1, params[i]);
        }
    }

    private static void closeQuietly(Connection c) {
        if (c != null) {
            try {
                c.close();
            } catch (SQLException ignored) {
                // already closed or the server is gone
            }
        }
    }
}
