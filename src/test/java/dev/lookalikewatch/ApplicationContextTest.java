package dev.lookalikewatch;

import static org.assertj.core.api.Assertions.assertThat;

import dev.lookalikewatch.alert.AlertSender;
import dev.lookalikewatch.alert.LoggingAlertSender;
import dev.lookalikewatch.brand.BrandRepository;
import dev.lookalikewatch.candidate.CandidateRepository;
import dev.lookalikewatch.persistence.PostgresTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Boots the full app against Postgres with one brand and no live DNS. */
@SpringBootTest(properties = {
        "lookalike.dns.run-on-startup=false",
        "lookalike.ct.enabled=false",
        "lookalike.brands[0].name=Context Test",
        "lookalike.brands[0].primary-domain=contexttest.ca",
        "lookalike.brands[0].allowlisted-domains[0]=contexttest.com"
})
@ActiveProfiles("dry-run")
class ApplicationContextTest extends PostgresTestBase {

    @Autowired BrandRepository brands;
    @Autowired CandidateRepository candidates;
    @Autowired AlertSender sender;

    @Test
    void dryRunProfileLogsInsteadOfSending() {
        assertThat(sender).isInstanceOf(LoggingAlertSender.class);
        assertThat(sender.channel()).isEqualTo("dry-run");
    }

    @Test
    void startupSyncsBrandAndGeneratesCandidates() {
        assertThat(brands.findAll()).anySatisfy(b -> assertThat(b.primaryDomain()).isEqualTo("contexttest.ca"));
        assertThat(candidates.findAll())
                .isNotEmpty()
                .noneMatch(c -> c.domain().equals("contexttest.com") || c.domain().equals("contexttest.ca"));
    }
}
