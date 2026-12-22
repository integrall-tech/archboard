package tech.integrall.archboard.core.agenda;

import java.util.Arrays;
import java.util.Optional;

/** Formato do arquivo enviado (ADR-031, item 1). */
public enum ScheduleFormat {
    PNG("png", "image/png"),
    PDF("pdf", "application/pdf");

    private final String value;
    private final String contentType;

    ScheduleFormat(String value, String contentType) {
        this.value = value;
        this.contentType = contentType;
    }

    /** Como aparece no JSON e em {@code schedule.formats}. */
    public String value() {
        return value;
    }

    public String contentType() {
        return contentType;
    }

    public static Optional<ScheduleFormat> of(String value) {
        return Arrays.stream(values()).filter(f -> f.value.equals(value)).findFirst();
    }
}
