package igentuman.nc.smoke;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import org.slf4j.Logger;

import java.util.Locale;

import static igentuman.nc.setup.registration.NCBlocks.TPS_LOAD_TEST_BLOCK;

final class TpsTestLoad {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int SAMPLE_TICKS = 12;
    private static final long SLOW_TICK_NANOS = 55_000_000;
    private static final int CALIBRATION_AVERAGE_MILLIS = 85;
    private static final int MAX_BLOCKS = 128;

    private final ServerLevel level;
    private final BlockPos origin;
    private int blocks;
    private int nextCalibrationSample;
    private boolean previousSampleQualified;

    TpsTestLoad(ServerLevel level, BlockPos origin) {
        this(level, origin, 4);
    }

    TpsTestLoad(ServerLevel level, BlockPos origin, int initialBlocks) {
        this.level = level;
        this.origin = origin;
        addBlocks(initialBlocks);
    }

    boolean calibrate() {
        int now = level.getServer().getTickCount();
        if (now < nextCalibrationSample) {
            return false;
        }
        nextCalibrationSample = now + SAMPLE_TICKS;
        var sample = sample();
        if (sample.isSlow() && (sample.averageMillis() >= CALIBRATION_AVERAGE_MILLIS || blocks == MAX_BLOCKS)) {
            if (previousSampleQualified) {
                LOGGER.info("Low TPS smoke test load established: {}", sample);
                return true;
            }
            previousSampleQualified = true;
            return false;
        }
        previousSampleQualified = false;
        if (blocks < MAX_BLOCKS) {
            addBlocks(Math.min(blocks, MAX_BLOCKS - blocks));
        }
        return false;
    }

    TickSample sample() {
        return sample(level, blocks);
    }

    static TickSample sample(ServerLevel level, int blocks) {
        var server = level.getServer();
        long[] times = server.tickTimes;
        int now = server.getTickCount();
        if (now <= SAMPLE_TICKS) {
            return new TickSample(blocks, 0, 0, 0);
        }
        long total = 0;
        int slowTicks = 0;
        int fastTicks = 0;
        for (int tick = now - SAMPLE_TICKS; tick < now; tick++) {
            long nanos = times[Math.floorMod(tick, times.length)];
            total += nanos;
            if (nanos >= SLOW_TICK_NANOS) {
                slowTicks++;
            }
            if (nanos > 0 && nanos < 50_000_000) {
                fastTicks++;
            }
        }
        return new TickSample(blocks, total / (SAMPLE_TICKS * 1_000_000.0), slowTicks, fastTicks);
    }

    record TickSample(int blocks, double averageMillis, int slowTicks, int fastTicks) {
        boolean isSlow() {
            return slowTicks >= 10 && averageMillis >= SLOW_TICK_NANOS / 1_000_000.0;
        }

        boolean isNormal() {
            return fastTicks >= 10 && averageMillis < 50;
        }

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%d load blocks, %.1f ms/tick, %d/%d ticks >= 55 ms, %d/%d ticks < 50 ms",
                    blocks, averageMillis, slowTicks, SAMPLE_TICKS, fastTicks, SAMPLE_TICKS);
        }
    }

    void remove() {
        LOGGER.info("Low TPS smoke test load at completion: {}", sample());
        for (int i = 0; i < blocks; i++) {
            level.setBlockAndUpdate(origin.above(i), Blocks.AIR.defaultBlockState());
        }
    }

    private void addBlocks(int count) {
        var state = TPS_LOAD_TEST_BLOCK.get().defaultBlockState();
        for (int i = 0; i < count; i++) {
            var pos = origin.above(blocks);
            if (!level.isEmptyBlock(pos) || !level.setBlockAndUpdate(pos, state)) {
                throw new IllegalStateException("Could not place TPS load block at " + pos.toShortString());
            }
            blocks++;
        }
        nextCalibrationSample = level.getServer().getTickCount() + SAMPLE_TICKS + 1;
    }
}
