package igentuman.nc.gametest;

import com.mojang.serialization.MapCodec;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Unit;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.concurrent.TimeUnit;

/** Slows the server thread down on purpose. Multiblocks validate on worker threads that depend on it. */
public final class ServerLag {

    /** Below 20 TPS, with worker threads getting far more time per tick than usual. */
    private static final int LOW_TPS_MILLIS = 60;

    private static int tickMillis;
    private static int stallMillis;

    private ServerLag() {}

    /** Blocks the server thread once, at the end of the current tick. */
    public static void stallOnce(int millis) {
        stallMillis = millis;
    }

    static void onServerTick(ServerTickEvent.Post event) {
        int millis = tickMillis + stallMillis;
        stallMillis = 0;
        if (millis <= 0) return;
        try {
            TimeUnit.MILLISECONDS.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /** Keeps every tick of a test batch slow. */
    public record LowTps() implements TestEnvironmentDefinition<Unit> {

        private static final MapCodec<LowTps> CODEC = MapCodec.unit(LowTps::new);

        @Override
        public Unit setup(ServerLevel level) {
            tickMillis = LOW_TPS_MILLIS;
            return Unit.INSTANCE;
        }

        @Override
        public void teardown(ServerLevel level, Unit data) {
            tickMillis = 0;
        }

        @Override
        public MapCodec<LowTps> codec() {
            return CODEC;
        }
    }
}
