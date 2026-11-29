package dev.lookalikewatch.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Everything under {@code lookalike.*}. Brands usually come from {@code config/brands.yml}. */
@ConfigurationProperties("lookalike")
public record LookalikeProperties(
        @DefaultValue List<Brand> brands,
        @DefaultValue Dns dns,
        @DefaultValue Generator generator,
        @DefaultValue Matcher matcher,
        @DefaultValue Ct ct) {

    public record Brand(
            String name,
            String primaryDomain,
            @DefaultValue List<String> keywords,
            @DefaultValue List<String> allowlistedDomains) {
    }

    /**
     * @param resolver     recursive resolver to query (IP or hostname)
     * @param port         resolver port
     * @param qps          max DNS queries per second across the whole run
     * @param timeout      per-query timeout
     * @param runOnStartup run one full check right after startup (in addition to the cron)
     */
    public record Dns(
            @DefaultValue("1.1.1.1") String resolver,
            @DefaultValue("53") int port,
            @DefaultValue("10") double qps,
            @DefaultValue("3s") Duration timeout,
            @DefaultValue("true") boolean runOnStartup) {
    }

    public record Generator(
            @DefaultValue({"ca", "com", "net", "co", "org", "info", "shop", "online"}) List<String> tlds,
            @DefaultValue({"login", "secure", "portal", "support", "billing"}) List<String> keywords) {
    }

    /** See {@link dev.lookalikewatch.match.MatcherConfig}. */
    public record Matcher(
            @DefaultValue("1") int maxEdits,
            @DefaultValue("5") int minLabelLengthForEdits,
            @DefaultValue("6") int minLengthForContainment) {
    }

    /**
     * @param operator         CT log operator whose tiled logs to follow
     * @param logCount         how many of that operator's current logs to tail
     * @param expiryLookahead  typical lifetime of new certificates; picks the shard they land in
     * @param pollInterval     pause between polls once caught up
     * @param maxTilesPerPoll  cap per poll so one log cannot starve the others
     * @param maxLagTiles      if further behind than this (e.g. after downtime), skip ahead
     * @param userAgent        identifies this client to log operators
     */
    public record Ct(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("https://www.gstatic.com/ct/log_list/v3/log_list.json") String logListUrl,
            @DefaultValue("Let's Encrypt") String operator,
            @DefaultValue("1") int logCount,
            @DefaultValue("90d") Duration expiryLookahead,
            @DefaultValue("10s") Duration pollInterval,
            @DefaultValue("200") int maxTilesPerPoll,
            @DefaultValue("20000") long maxLagTiles,
            @DefaultValue("lookalike-watch/0.1 (+https://github.com/davidhnna/lookalike-watch)") String userAgent,
            @DefaultValue("30s") Duration httpTimeout) {
    }
}
