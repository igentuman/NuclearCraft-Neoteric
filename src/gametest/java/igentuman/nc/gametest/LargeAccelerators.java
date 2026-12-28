package igentuman.nc.gametest;

import com.mojang.serialization.MapCodec;
import igentuman.nc.config.Multiblocks;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.server.level.ServerLevel;

/** Runs a test batch with accelerator scale preset 2, which allows 60 to 1,000 blocks. */
public record LargeAccelerators() implements TestEnvironmentDefinition<Integer> {

    private static final MapCodec<LargeAccelerators> CODEC = MapCodec.unit(LargeAccelerators::new);

    @Override
    public Integer setup(ServerLevel level) {
        int previous = Multiblocks.acceleratorScalePreset;
        Multiblocks.acceleratorScalePreset = 2;
        return previous;
    }

    @Override
    public void teardown(ServerLevel level, Integer previous) {
        Multiblocks.acceleratorScalePreset = previous;
    }

    @Override
    public MapCodec<LargeAccelerators> codec() {
        return CODEC;
    }
}
