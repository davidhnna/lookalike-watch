package dev.lookalikewatch.candidate;

import dev.lookalikewatch.permutation.Permutation;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CandidateRepository {

    private static final String SELECT = """
            SELECT c.id, c.brand_id, b.name AS brand_name, b.primary_domain, c.domain, c.unicode_domain,
                   c.generation_method, c.detail, c.source, c.first_seen_at
              FROM candidates c
              JOIN monitored_brands b ON b.id = c.brand_id
            """;

    private final JdbcTemplate jdbc;

    public CandidateRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Inserts generated permutations; existing (brand, domain) pairs are left untouched. Returns rows added. */
    public int insertPermutations(long brandId, List<Permutation> permutations) {
        int[][] counts = jdbc.batchUpdate("""
                INSERT INTO candidates (brand_id, domain, unicode_domain, generation_method, detail, source)
                VALUES (?, ?, ?, ?, ?, 'PERMUTATION')
                ON CONFLICT (brand_id, domain) DO NOTHING
                """, permutations, 500, (ps, p) -> {
                    ps.setLong(1, brandId);
                    ps.setString(2, p.domain());
                    ps.setString(3, p.unicode());
                    ps.setString(4, p.technique().name());
                    ps.setString(5, p.detail());
                });
        return Arrays.stream(counts).flatMapToInt(Arrays::stream).filter(n -> n > 0).sum();
    }

    /**
     * Records a lookalike seen in Certificate Transparency and returns it. A domain already known
     * (e.g. as a permutation) keeps its original source and method.
     */
    public Candidate upsertCtSighting(long brandId, String domain, String unicodeDomain, String method, String detail) {
        Long id = jdbc.queryForObject("""
                INSERT INTO candidates (brand_id, domain, unicode_domain, generation_method, detail, source)
                VALUES (?, ?, ?, ?, ?, 'CT_LOG')
                ON CONFLICT (brand_id, domain) DO UPDATE SET domain = EXCLUDED.domain
                RETURNING id
                """, Long.class, brandId, domain, unicodeDomain, method, detail);
        return findById(id).orElseThrow();
    }

    public java.util.Optional<Candidate> findById(long id) {
        return jdbc.query(SELECT + " WHERE c.id = ?", CandidateRepository::map, id).stream().findFirst();
    }

    public List<Candidate> findAll() {
        return jdbc.query(SELECT + " ORDER BY c.id", CandidateRepository::map);
    }

    static Candidate map(ResultSet rs, int rowNum) throws SQLException {
        return new Candidate(
                rs.getLong("id"),
                rs.getLong("brand_id"),
                rs.getString("brand_name"),
                rs.getString("primary_domain"),
                rs.getString("domain"),
                rs.getString("unicode_domain"),
                rs.getString("generation_method"),
                rs.getString("detail"),
                CandidateSource.valueOf(rs.getString("source")),
                rs.getObject("first_seen_at", OffsetDateTime.class).toInstant());
    }
}
