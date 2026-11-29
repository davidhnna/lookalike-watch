package dev.lookalikewatch.candidate;

import java.time.Instant;

/** A stored lookalike, joined with its brand name for convenience. */
public record Candidate(
        long id,
        long brandId,
        String brandName,
        String brandPrimaryDomain,
        String domain,
        String unicodeDomain,
        String generationMethod,
        String detail,
        CandidateSource source,
        Instant firstSeenAt) {
}
