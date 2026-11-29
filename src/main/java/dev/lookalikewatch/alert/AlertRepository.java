package dev.lookalikewatch.alert;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AlertRepository {

    private final JdbcTemplate jdbc;

    public AlertRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Claims the (candidate, reason, channel) slot. Returns the new id, or empty when that alert
     * was already recorded, in which case the caller must not send it again.
     */
    public Optional<Long> tryRecord(long candidateId, Severity severity, AlertReason reason, String channel, String message) {
        List<Long> ids = jdbc.queryForList("""
                INSERT INTO alerts (candidate_id, severity, reason, channel, message)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (candidate_id, reason, channel) DO NOTHING
                RETURNING id
                """, Long.class, candidateId, severity.name(), reason.name(), channel, message);
        return ids.stream().findFirst();
    }

    /** Releases a claimed slot after a failed delivery so the next run retries it. */
    public void delete(long id) {
        jdbc.update("DELETE FROM alerts WHERE id = ?", id);
    }

    public int countFor(long candidateId) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM alerts WHERE candidate_id = ?", Integer.class, candidateId);
        return n == null ? 0 : n;
    }
}
