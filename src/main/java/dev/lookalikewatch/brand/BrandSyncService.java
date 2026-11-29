package dev.lookalikewatch.brand;

import dev.lookalikewatch.candidate.CandidateRepository;
import dev.lookalikewatch.config.LookalikeProperties;
import dev.lookalikewatch.permutation.DomainName;
import dev.lookalikewatch.permutation.PermutationGenerator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Upserts brands from configuration and stores their generated permutations. Idempotent. */
@Service
public class BrandSyncService {

    private static final Logger log = LoggerFactory.getLogger(BrandSyncService.class);

    private final LookalikeProperties properties;
    private final BrandRepository brands;
    private final CandidateRepository candidates;
    private final PermutationGenerator generator;

    public BrandSyncService(LookalikeProperties properties, BrandRepository brands,
                            CandidateRepository candidates, PermutationGenerator generator) {
        this.properties = properties;
        this.brands = brands;
        this.candidates = candidates;
        this.generator = generator;
    }

    @Transactional
    public void sync() {
        if (properties.brands().isEmpty()) {
            log.warn("No brands configured (lookalike.brands); nothing to monitor");
            return;
        }
        for (LookalikeProperties.Brand b : properties.brands()) {
            String primary = DomainName.toAscii(b.primaryDomain());
            List<String> allowlist = b.allowlistedDomains().stream().map(DomainName::toAscii).toList();
            long id = brands.upsert(b.name(), primary, b.keywords(), allowlist);
            var permutations = generator.generate(primary, allowlist);
            int added = candidates.insertPermutations(id, permutations);
            log.info("Brand '{}' ({}): {} permutations, {} new", b.name(), primary, permutations.size(), added);
        }
    }
}
