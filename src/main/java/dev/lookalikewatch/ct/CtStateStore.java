package dev.lookalikewatch.ct;

import java.util.OptionalLong;

/** Where each log's resume position is kept. */
public interface CtStateStore {

    OptionalLong nextIndex(String sourceId);

    void saveNextIndex(String sourceId, String description, long nextIndex);
}
