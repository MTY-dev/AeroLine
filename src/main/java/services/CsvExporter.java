package services;

import model.Report;
import model.enums.ExportFormat;
import util.DateTimeUtil;

import java.io.File;
import java.util.List;

/** Class diagram: CsvExporter. Writes the report as a CSV file that opens in Excel. */
public class CsvExporter implements ReportExporter {

    private final File target;

    public CsvExporter(File target) {
        this.target = target;
    }

    @Override
    public File export(Report r) {
        return ReportExporter.write(target, toCsv(r).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Override
    public ExportFormat getFormat() {
        return ExportFormat.CSV;
    }

    private String toCsv(Report report) {
        StringBuilder sb = new StringBuilder("\uFEFF"); // BOM so Excel reads UTF-8 correctly

        sb.append(csv(List.of(report.getTitle()))).append('\n');
        sb.append(csv(List.of(
                "Period",
                DateTimeUtil.date(report.getDateFrom()) + " to " + DateTimeUtil.date(report.getDateTo())
        ))).append('\n');

        sb.append(csv(List.of("Generated", DateTimeUtil.dateTime(report.getGeneratedDate()))))
                .append("\n\n");

        sb.append(csv(report.getColumns())).append('\n');

        for (List<String> row : report.getRows()) {
            sb.append(csv(row)).append('\n');
        }

        return sb.toString();
    }

    private String csv(List<String> values) {
        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }

            String v = values.get(i) == null ? "" : values.get(i);
            sb.append('"').append(v.replace("\"", "\"\"")).append('"');
        }

        return sb.toString();
    }
}
