package controller;

import model.Report;
import model.enums.ReportType;
import persistence.ReportPersistenceHandler;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * ReportGenerator: the second "ReportController" box of the class diagram (attribute persistence,
 * compile, validateCriteria) and the :ReportGenerator lifeline of SD12. Knows the layout of each report type.
 */
public class ReportGenerator {

    private final ReportPersistenceHandler persistence = new ReportPersistenceHandler();

    /** The manager's airline; a manager only sees his or her own flights. null = all airlines. */
    private Integer airlineScope;

    public void setAirlineScope(Integer airlineId) {
        this.airlineScope = airlineId;
    }

    /** SD12 3.1.1 validateCriteria(from, to). */
    public boolean validateCriteria(LocalDate from, LocalDate to) {
        return from != null && to != null && !to.isBefore(from);
    }

    /** SD12 3.1.3 compile(reportType, from, to): 3.1.3.1 queryReportData, 3.1.3.3 &lt;&lt;create&gt;&gt; Report(reportType, rows). */
    public Report compile(ReportType type, LocalDate from, LocalDate to) {
        List<String[]> data = persistence.queryReportData(type, from, to, airlineScope);
        List<List<String>> rows = new ArrayList<>();
        for (String[] row : data) {
            rows.add(Arrays.asList(row));
        }
        Report report = new Report(type, rows);
        int labelColumn = 0;
        int valueColumn = switch (type) {
            case OCCUPANCY -> {
                report.describe("Occupancy per flight",
                        List.of("Flight", "Route", "Departure", "Seats", "Occupied", "Occupancy %"), from, to);
                yield 5;
            }
            case REVENUE -> {
                report.describe("Revenue per route", List.of("Route", "Reservations", "Revenue (PKR)"), from, to);
                yield 2;
            }
            case BUSIEST_AIRPORTS -> {
                report.describe("Busiest airports", List.of("Airport", "Flights (departures + arrivals)"), from, to);
                yield 1;
            }
        };
        List<String> labels = new ArrayList<>();
        List<Double> values = new ArrayList<>();
        for (String[] row : data) {
            labels.add(row[labelColumn]);
            values.add(row[valueColumn] == null ? 0.0 : Double.parseDouble(row[valueColumn]));
        }
        report.setChart(labels, values);
        return report;
    }
}
