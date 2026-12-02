package dev.lookalikewatch.alert;

import java.time.Instant;
import java.util.List;

/** Everything a sender needs to render one alert. */
public record Alert(
        String brandName,
        String brandPrimaryDomain,
        String domain,
        String unicodeDomain,
        Severity severity,
        AlertReason reason,
        String matchDetail,
        boolean hasA,
        boolean hasMx,
        List<String> resolvedIps,
        String certIssuer,
        Instant certNotBefore) {

    public Alert {
        resolvedIps = List.copyOf(resolvedIps);
    }

    /** One-line text form, stored in {@code alerts.message} and used by the logging sender. */
    public String summary() {
        String name = domain.equals(unicodeDomain) ? domain : unicodeDomain + " (" + domain + ")";
        return "[%s] %s looks like %s (%s): %s; A=%s MX=%s%s".formatted(
                severity, name, brandPrimaryDomain, matchDetail, reason.description(),
                hasA ? "yes" : "no", hasMx ? "yes" : "no",
                certIssuer == null ? "" : "; cert issuer=" + certIssuer);
    }
}
