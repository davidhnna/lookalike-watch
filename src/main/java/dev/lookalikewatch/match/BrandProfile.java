package dev.lookalikewatch.match;

import dev.lookalikewatch.permutation.DomainName;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A brand prepared for matching: its label and skeleton are computed once, because the CT
 * monitor runs the matcher against every name in every certificate.
 *
 * @param keywords     distinctive brand words, lowercased (the brand label is always included)
 * @param ownedDomains primary + allowlisted domains, ASCII; these and their subdomains never match
 */
public record BrandProfile(
        long brandId,
        String primaryDomain,
        String label,
        Confusables.Skeleton skeleton,
        List<String> keywords,
        Set<String> ownedDomains) {

    public static BrandProfile of(long brandId, String primaryDomain, List<String> keywords, List<String> allowlisted) {
        DomainName primary = DomainName.parse(primaryDomain);
        List<String> kw = Stream.concat(Stream.of(primary.label()), keywords.stream())
                .map(k -> k.strip().toLowerCase(Locale.ROOT))
                .filter(k -> !k.isEmpty())
                .distinct()
                .toList();
        Set<String> owned = Stream.concat(Stream.of(primary.asString()), allowlisted.stream().map(DomainName::toAscii))
                .collect(Collectors.toUnmodifiableSet());
        return new BrandProfile(brandId, primary.asString(), primary.label(),
                Confusables.skeleton(primary.label()), kw, owned);
    }

    public boolean owns(String asciiDomain) {
        for (String d : ownedDomains) {
            if (asciiDomain.equals(d) || asciiDomain.endsWith("." + d)) {
                return true;
            }
        }
        return false;
    }
}
