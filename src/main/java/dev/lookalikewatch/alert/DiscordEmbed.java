package dev.lookalikewatch.alert;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Builds the Discord webhook payload for one alert. Pure; serialized by the sender. */
public final class DiscordEmbed {

    private static final int RED = 0xE74C3C;
    private static final int ORANGE = 0xE67E22;
    private static final int YELLOW = 0xF1C40F;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC);

    private DiscordEmbed() {
    }

    public static Map<String, Object> payload(Alert alert) {
        List<Map<String, Object>> fields = new ArrayList<>();
        fields.add(field("Brand", alert.brandName() + " (" + alert.brandPrimaryDomain() + ")", false));
        fields.add(field("Lookalike", lookalike(alert), false));
        fields.add(field("Severity", alert.severity().name(), true));
        fields.add(field("A record", alert.hasA() ? "yes" : "no", true));
        fields.add(field("MX record", alert.hasMx() ? "yes (can send/receive mail)" : "no", true));
        fields.add(field("Why it matched", alert.matchDetail(), false));
        if (!alert.resolvedIps().isEmpty()) {
            fields.add(field("Resolves to", String.join(", ", alert.resolvedIps().stream().limit(5).toList()), false));
        }
        if (alert.certIssuer() != null) {
            String issued = alert.certNotBefore() == null ? "" : ", valid from " + DAY.format(alert.certNotBefore());
            fields.add(field("Certificate", alert.certIssuer() + issued, false));
        }
        fields.add(field("Investigate", "[crt.sh certificate history](" + crtShLink(alert.domain()) + ")", false));

        Map<String, Object> embed = new LinkedHashMap<>();
        embed.put("title", truncate(alert.severity() + ": " + alert.unicodeDomain(), 256));
        embed.put("description", alert.reason().description());
        embed.put("color", switch (alert.severity()) {
            case HIGH -> RED;
            case MEDIUM -> ORANGE;
            case LOW -> YELLOW;
        });
        embed.put("fields", fields);
        embed.put("footer", Map.of("text", "lookalike-watch · passive monitoring (DNS + Certificate Transparency)"));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("username", "lookalike-watch");
        payload.put("embeds", List.of(embed));
        payload.put("allowed_mentions", Map.of("parse", List.of())); // never ping from attacker-chosen text
        return payload;
    }

    /** Both forms for IDNs, so a reader sees what the victim sees and what to search for. */
    static String lookalike(Alert alert) {
        return alert.domain().equals(alert.unicodeDomain())
                ? "`" + alert.domain() + "`"
                : "`" + alert.unicodeDomain() + "` (punycode `" + alert.domain() + "`)";
    }

    static String crtShLink(String domain) {
        return "https://crt.sh/?q=" + URLEncoder.encode(domain, StandardCharsets.UTF_8);
    }

    private static Map<String, Object> field(String name, String value, boolean inline) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("name", name);
        f.put("value", truncate(value == null || value.isBlank() ? "-" : value, 1024));
        f.put("inline", inline);
        return f;
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
