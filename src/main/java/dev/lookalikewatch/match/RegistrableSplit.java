package dev.lookalikewatch.match;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Splits a hostname into subdomain labels, the registrable label and the public suffix.
 *
 * <p>Uses a small built-in list of common two-level suffixes instead of the full Public Suffix
 * List (see Roadmap). Anything unknown is treated as a single-label suffix, which is right for
 * the vast majority of names seen in CT.
 */
record RegistrableSplit(List<String> subLabels, String label, String suffix) {

    private static final Set<String> TWO_LEVEL_SUFFIXES = Set.of(
            "co.uk", "org.uk", "ac.uk", "gov.uk", "me.uk", "ltd.uk", "plc.uk",
            "com.au", "net.au", "org.au", "co.nz", "org.nz", "com.br", "co.jp", "co.in", "com.mx", "co.za",
            "com.tr", "com.cn", "com.hk", "com.sg", "co.kr",
            // CIRA provincial second-level domains
            "ab.ca", "bc.ca", "mb.ca", "nb.ca", "nl.ca", "ns.ca", "nt.ca", "nu.ca", "on.ca", "pe.ca", "qc.ca",
            "sk.ca", "yk.ca");

    /** @return null when the name has fewer than two labels */
    static RegistrableSplit of(String asciiDomain) {
        String[] labels = asciiDomain.split("\\.");
        if (labels.length < 2) {
            return null;
        }
        int suffixLabels = 1;
        if (labels.length >= 3) {
            String lastTwo = labels[labels.length - 2] + "." + labels[labels.length - 1];
            if (TWO_LEVEL_SUFFIXES.contains(lastTwo)) {
                suffixLabels = 2;
            }
        }
        int labelIndex = labels.length - suffixLabels - 1;
        if (labelIndex < 0) {
            return null;
        }
        String suffix = String.join(".", Arrays.copyOfRange(labels, labelIndex + 1, labels.length));
        return new RegistrableSplit(List.of(Arrays.copyOfRange(labels, 0, labelIndex)), labels[labelIndex], suffix);
    }

    String registrableDomain() {
        return label + "." + suffix;
    }
}
