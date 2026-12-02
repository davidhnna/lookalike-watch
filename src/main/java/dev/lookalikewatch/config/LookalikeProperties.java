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
        @DefaultValue Generator generator) {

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
}
