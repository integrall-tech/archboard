package tech.integrall.archboard.core.configuracao;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tamanho em bytes, escrito como {@code 5MB}. Sem dependência de framework. */
public record ByteSize(long bytes) implements Comparable<ByteSize> {

    private static final Pattern FORMAT = Pattern.compile("(\\d+)\\s*(B|KB|MB|GB)");

    public static ByteSize parse(String text) {
        Matcher m = FORMAT.matcher(text.trim().toUpperCase(Locale.ROOT));
        if (!m.matches()) {
            throw new IllegalArgumentException(text);
        }
        long n = Long.parseLong(m.group(1));
        long factor = switch (m.group(2)) {
            case "KB" -> 1024L;
            case "MB" -> 1024L * 1024;
            case "GB" -> 1024L * 1024 * 1024;
            default -> 1L;
        };
        return new ByteSize(Math.multiplyExact(n, factor));
    }

    @Override
    public int compareTo(ByteSize o) {
        return Long.compare(bytes, o.bytes);
    }

    @Override
    public String toString() {
        long[] factors = {1024L * 1024 * 1024, 1024L * 1024, 1024L};
        String[] units = {"GB", "MB", "KB"};
        for (int i = 0; i < factors.length; i++) {
            if (bytes != 0 && bytes % factors[i] == 0) {
                return bytes / factors[i] + units[i];
            }
        }
        return bytes + "B";
    }
}
