package dev.lookalikewatch.permutation;

import java.util.Objects;

/**
 * A generated lookalike domain.
 *
 * @param domain    ASCII (punycode) form, lowercase. This is what gets resolved and stored.
 * @param unicode   display form; equal to {@code domain} unless the label is an IDN
 * @param technique how it was produced
 * @param detail    short human-readable description, e.g. {@code "m→rn"}
 */
public record Permutation(String domain, String unicode, Technique technique, String detail) {

    public Permutation {
        Objects.requireNonNull(domain, "domain");
        Objects.requireNonNull(unicode, "unicode");
        Objects.requireNonNull(technique, "technique");
        Objects.requireNonNull(detail, "detail");
    }

    public boolean isIdn() {
        return !domain.equals(unicode);
    }
}
