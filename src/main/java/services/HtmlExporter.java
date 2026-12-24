package services;

import model.Report;
import model.enums.ExportFormat;
import util.DateTimeUtil;

import java.io.File;
import java.util.List;

/** Writes the report as an HTML page with a bar chart (an extra format next to the diagram's PDF and CSV). */
public class HtmlExporter implements ReportExporter {

    private final File target;

    public HtmlExporter(File target) {
        this.target = target;
    }

    @Override
    public File export(Report r) {
        return ReportExporter.write(target, toHtml(r).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Override
    public ExportFormat getFormat() {
        return ExportFormat.HTML;
    }

    private String toHtml(Report report) {
        double max = report.getChartValues().stream()
                .mapToDouble(Double::doubleValue)
                .max()
                .orElse(1);

        if (max <= 0) {
            max = 1;
        }

        StringBuilder sb = new StringBuilder();

        sb.append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>")
                .append(html(report.getTitle()))
                .append("</title><style>body{font-family:Segoe UI,Arial,sans-serif;margin:32px;color:#1F2933}"
                        + "table{border-collapse:collapse;width:100%}th,td{border:1px solid #D9DEE5;padding:8px;text-align:left}"
                        + "th{background:#1E4E9C;color:#fff}.bar{background:#00A3A3;height:14px;border-radius:3px}"
                        + ".row{display:flex;align-items:center;gap:8px;margin:4px 0}.lbl{width:160px}"
                        + "</style></head><body>");

        sb.append("<h1>").append(html(report.getTitle())).append("</h1><p>Period: ")
                .append(DateTimeUtil.date(report.getDateFrom()))
                .append(" to ")
                .append(DateTimeUtil.date(report.getDateTo()))
                .append(" | Generated: ")
                .append(DateTimeUtil.dateTime(report.getGeneratedDate()))
                .append("</p>");

        sb.append("<table><tr>");

        for (String column : report.getColumns()) {
            sb.append("<th>").append(html(column)).append("</th>");
        }

        sb.append("</tr>");

        for (List<String> row : report.getRows()) {
            sb.append("<tr>");

            for (String cell : row) {
                sb.append("<td>").append(html(cell)).append("</td>");
            }

            sb.append("</tr>");
        }

        sb.append("</table><h2>Chart</h2>");

        for (int i = 0; i < report.getChartLabels().size(); i++) {
            double value = report.getChartValues().get(i);
            long width = Math.round(value / max * 400);

            sb.append("<div class=\"row\"><span class=\"lbl\">")
                    .append(html(report.getChartLabels().get(i)))
                    .append("</span><div class=\"bar\" style=\"width:")
                    .append(width)
                    .append("px\"></div><span>")
                    .append(String.format("%,.1f", value))
                    .append("</span></div>");
        }

        sb.append("</body></html>");
        return sb.toString();
    }

    private String html(String text) {
        if (text == null) {
            return "";
        }

        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
