-- Resume position per CT log. next_index is always a multiple of the log's batch size (256).
CREATE TABLE ct_log_state (
    source_id   TEXT PRIMARY KEY,
    description TEXT        NOT NULL,
    next_index  BIGINT      NOT NULL CHECK (next_index >= 0),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
