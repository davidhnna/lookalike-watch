package dev.lookalikewatch;

import dev.lookalikewatch.brand.BrandSyncService;
import dev.lookalikewatch.config.LookalikeProperties;
import dev.lookalikewatch.dns.DnsCheckJob;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** On boot: sync configured brands and candidates, then optionally run one DNS check. */
@Component
public class StartupRunner implements ApplicationRunner {

    private final BrandSyncService brandSync;
    private final DnsCheckJob dnsCheck;
    private final LookalikeProperties properties;

    public StartupRunner(BrandSyncService brandSync, DnsCheckJob dnsCheck, LookalikeProperties properties) {
        this.brandSync = brandSync;
        this.dnsCheck = dnsCheck;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        brandSync.sync();
        if (properties.dns().runOnStartup()) {
            dnsCheck.runOnce();
        }
    }
}
