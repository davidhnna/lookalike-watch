package dev.lookalikewatch.ct;

import java.time.Instant;

/**
 * A tiled log as described by the CT log list.
 *
 * @param logId          base64 SHA-256 of the log's public key
 * @param key            base64 DER SubjectPublicKeyInfo
 * @param intervalStart  certificates expiring at or after this go to this log
 * @param intervalEnd    ... and before this
 */
public record CtLog(String operator, String description, String logId, String key, String submissionUrl,
                    String monitoringUrl, String state, Instant intervalStart, Instant intervalEnd) {

    /** The checkpoint origin: submission prefix without scheme or trailing slashes. */
    public String origin() {
        String s = submissionUrl.replaceFirst("^[a-zA-Z]+://", "");
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    public boolean coversExpiry(Instant notAfter) {
        return !notAfter.isBefore(intervalStart) && notAfter.isBefore(intervalEnd);
    }
}
