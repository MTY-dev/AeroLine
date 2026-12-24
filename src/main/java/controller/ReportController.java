package controller;

import model.FlightOperationManager;
import model.Report;
import model.enums.ReportType;
import model.enums.UserRole;
import persistence.DataBaseConnection;
import persistence.ReportPersistenceHandler;
import services.ReportExporter;
import util.Session;

import java.io.File;
import java.time.LocalDate;
import java.util.List;

/** Class diagram: ReportController (GRASP Controller). SD12 Generate Reports, Flight Operation Manager only. */
public class ReportController {

    private final ReportGenerator generator = new ReportGenerator();
    private final ReportPersistenceHandler reportPersistence = new ReportPersistenceHandler();
    private final DataBaseConnection db = DataBaseConnection.getInstance();

    /**
     * SD12 3.1 generateReport(reportType, from, to): 3.1.1 validateCriteria, 3.1.3 compile.
     * The report details are saved (reports table); the screen shows the rows or "no data found".
     */
    public Report generateReport(ReportType type, LocalDate from, LocalDate to) {
        FlightOperationManager me = manager();
        if (type == null || !generator.validateCriteria(from, to)) {
            throw new IllegalArgumentException("Select the report type and a valid period (the end date cannot be "
                    + "before the start date).");
        }
        generator.setAirlineScope(me.getAirline().getAirlineId());
        Report report = generator.compile(type, from, to);
        report.setGeneratedBy(me.getUserId());
        report.setAirlineName(me.getAirline().getName() + " (" + me.getAirline().getCode() + ")");
        db.inTransaction(() -> {
            reportPersistence.save(report);
            return null;
        });
        return report;
    }

    /** SD12 4.1 exportReport(report, exporter): 4.1.1 export(report) returns the file; the format is recorded. */
    public File exportReport(Report r, ReportExporter exporter) {
        manager();
        if (r == null || exporter == null) {
            throw new IllegalArgumentException("Select a report and a format.");
        }
        File file = exporter.export(r);
        r.markExported(exporter.getFormat());
        if (r.getReportId() > 0) {
            reportPersistence.update(r);
        }
        return file;
    }

    /** Reports this manager generated before (newest first). */
    public List<Report> getMyReports() {
        return reportPersistence.findByGeneratedBy(manager().getUserId());
    }

    private FlightOperationManager manager() {
        if (!(Session.requireRole(UserRole.MANAGER) instanceof FlightOperationManager m)) {
            throw new SecurityException("Manager account not found.");
        }
        return m;
    }
}
