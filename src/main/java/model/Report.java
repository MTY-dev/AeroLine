package model;

import model.enums.ExportFormat;
import model.enums.ReportType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Class diagram: Report. Created by ReportGenerator.compile (SD12 3.1.3.3) and saved in the reports table. */
public class Report {

    private int reportId;
    private final ReportType reportType;
    private LocalDate dateFrom;
    private LocalDate dateTo;
    private final LocalDateTime generatedDate;
    private ExportFormat exportFormat;
    private final List<List<String>> rows;

    // Not in the class diagram: what the screen and the exported file show.
    private String title;
    private List<String> columns = List.of();
    private List<String> chartLabels = List.of();
    private List<Double> chartValues = List.of();
    private String generatedBy;
    private String airlineName = "All airlines";

    /** SD12 3.1.3.3 <<create>> Report(reportType, rows). */
    public Report(ReportType reportType, List<List<String>> rows) {
        this(0, reportType, null, null, LocalDateTime.now(), null, rows);
    }

    /** Used when a saved report is loaded (rows are not stored, only the report details). */
    public Report(int reportId, ReportType reportType, LocalDate dateFrom, LocalDate dateTo,
                  LocalDateTime generatedDate, ExportFormat exportFormat, List<List<String>> rows) {
        this.reportId = reportId;
        this.reportType = reportType;
        this.dateFrom = dateFrom;
        this.dateTo = dateTo;
        this.generatedDate = generatedDate;
        this.exportFormat = exportFormat;
        this.rows = List.copyOf(rows);
        this.title = reportType.toString() + " report";
    }

    public boolean hasRows() {
        return !rows.isEmpty();
    }

    public void describe(String title, List<String> columns, LocalDate from, LocalDate to) {
        this.title = title;
        this.columns = List.copyOf(columns);
        this.dateFrom = from;
        this.dateTo = to;
    }

    public void setChart(List<String> labels, List<Double> values) {
        this.chartLabels = List.copyOf(labels);
        this.chartValues = List.copyOf(values);
    }

    public void markExported(ExportFormat format) { this.exportFormat = format; }
    public void assignId(int reportId) { this.reportId = reportId; }
    public void setGeneratedBy(String userId) { this.generatedBy = userId; }
    public void setAirlineName(String airlineName) { this.airlineName = airlineName; }
    public String getAirlineName() { return airlineName; }

    public int getReportId() { return reportId; }
    public ReportType getReportType() { return reportType; }
    public LocalDate getDateFrom() { return dateFrom; }
    public LocalDate getDateTo() { return dateTo; }
    public LocalDateTime getGeneratedDate() { return generatedDate; }
    public ExportFormat getExportFormat() { return exportFormat; }
    public List<List<String>> getRows() { return rows; }
    public String getTitle() { return title; }
    public List<String> getColumns() { return columns; }
    public List<String> getChartLabels() { return chartLabels; }
    public List<Double> getChartValues() { return chartValues; }
    public String getGeneratedBy() { return generatedBy; }
}
