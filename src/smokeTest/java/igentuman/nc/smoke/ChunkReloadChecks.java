package igentuman.nc.smoke;

import net.minecraft.server.level.ServerLevel;

final class ChunkReloadChecks {
    static void processPendingUnloads(ServerLevel level) {
        var chunkSource = level.getChunkSource();
        long tasksDeadline = System.nanoTime() + 2_000_000;
        while (System.nanoTime() < tasksDeadline && chunkSource.pollTask()) {
        }
        long unloadDeadline = System.nanoTime() + 2_000_000;
        chunkSource.tick(() -> System.nanoTime() < unloadDeadline, false);
    }

    private ChunkReloadChecks() {
    }
}
