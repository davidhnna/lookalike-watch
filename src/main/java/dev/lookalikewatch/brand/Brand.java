package dev.lookalikewatch.brand;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record Brand(long id, String name, String primaryDomain, List<String> keywords, List<String> allowlistedDomains) {

    public Brand {
        keywords = List.copyOf(keywords);
        allowlistedDomains = List.copyOf(allowlistedDomains);
    }

    /** Primary + allowlisted domains: never alerted on. */
    public Set<String> ownedDomains() {
        return Stream.concat(Stream.of(primaryDomain), allowlistedDomains.stream()).collect(Collectors.toUnmodifiableSet());
    }
}
