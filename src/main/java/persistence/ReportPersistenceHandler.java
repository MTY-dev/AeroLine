package persistence;

import model.Report;
import model.enums.ExportFormat;
import model.enums.ReportType;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Class diagram: ReportPersistenceHandler. Saves the details of each generated report in the reports table
 * and runs the report queries. queryReportData takes the manager's airline as a fourth parameter because
 * a manager only sees the flights of his or her airline.
 */
public class ReportPersistenceHandler implements PersistenceHandler<Report, Integer> {

    private static final String SELECT_BY_ID = "SELECT * FROM reports WHERE report_id = ?";
    private static final String SELECT_BY_USER = "SELECT * FROM reports WHERE generated_by = ? ORDER BY generated_date DESC";

    private static final String OCCUPANCY =
            "SELECT f.flight_number, CONCAT(f.departure_airport, ' - ', f.arrival_airport) AS route, "
                    + "DATE_FORMAT(f.departure_datetime, '%Y-%m-%d %H:%i') AS departure, f.total_seats, "
                    + "f.total_seats - f.available_seats AS occupied_seats, "
                    + "ROUND(100 * (f.total_seats - f.available_seats) / f.total_seats, 1) AS occupancy_percent "
                    + "FROM flights f WHERE DATE(f.departure_datetime) BETWEEN ? AND ? "
                    + "AND (? IS NULL OR f.airline_id = ?) ORDER BY occupancy_percent DESC, f.flight_number";
    private static final String REVENUE =
            "SELECT CONCAT(f.departure_airport, ' - ', f.arrival_airport) AS route, COUNT(*) AS reservations, "
                    + "SUM(CASE WHEN r.status IN ('CONFIRMED','MODIFIED') THEN r.final_amount "
                    + "ELSE r.cancellation_fee END) AS revenue "
                    + "FROM reservations r JOIN flights f ON f.flight_id = r.flight_id "
                    + "WHERE r.status <> 'PENDING' AND DATE(r.reservation_date) BETWEEN ? AND ? "
                    + "AND (? IS NULL OR f.airline_id = ?) GROUP BY route ORDER BY revenue DESC";
    private static final String BUSIEST_AIRPORTS =
            "SELECT airport_code, SUM(movements) AS movements FROM ("
                    + "SELECT departure_airport AS airport_code, COUNT(*) AS movements FROM flights "
                    + "WHERE DATE(departure_datetime) BETWEEN ? AND ? AND (? IS NULL OR airline_id = ?) "
                    + "GROUP BY departure_airport UNION ALL "
                    + "SELECT arrival_airport, COUNT(*) FROM flights "
                    + "WHERE DATE(departure_datetime) BETWEEN ? AND ? AND (? IS NULL OR airline_id = ?) "
                    + "GROUP BY arrival_airport) t GROUP BY airport_code ORDER BY movements DESC LIMIT 10";

    @Override
    public void save(Report r) {
        r.assignId(Rows.insertReturningKey("INSERT INTO reports (report_type, date_from, date_to, generated_date, "
                        + "export_format, generated_by, row_count) VALUES (?,?,?,?,?,?,?)",
                r.getReportType().name(), r.getDateFrom(), r.getDateTo(), r.getGeneratedDate(),
                r.getExportFormat() == null ? null : r.getExportFormat().name(), r.getGeneratedBy(),
                r.getRows().size()));
    }

    /** Records the format the report was exported in. */
    @Override
    public void update(Report r) {
        Rows.update("UPDATE reports SET export_format = ? WHERE report_id = ?",
                r.getExportFormat() == null ? null : r.getExportFormat().name(), r.getReportId());
    }

    @Override
    public void delete(Integer id) {
        Rows.update("DELETE FROM reports WHERE report_id = ?", id);
    }

    @Override
    public Report findById(Integer id) {
        return Rows.one(SELECT_BY_ID, ReportPersistenceHandler::map, id);
    }

    @Override
    public List<Report> findAll() {
        return Rows.query("SELECT * FROM reports ORDER BY generated_date DESC", ReportPersistenceHandler::map);
    }

    public List<Report> findByGeneratedBy(String userId) {
        return Rows.query(SELECT_BY_USER, ReportPersistenceHandler::map, userId);
    }

    /** SD12 3.1.3.1: the rows of one report type, as text cells. airlineId null = all airlines. */
    public List<String[]> queryReportData(ReportType type, LocalDate from, LocalDate to, Integer airlineId) {
        return switch (type) {
            case OCCUPANCY -> Rows.query(OCCUPANCY, rs -> new String[]{rs.getString("flight_number"),
                    rs.getString("route"), rs.getString("departure"), rs.getString("total_seats"),
                    rs.getString("occupied_seats"), rs.getString("occupancy_percent")},
                    from, to, airlineId, airlineId);
            case REVENUE -> Rows.query(REVENUE, rs -> new String[]{rs.getString("route"),
                    rs.getString("reservations"), String.format("%.2f", rs.getDouble("revenue"))},
                    from, to, airlineId, airlineId);
            case BUSIEST_AIRPORTS -> Rows.query(BUSIEST_AIRPORTS, rs -> new String[]{rs.getString("airport_code"),
                    rs.getString("movements")}, from, to, airlineId, airlineId, from, to, airlineId, airlineId);
        };
    }

    private static Report map(ResultSet rs) throws SQLException {
        String format = rs.getString("export_format");
        Report r = new Report(rs.getInt("report_id"), ReportType.valueOf(rs.getString("report_type")),
                Rows.date(rs, "date_from"), Rows.date(rs, "date_to"), Rows.dateTime(rs, "generated_date"),
                format == null ? null : ExportFormat.valueOf(format), new ArrayList<>());
        r.setGeneratedBy(rs.getString("generated_by"));
        return r;
    }
}
