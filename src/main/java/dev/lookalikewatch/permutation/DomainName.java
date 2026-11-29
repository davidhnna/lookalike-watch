package dev.lookalikewatch.permutation;

import java.net.IDN;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A registrable domain split into its first label and the remaining suffix.
 *
 * <p>v1 assumes the configured domain is already registrable ({@code acmedental.ca},
 * {@code acme.co.uk}), so the split is simply "first label" / "everything after the first dot".
 * A full Public Suffix List lookup is on the roadmap.
 */
public record DomainName(String label, String suffix) {

    private static final Pattern LDH_LABEL = Pattern.compile("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?");

    public static DomainName parse(String raw) {
        String ascii = toAscii(raw);
        int dot = ascii.indexOf('.');
        if (dot <= 0 || dot == ascii.length() - 1) {
            throw new IllegalArgumentException("Expected a registrable domain like example.ca, got: " + raw);
        }
        String label = ascii.substring(0, dot);
        String suffix = ascii.substring(dot + 1);
        if (!isValidLabel(label)) {
            throw new IllegalArgumentException("Invalid label '" + label + "' in " + raw);
        }
        for (String part : suffix.split("\\.", -1)) {
            if (!isValidLabel(part)) {
                throw new IllegalArgumentException("Invalid suffix '" + suffix + "' in " + raw);
            }
        }
        return new DomainName(label, suffix);
    }

    /** Lowercases, strips a trailing dot, and converts IDN labels to punycode. */
    public static String toAscii(String raw) {
        String trimmed = raw.strip().toLowerCase(Locale.ROOT);
        if (trimmed.endsWith(".")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return IDN.toASCII(trimmed).toLowerCase(Locale.ROOT);
    }

    /**
     * LDH rule: letters, digits, hyphens; 1-63 chars; no leading/trailing hyphen; no hyphens in
     * positions 3-4 unless it is an {@code xn--} A-label.
     */
    public static boolean isValidLabel(String label) {
        if (!LDH_LABEL.matcher(label).matches()) {
            return false;
        }
        if (label.length() >= 4 && label.startsWith("--", 2)) {
            return label.startsWith("xn--");
        }
        return true;
    }

    public String asString() {
        return label + "." + suffix;
    }
}
