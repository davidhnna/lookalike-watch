package dev.lookalikewatch.ct;

import java.util.List;
import java.util.OptionalLong;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCtStateStore implements CtStateStore {

    private final JdbcTemplate jdbc;

    public JdbcCtStateStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public OptionalLong nextIndex(String sourceId) {
        List<Long> rows = jdbc.queryForList(
                "SELECT next_index FROM ct_log_state WHERE source_id = ?", Long.class, sourceId);
        return rows.isEmpty() ? OptionalLong.empty() : OptionalLong.of(rows.get(0));
    }

    @Override
    public void saveNextIndex(String sourceId, String description, long nextIndex) {
        jdbc.update("""
                INSERT INTO ct_log_state (source_id, description, next_index, updated_at)
                VALUES (?, ?, ?, now())
                ON CONFLICT (source_id) DO UPDATE
                   SET next_index = EXCLUDED.next_index, description = EXCLUDED.description, updated_at = now()
                """, sourceId, description, nextIndex);
    }
}
