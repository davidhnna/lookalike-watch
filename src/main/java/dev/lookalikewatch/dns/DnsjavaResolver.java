package dev.lookalikewatch.dns;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.xbill.DNS.ARecord;
import org.xbill.DNS.DClass;
import org.xbill.DNS.MXRecord;
import org.xbill.DNS.Message;
import org.xbill.DNS.NSRecord;
import org.xbill.DNS.Name;
import org.xbill.DNS.Rcode;
import org.xbill.DNS.Record;
import org.xbill.DNS.Section;
import org.xbill.DNS.SimpleResolver;
import org.xbill.DNS.TextParseException;
import org.xbill.DNS.Type;

/**
 * Sends one query per call to a configured recursive resolver. Uses {@link SimpleResolver}
 * directly rather than {@code Lookup} so there is no local cache or search-path expansion
 * between us and the answer.
 */
public final class DnsjavaResolver implements DnsResolver {

    private final SimpleResolver resolver;

    public DnsjavaResolver(String host, int port, Duration timeout) throws UnknownHostException {
        this.resolver = new SimpleResolver(Objects.requireNonNull(host, "host"));
        this.resolver.setPort(port);
        this.resolver.setTimeout(timeout);
    }

    @Override
    public DnsAnswer query(String domain, RecordType type) {
        int qtype = switch (type) {
            case A -> Type.A;
            case MX -> Type.MX;
            case NS -> Type.NS;
        };
        Message response;
        try {
            Name name = Name.fromString(domain.endsWith(".") ? domain : domain + ".");
            response = resolver.send(Message.newQuery(Record.newRecord(name, qtype, DClass.IN)));
        } catch (TextParseException e) {
            return DnsAnswer.failure(DnsStatus.ERROR);
        } catch (IOException e) {
            return DnsAnswer.failure(isTimeout(e) ? DnsStatus.TIMEOUT : DnsStatus.ERROR);
        }

        int rcode = response.getRcode();
        if (rcode == Rcode.NXDOMAIN) {
            return DnsAnswer.failure(DnsStatus.NXDOMAIN);
        }
        if (rcode == Rcode.SERVFAIL) {
            return DnsAnswer.failure(DnsStatus.SERVFAIL);
        }
        if (rcode != Rcode.NOERROR) {
            return DnsAnswer.failure(DnsStatus.ERROR);
        }

        List<String> values = response.getSection(Section.ANSWER).stream()
                .filter(r -> r.getType() == qtype)
                .map(DnsjavaResolver::rdata)
                .filter(v -> !v.isEmpty())
                .toList();
        return new DnsAnswer(DnsStatus.NOERROR, values);
    }

    private static String rdata(Record r) {
        return switch (r) {
            case ARecord a -> a.getAddress().getHostAddress();
            // RFC 7505 "null MX" (target ".") explicitly means "accepts no mail".
            case MXRecord mx -> mx.getTarget().equals(Name.root) ? "" : mx.getTarget().toString(true);
            case NSRecord ns -> ns.getTarget().toString(true);
            default -> r.rdataToString();
        };
    }

    private static boolean isTimeout(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SocketTimeoutException
                    || (t.getMessage() != null && t.getMessage().toLowerCase().contains("timed out"))) {
                return true;
            }
        }
        return false;
    }
}
