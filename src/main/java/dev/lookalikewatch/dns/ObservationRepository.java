package dev.lookalikewatch.dns;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ObservationRepository {

    private final JdbcTemplate jdbc;

    public ObservationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(Observation o) {
        jdbc.update("""
                INSERT INTO observations (candidate_id, observed_at, dns_status, has_a, has_mx, has_ns,
                                          resolved_ips, cert_seen, cert_issuer, cert_not_before)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                o.candidateId(), toOffset(o.observedAt()), o.status().name(), o.hasA(), o.hasMx(), o.hasNs(),
                o.resolvedIps().toArray(String[]::new), o.certSeen(), o.certIssuer(), toOffset(o.certNotBefore()));
    }

    /** Latest observation whose DNS outcome was conclusive (NOERROR / NXDOMAIN). */
    public Optional<Observation> latestConclusive(long candidateId) {
        List<Observation> rows = jdbc.query("""
                SELECT * FROM observations
                 WHERE candidate_id = ? AND dns_status IN ('NOERROR', 'NXDOMAIN')
                 ORDER BY observed_at DESC, id DESC
                 LIMIT 1
                """, ObservationRepository::map, candidateId);
        return rows.stream().findFirst();
    }

    static Observation map(ResultSet rs, int rowNum) throws SQLException {
        String[] ips = (String[]) rs.getArray("resolved_ips").getArray();
        OffsetDateTime notBefore = rs.getObject("cert_not_before", OffsetDateTime.class);
        return new Observation(
                rs.getLong("candidate_id"),
                rs.getObject("observed_at", OffsetDateTime.class).toInstant(),
                DnsStatus.valueOf(rs.getString("dns_status")),
                rs.getBoolean("has_a"),
                rs.getBoolean("has_mx"),
                rs.getBoolean("has_ns"),
                List.of(ips),
                rs.getBoolean("cert_seen"),
                rs.getString("cert_issuer"),
                notBefore == null ? null : notBefore.toInstant());
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }
}
