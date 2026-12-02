package dev.lookalikewatch.config;

import dev.lookalikewatch.dns.DnsProbe;
import dev.lookalikewatch.dns.DnsResolver;
import dev.lookalikewatch.dns.DnsjavaResolver;
import dev.lookalikewatch.dns.RateLimiter;
import dev.lookalikewatch.permutation.GeneratorConfig;
import dev.lookalikewatch.permutation.PermutationGenerator;
import dev.lookalikewatch.permutation.Technique;
import java.net.UnknownHostException;
import java.time.Clock;
import java.util.EnumSet;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class AppConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    PermutationGenerator permutationGenerator(LookalikeProperties props) {
        LookalikeProperties.Generator g = props.generator();
        return new PermutationGenerator(new GeneratorConfig(g.tlds(), g.keywords(), EnumSet.allOf(Technique.class)));
    }

    @Bean
    DnsResolver dnsResolver(LookalikeProperties props) throws UnknownHostException {
        LookalikeProperties.Dns dns = props.dns();
        return new DnsjavaResolver(dns.resolver(), dns.port(), dns.timeout());
    }

    @Bean
    DnsProbe dnsProbe(DnsResolver resolver, LookalikeProperties props, Clock clock) {
        return new DnsProbe(resolver, new RateLimiter(props.dns().qps()), clock);
    }
}
