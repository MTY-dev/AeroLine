package persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Small helpers so the handlers stay short. Every statement still goes through DataBaseConnection. */
final class Rows {

    @FunctionalInterface
    interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    private Rows() {
    }

    static DataBaseConnection db() {
        return DataBaseConnection.getInstance();
    }

    static LocalDateTime dateTime(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, LocalDateTime.class);
    }

    static LocalDate date(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, LocalDate.class);
    }

    static <T> List<T> query(String sql, RowMapper<T> mapper, Object... params) {
        try (ResultSet rs = db().executeQuery(sql, params)) {
            List<T> result = new ArrayList<>();
            while (rs.next()) {
                result.add(mapper.map(rs));
            }
            return result;
        } catch (SQLException e) {
            throw PersistenceException.from(e);
        }
    }

    /** First row, or null. */
    static <T> T one(String sql, RowMapper<T> mapper, Object... params) {
        List<T> list = query(sql, mapper, params);
        return list.isEmpty() ? null : list.get(0);
    }

    static int update(String sql, Object... params) {
        return db().executeUpdate(sql, params);
    }

    static int count(String sql, Object... params) {
        Integer n = one(sql, rs -> rs.getInt(1), params);
        return n == null ? 0 : n;
    }

    static int insertReturningKey(String sql, Object... params) {
        return db().executeInsert(sql, params);
    }
}
