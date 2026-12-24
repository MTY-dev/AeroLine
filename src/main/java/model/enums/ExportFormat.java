package model.enums;

public enum ExportFormat {
    CSV, PDF, HTML;

    @Override
    public String toString() {
        return name();
    }
}