package dev.lookalikewatch.brand;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BrandRepository {

    private final JdbcTemplate jdbc;

    public BrandRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Insert or update by primary domain; returns the brand id. */
    public long upsert(String name, String primaryDomain, List<String> keywords, List<String> allowlistedDomains) {
        Long id = jdbc.queryForObject("""
                INSERT INTO monitored_brands (name, primary_domain, keywords, allowlisted_domains)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (primary_domain) DO UPDATE
                   SET name = EXCLUDED.name,
                       keywords = EXCLUDED.keywords,
                       allowlisted_domains = EXCLUDED.allowlisted_domains
                RETURNING id
                """, Long.class, name, primaryDomain,
                keywords.toArray(String[]::new), allowlistedDomains.toArray(String[]::new));
        return id;
    }

    public List<Brand> findAll() {
        return jdbc.query("""
                SELECT id, name, primary_domain, keywords, allowlisted_domains
                  FROM monitored_brands ORDER BY id
                """, (rs, i) -> new Brand(rs.getLong("id"), rs.getString("name"), rs.getString("primary_domain"),
                textArray(rs, "keywords"), textArray(rs, "allowlisted_domains")));
    }

    static List<String> textArray(ResultSet rs, String column) throws SQLException {
        Array array = rs.getArray(column);
        return array == null ? List.of() : List.of((String[]) array.getArray());
    }
}
