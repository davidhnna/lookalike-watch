package dev.lookalikewatch.ct;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** A Static CT API ("tiled") log: verified checkpoints plus full data tiles only. */
public final class StaticCtSource implements CtSource {

    public static final int TILE_WIDTH = 256;

    private final CtLog log;
    private final HttpFetcher http;
    private final CheckpointVerifier verifier;
    private final String base;

    public StaticCtSource(CtLog log, HttpFetcher http) {
        this.log = log;
        this.http = http;
        this.verifier = CheckpointVerifier.forLog(log);
        this.base = log.monitoringUrl().endsWith("/") ? log.monitoringUrl() : log.monitoringUrl() + "/";
    }

    @Override
    public String id() {
        return log.logId();
    }

    @Override
    public String description() {
        return log.description();
    }

    @Override
    public int batchSize() {
        return TILE_WIDTH;
    }

    @Override
    public long verifiedTreeSize() throws IOException {
        return checkpoint().treeSize();
    }

    public Checkpoint checkpoint() throws IOException {
        return verifier.verify(Checkpoint.parse(rawCheckpoint()));
    }

    public byte[] rawCheckpoint() throws IOException {
        return http.get(base + "checkpoint");
    }

    public byte[] rawDataTile(long tileIndex) throws IOException {
        return http.get(base + TilePath.dataTile(tileIndex));
    }

    @Override
    public List<CtEntry> batch(long tileIndex) throws IOException {
        List<DataTileParser.TileLeaf> leaves =
                DataTileParser.parse(rawDataTile(tileIndex), tileIndex * TILE_WIDTH, TILE_WIDTH);
        List<CtEntry> entries = new ArrayList<>(leaves.size());
        for (DataTileParser.TileLeaf leaf : leaves) {
            CertificateNames.extract(log.description(), leaf).ifPresent(entries::add);
        }
        return entries;
    }
}
