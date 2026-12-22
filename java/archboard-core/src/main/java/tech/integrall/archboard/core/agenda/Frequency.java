package tech.integrall.archboard.core.agenda;

import java.util.Arrays;
import java.util.Optional;

/** Frequência da agenda (ADR-031, item 1). */
public enum Frequency {
    DAILY("daily"),
    WEEKLY("weekly"),
    MONTHLY("monthly");

    private final String value;

    Frequency(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static Optional<Frequency> of(String value) {
        return Arrays.stream(values()).filter(f -> f.value.equals(value)).findFirst();
    }
}
