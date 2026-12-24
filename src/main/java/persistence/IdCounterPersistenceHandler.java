
package persistence;

/**
 * Backs IDGenerator. Must run inside a transaction:
 * The UPDATE locks the counter row until the caller's transaction ends.
 */
public class IdCounterPersistenceHandler {

    public int next(String idType, int firstValue) {
        DataBaseConnection.getInstance().requireTransaction();

        Rows.update("INSERT IGNORE INTO id_counters (id_type, `last_value`) VALUES (?, ?)",
                idType,
                firstValue - 1
        );

        Rows.update("UPDATE id_counters SET `last_value` = `last_value` + 1 WHERE id_type = ?",
                idType
        );

        return Rows.count("SELECT `last_value` FROM id_counters WHERE id_type = ?",
                idType
        );
    }
}
