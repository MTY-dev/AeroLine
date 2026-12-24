package ui.manager;

import controller.ReportController;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import model.Report;
import model.enums.ExportFormat;
import model.enums.ReportType;
import services.ReportExporter;
import ui.AeroLineApp;
import ui.Screen;
import ui.components.Ui;
import util.DateTimeUtil;

import java.io.File;
import java.time.LocalDate;
import java.util.List;

/** SD12 Generate Reports: the :ReportUI lifeline (Flight Operation Manager). */
public class ReportUI implements Screen {

    private final ReportController reportController = new ReportController();
    private final ComboBox<ReportType> type = new ComboBox<>();
    private final DatePicker from = new DatePicker(LocalDate.now().minusDays(30));
    private final DatePicker to = new DatePicker(LocalDate.now().plusDays(30));
    private final ComboBox<ExportFormat> format = new ComboBox<>();
    private final VBox criteria = new VBox(10);
    private final VBox output = new VBox(12);
    private final TableView<Report> previous = Ui.table();
    private Report report;
    private final Node view;

    public ReportUI() {
        previous.getColumns().addAll(List.of(Ui.column("Id", Report::getReportId), Ui.column("Type", Report::getReportType),
                Ui.column("Period", r -> DateTimeUtil.date(r.getDateFrom()) + " - " + DateTimeUtil.date(r.getDateTo())),
                Ui.column("Generated", r -> DateTimeUtil.dateTime(r.getGeneratedDate())),
                Ui.column("Exported as", r -> r.getExportFormat() == null ? "" : r.getExportFormat())));
        previous.setPrefHeight(180);
        view = Ui.page("Generate reports", "Reports cover the flights of your airline.",
                Ui.card(displayReportTypes(), criteria), output, Ui.card(Ui.h2("Reports you generated"), previous));
        refresh();
    }

    @Override
    public Node getView() {
        return view;
    }

    @Override
    public void refresh() {
        List<Report> list = Ui.call(reportController::getMyReports);
        if (list != null) {
            previous.getItems().setAll(list);
        }
    }

    /** SD12 1.1 displayReportTypes() (after 1: selectGenerateReport()). */
    public Node displayReportTypes() {
        type.getItems().setAll(ReportType.values());
        type.setPromptText("Report type");
        type.setOnAction(e -> selectReportType(type.getValue()));
        return Ui.row(Ui.h2("Report type"), type);
    }

    /** SD12 2: selectReportType(reportType) -> 2.1 requestReportCriteria(). */
    public void selectReportType(ReportType reportType) {
        if (type.getValue() != reportType) {
            type.setValue(reportType);
        }
        if (reportType != null) {
            requestReportCriteria();
        }
    }

    /** SD12 2.1 requestReportCriteria(). */
    public void requestReportCriteria() {
        var generate = Ui.button("Generate", "primary", () -> enterReportCriteria(from.getValue(), to.getValue()));
        criteria.getChildren().setAll(Ui.row(new Label("From"), from, new Label("To"), to, generate));
    }

    /** SD12 3: enterReportCriteria(dateRange) -> 3.1 generateReport(reportType, from, to). */
    public void enterReportCriteria(LocalDate dateFrom, LocalDate dateTo) {
        try {
            report = reportController.generateReport(type.getValue(), dateFrom, dateTo);
            refresh();
            if (report.hasRows()) {
                displayReport(report);
            } else {
                displayNoDataFound();
            }
        } catch (IllegalArgumentException e) {
            displayInvalidCriteria(e.getMessage());
        } catch (RuntimeException e) {
            Ui.run(() -> {
                throw e;
            });
        }
    }

    /** SD12 3.1.5 displayReport(report): table, bar chart and export. */
    public void displayReport(Report r) {
        TableView<List<String>> table = Ui.table();
        for (int i = 0; i < r.getColumns().size(); i++) {
            int col = i;
            table.getColumns().add(Ui.column(r.getColumns().get(i), row -> col < row.size() ? row.get(col) : ""));
        }
        table.getItems().setAll(r.getRows());
        table.setPrefHeight(260);
        BarChart<String, Number> chart = new BarChart<>(new CategoryAxis(), new NumberAxis());
        chart.setLegendVisible(false);
        chart.setAnimated(false);
        chart.setPrefHeight(300);
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        for (int i = 0; i < r.getChartLabels().size(); i++) {
            series.getData().add(new XYChart.Data<>(r.getChartLabels().get(i), r.getChartValues().get(i)));
        }
        chart.getData().add(series);
        format.getItems().setAll(ExportFormat.values());
        format.setValue(ExportFormat.PDF);
        output.getChildren().setAll(Ui.card(Ui.h2(r.getTitle()), Ui.muted("Period " + DateTimeUtil.date(r.getDateFrom())
                + " to " + DateTimeUtil.date(r.getDateTo()) + " · generated " + DateTimeUtil.dateTime(r.getGeneratedDate())),
                table, chart, Ui.row(new Label("Export as"), format,
                        Ui.button("Export", "primary", () -> selectExportFormat(format.getValue())))));
    }

    /** SD12 3.1.6 displayNoDataFound(). */
    public void displayNoDataFound() {
        output.getChildren().setAll(Ui.card(Ui.h2("No data found"),
                Ui.muted("There is no data for this report in the selected period.")));
    }

    /** SD12 3.1.7 displayInvalidCriteria(). */
    public void displayInvalidCriteria(String reason) {
        output.getChildren().setAll(Ui.card(Ui.h2("Invalid criteria"), Ui.styled(new Label(reason), "error-text")));
    }

    /** SD12 4: selectExportFormat(format) -> 4.1 exportReport(report, exporter). */
    public void selectExportFormat(ExportFormat f) {
        FileChooser chooser = new FileChooser();
        chooser.setInitialFileName(report.getReportType().name().toLowerCase() + "-report." + f.name().toLowerCase());
        File target = chooser.showSaveDialog(AeroLineApp.stage());
        if (target != null) {
            exportTo(f, target);
        }
    }

    /** SD12 4.1 exportReport(report, exporter) for the chosen file. */
    public void exportTo(ExportFormat f, File target) {
        File file = Ui.call(() -> reportController.exportReport(report, ReportExporter.create(f, target)));
        if (file != null) {
            displayExportConfirmation(file.getName());
            refresh();
        }
    }

    /** SD12 4.1.3 displayExportConfirmation(filename). */
    public void displayExportConfirmation(String filename) {
        Ui.info("Report exported", "The report was saved as " + filename + ".");
    }
}
