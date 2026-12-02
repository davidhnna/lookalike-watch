package dev.lookalikewatch.dns;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** In-memory resolver. Unknown names answer NXDOMAIN; records every query it receives. */
final class FakeDnsResolver implements DnsResolver {

    private final Map<String, DnsAnswer> answers = new HashMap<>();
    final List<String> queries = new ArrayList<>();

    FakeDnsResolver answer(String domain, RecordType type, DnsAnswer answer) {
        answers.put(domain + "/" + type, answer);
        return this;
    }

    @Override
    public DnsAnswer query(String domain, RecordType type) {
        queries.add(domain + "/" + type);
        DnsAnswer known = answers.get(domain + "/" + type);
        if (known != null) {
            return known;
        }
        boolean nameExists = answers.keySet().stream().anyMatch(k -> k.startsWith(domain + "/"));
        return nameExists ? DnsAnswer.of() : DnsAnswer.failure(DnsStatus.NXDOMAIN);
    }
}
