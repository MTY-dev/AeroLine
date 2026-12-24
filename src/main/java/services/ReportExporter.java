package services;

import model.Report;
import model.enums.ExportFormat;
import util.AppException;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/**
 * Class diagram: ReportExporter (GoF Strategy for the file format; Protected Variations:
 * a new format is a new class, ReportController does not change).
 */
public interface ReportExporter {

    /** SD12 4.1.1: writes the report and returns the file. */
    File export(Report r);

    ExportFormat getFormat();

    /** Factory method: the exporter for the format chosen on the Reports screen. */
    static ReportExporter create(ExportFormat format, File target) {
        return switch (format) {
            case PDF -> new PdfExporter(target);
            case CSV -> new CsvExporter(target);
            case HTML -> new HtmlExporter(target);
        };
    }

    /** Shared by the exporters: writes the bytes and turns an I/O error into a message the user can act on. */
    static File write(File target, byte[] content) {
        try {
            Files.write(target.toPath(), content);
            return target;
        } catch (IOException e) {
            System.err.println("Report export failed: " + e.getMessage());
            throw new AppException("The file could not be saved. Check the location and try again.");
        }
    }
}
