package igentuman.nc.gametest;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;

import java.util.function.Consumer;

/** One registered GameTest. Tests sharing an environment run in the same batch, environments run one after another. */
public record GameTestCase(String name, int maxTicks, Identifier structure, Environment environment,
                           Consumer<GameTestHelper> run) {

    public enum Environment {
        /** Storage, pipe and world smoke tests. */
        SMOKE,
        /** Formation, validation errors and operation of single multiblocks. */
        MULTIBLOCK,
        /** Explosions and meltdowns. */
        DESTRUCTION,
        /** Real chunk unloads and loads, placed far away from the test grid. */
        CHUNK_RELOAD,
        /** Accelerator scale preset 2. */
        LARGE_ACCELERATORS,
        /** Many or very large structures and high-frequency edits. */
        STRESS,
        /** Every server tick is stretched past 50 ms. */
        LOW_TPS,
        /** Reloads datapacks for the whole server. */
        DATA_RELOAD
    }

    public static final Identifier ARENA = Identifier.fromNamespaceAndPath(NuclearCraftSmokeTests.MOD_ID, "arena");
    public static final int ARENA_SIZE = 32;

    /** A test in an empty 32-block cube. */
    public static GameTestCase arena(String name, int maxTicks, Environment environment, Consumer<GameTestHelper> run) {
        return new GameTestCase(name, maxTicks, ARENA, environment, run);
    }
}
