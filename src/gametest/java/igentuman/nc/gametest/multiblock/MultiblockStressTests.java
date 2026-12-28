package igentuman.nc.gametest.multiblock;

import com.mojang.logging.LogUtils;
import igentuman.nc.block.MultiblockControllerBlock;
import igentuman.nc.block_entity.MultiblockControllerBE;
import igentuman.nc.block_entity.fission.FissionReactorControllerBE;
import igentuman.nc.gametest.GameTestCase;
import igentuman.nc.gametest.GameTestCase.Environment;
import igentuman.nc.gametest.ServerLag;
import igentuman.nc.gametest.multiblock.MultiblockLayouts.Machine;
import igentuman.nc.multiblock.MultiblockHandler;
import igentuman.nr.radiation.source.Corium;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Function;

import static igentuman.nc.gametest.GameTestCase.arena;
import static igentuman.nc.gametest.multiblock.MultiblockLayout.AIR;
import static igentuman.nc.gametest.multiblock.MultiblockLayout.block;

/** Multiblocks under load: crowds, maximum sizes, constant edits, explosions, chunk reloads, lag and datapack reloads. */
public final class MultiblockStressTests {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int TICKS = 20_000;
    private static final String WRONG_OUTER = "multiblock.validation.wrong_outer";
    private static final AtomicInteger REMOTE_SITES = new AtomicInteger();

    private MultiblockStressTests() {}

    public static List<GameTestCase> tests() {
        List<GameTestCase> tests = new ArrayList<>();
        tests.add(arena("stress/crowd_of_reactors_report_their_own_errors", TICKS, Environment.STRESS,
                MultiblockStressTests::crowd));
        tests.add(arena("stress/more_controllers_than_the_validation_queue_holds", TICKS, Environment.STRESS,
                MultiblockStressTests::controllerFlood));
        tests.add(arena("stress/controller_churn_leaves_nothing_registered", TICKS, Environment.STRESS,
                MultiblockStressTests::controllerChurn));
        for (int seed = 0; seed < 4; seed++) {
            long finalSeed = seed;
            tests.add(arena("stress/rapid_edits_" + seed, TICKS, Environment.STRESS,
                    helper -> rapidEdits(helper, finalSeed, 300)));
        }
        large(tests, "fission_reactor_26", level -> MultiblockLayouts.fission(26, 26, 26, pos ->
                block((pos.getX() + pos.getY() + pos.getZ()) % 2 == 0 ? "fission_reactor_solid_fuel_cell" : "graphite_block")));
        large(tests, "molten_salt_reactor_11", level -> MultiblockLayouts.moltenSalt(11, 11, 11));
        large(tests, "turbine_17", level -> MultiblockLayouts.turbine(17, 17, 17));
        large(tests, "heat_exchanger_15", level -> MultiblockLayouts.heatExchanger(15, 15, 15));
        large(tests, "linear_accelerator_100", level -> MultiblockLayouts.linearAccelerator(100));
        large(tests, "ring_accelerator_100", level -> MultiblockLayouts.ringAccelerator(100));

        tests.add(arena("destruction/explosion", TICKS, Environment.DESTRUCTION, MultiblockStressTests::explosion));
        tests.add(arena("destruction/piston_pushes_casing_inside", TICKS, Environment.DESTRUCTION, MultiblockStressTests::piston));
        tests.add(arena("destruction/uncooled_reactor_melts_down", TICKS, Environment.DESTRUCTION,
                MultiblockStressTests::meltdown));

        for (Machine machine : Machine.values()) {
            tests.add(arena("chunk_reload/" + machine.id(), TICKS, Environment.CHUNK_RELOAD,
                    helper -> chunkReload(helper, machine)));
        }
        tests.add(arena("chunk_reload/burning_reactor_keeps_its_fuel", TICKS, Environment.CHUNK_RELOAD,
                MultiblockStressTests::burningReactorReload));
        tests.add(arena("chunk_reload/far_end_out_of_range", TICKS, Environment.CHUNK_RELOAD,
                MultiblockStressTests::farEndDemoted));
        tests.add(arena("chunk_reload/far_end_unloaded", TICKS, Environment.LARGE_ACCELERATORS,
                MultiblockStressTests::farEndUnloaded));

        tests.add(arena("low_tps/edits_repairs_and_controller_replacement", 2000, Environment.LOW_TPS,
                MultiblockStressTests::lowTps));
        tests.add(arena("low_tps/rapid_edits", 2000, Environment.LOW_TPS, helper -> rapidEdits(helper, 99, 60)));
        tests.add(arena("low_tps/edits_during_validation_are_noticed_at_once", 4000, Environment.LOW_TPS,
                MultiblockStressTests::editsDuringValidation));
        tests.add(arena("low_tps/stall_longer_than_the_input_timeout", 2000, Environment.LOW_TPS,
                MultiblockStressTests::serverStall));

        tests.add(arena("data_reload/running_reactor_survives", TICKS, Environment.DATA_RELOAD,
                MultiblockStressTests::dataReload));
        return tests;
    }

    // ---- Load ----

    /** 64 reactors with narrow gaps: half of them get a hole, and only those may fail. */
    private static void crowd(GameTestHelper helper) {
        var layout = MultiblockLayouts.fission(5, 5, 5, pos -> block("fission_reactor_solid_fuel_cell"));
        List<MultiblockSite> sites = new ArrayList<>();
        for (int x = 0; x < 4; x++) {
            for (int y = 0; y < 4; y++) {
                for (int z = 0; z < 4; z++) {
                    sites.add(MultiblockSite.buildAt(helper, layout, helper.absolutePos(new BlockPos(x * 8, y * 8, z * 8))));
                }
            }
        }
        BlockPos hole = new BlockPos(4, 1, 1);
        helper.startSequence()
                .thenWaitUntil(() -> sites.forEach(MultiblockSite::assertFormed))
                .thenExecute(() -> {
                    for (int i = 0; i < sites.size(); i += 2) sites.get(i).set(hole, AIR);
                })
                .thenWaitUntil(() -> {
                    for (int i = 0; i < sites.size(); i++) {
                        if (i % 2 == 0) sites.get(i).assertInvalid(WRONG_OUTER, hole);
                        else sites.get(i).assertFormed();
                    }
                })
                .thenExecute(() -> {
                    for (int i = 0; i < sites.size(); i += 2) sites.get(i).restore(hole);
                })
                .thenWaitUntil(() -> sites.forEach(MultiblockSite::assertFormed))
                .thenSucceed();
    }

    /**
     * The worker queue takes 1,000 validations and refuses the rest, which must be retried. Checks are spread over 40
     * ticks by position, so these controllers are chosen to be all due in the same tick.
     */
    private static void controllerFlood(GameTestHelper helper) {
        var level = helper.getLevel();
        var region = new MultiblockLayout(new Vec3i(48, 48, 48), Map.of());
        var origin = remoteOrigin(helper);
        force(level, origin, region, true);
        List<BlockPos> controllers = BlockPos.betweenClosedStream(origin, origin.offset(47, 47, 47))
                .filter(pos -> Math.floorMod(pos.asLong(), 40) == 0).map(BlockPos::immutable).toList();
        helper.assertTrue(controllers.size() > 2000, "Only " + controllers.size() + " controllers share a tick");
        long[] started = new long[1];
        helper.startSequence()
                .thenExecute(() -> {
                    started[0] = System.nanoTime();
                    controllers.forEach(pos -> level.setBlockAndUpdate(pos, block("turbine_controller", Direction.NORTH)));
                })
                .thenWaitUntil(() -> {
                    long waiting = controllers.stream().map(pos -> MultiblockHandler.getInstance(level, pos))
                            .filter(instance -> instance == null || instance.lastResult == null).count();
                    helper.assertTrue(waiting == 0, waiting + " of " + controllers.size() + " controllers never validated");
                })
                .thenExecute(() -> {
                    logElapsed(controllers.size() + " lone controllers rejected", started[0]);
                    controllers.forEach(pos -> {
                        helper.assertFalse(MultiblockHandler.getInstance(level, pos).formed, "Lone controller formed");
                        level.setBlockAndUpdate(pos, AIR);
                    });
                    controllers.forEach(pos -> helper.assertTrue(MultiblockHandler.getInstance(level, pos) == null,
                            "Removed controller is still registered"));
                    force(level, origin, region, false);
                })
                .thenSucceed();
    }

    /** Swaps the controller at every point of the validation cycle. */
    private static void controllerChurn(GameTestHelper helper) {
        var site = MultiblockSite.build(helper, Machine.FISSION_REACTOR.layout(helper.getLevel()));
        List<BlockEntity> replaced = new ArrayList<>();
        helper.startSequence()
                .thenExecuteFor(200, () -> {
                    replaced.add(site.controller());
                    site.set(site.layout.controller(), AIR);
                    helper.assertTrue(MultiblockHandler.getInstance(site.level, site.controllerPos()) == null,
                            "Removed controller is still registered");
                    site.placeControllerByHand();
                })
                .thenWaitUntil(site::assertFormed)
                .thenExecuteFor(100, () -> {
                    site.assertFormed();
                    replaced.forEach(old -> helper.assertTrue(old.isRemoved() && old != site.controller(), "Old controller is back"));
                })
                .thenSucceed();
    }

    /** Random edits land before, during and after validations. Only the final state may decide the result. */
    private static void rapidEdits(GameTestHelper helper, long seed, int ticks) {
        var site = MultiblockSite.build(helper, Machine.FISSION_REACTOR.layout(helper.getLevel()));
        var random = RandomSource.create(seed);
        List<BlockPos> targets = List.of(new BlockPos(0, 2, 2), new BlockPos(4, 2, 2), new BlockPos(2, 4, 2),
                new BlockPos(2, 2, 2), new BlockPos(0, 1, 1), new BlockPos(1, 1, 1));
        BlockPos lastHole = targets.get(random.nextInt(2));
        Runnable shuffle = () -> {
            for (int edit = random.nextInt(4); edit > 0; edit--) {
                BlockPos pos = targets.get(random.nextInt(targets.size()));
                if (random.nextBoolean()) site.restore(pos);
                else site.set(pos, random.nextBoolean() ? AIR : Blocks.STONE.defaultBlockState());
            }
        };
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecuteFor(ticks, shuffle)
                .thenExecute(() -> targets.forEach(site::restore))
                .thenWaitUntil(site::assertFormed)
                .thenExecuteFor(ticks, shuffle)
                .thenExecute(() -> {
                    targets.forEach(site::restore);
                    site.set(lastHole, AIR);
                })
                .thenWaitUntil(() -> site.assertInvalid(WRONG_OUTER, lastHole))
                .thenExecuteFor(100, () -> site.check(!site.instance().formed, "A stale validation was published"))
                .thenExecute(() -> site.restore(lastHole))
                .thenWaitUntil(site::assertFormed)
                .thenSucceed();
    }

    /** Largest allowed size: forms, notices a hole in the far wall, and recovers. */
    private static void large(List<GameTestCase> tests, String name, Function<ServerLevel, MultiblockLayout> factory) {
        tests.add(arena("stress/maximum_size/" + name, TICKS, Environment.STRESS, helper -> {
            var layout = factory.apply(helper.getLevel());
            var origin = remoteOrigin(helper);
            force(helper.getLevel(), origin, layout, true);
            var site = MultiblockSite.buildAt(helper, layout, origin);
            long[] started = {System.nanoTime()};
            BlockPos hole = new BlockPos(layout.size()).offset(-1, -1, -1);
            helper.startSequence()
                    .thenWaitUntil(site::assertFormed)
                    .thenExecute(() -> {
                        logElapsed(name + " (" + layout.blocks().size() + " blocks) formed", started[0]);
                        site.set(hole, AIR);
                        started[0] = System.nanoTime();
                    })
                    .thenWaitUntil(() -> {
                        site.check(!site.instance().formed && !site.instance().dirty, "Hole not noticed");
                        site.check(site.at(hole).equals(site.instance().lastResult.errorPos()), "Wrong position");
                    })
                    .thenExecute(() -> {
                        logElapsed(name + " noticed a hole", started[0]);
                        site.restore(hole);
                    })
                    .thenWaitUntil(site::assertFormed)
                    .thenExecute(() -> force(site.level, origin, layout, false))
                    .thenSucceed();
        }));
    }

    private static void logElapsed(String what, long startedNanos) {
        LOGGER.info("[Stress] {} after {} ms", what, (System.nanoTime() - startedNanos) / 1_000_000);
    }

    // ---- Destruction ----

    private static void explosion(GameTestHelper helper) {
        var site = MultiblockSite.build(helper, MultiblockLayouts.turbine(9, 9, 9));
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    BlockPos center = site.at(4, 8, 4);
                    site.level.explode(null, center.getX() + 0.5, center.getY() + 1.5, center.getZ() + 0.5, 8,
                            Level.ExplosionInteraction.TNT);
                    helper.assertTrue(site.level.getBlockState(center).isAir(), "The explosion did not break the roof");
                })
                .thenWaitUntil(() -> site.check(!site.instance().formed && !site.instance().dirty,
                        "Formed after an explosion"))
                .thenExecute(() -> site.layout.blocks().keySet().stream().filter(pos -> !pos.equals(site.layout.controller()))
                        .forEach(site::restore))
                .thenExecute(site::placeControllerByHand)
                .thenWaitUntil(site::assertFormed)
                .thenSucceed();
    }

    /** Pistons move blocks without break or place events. */
    private static void piston(GameTestHelper helper) {
        var site = MultiblockSite.build(helper, MultiblockLayouts.hollowFission(5, 5, 5));
        BlockPos casing = new BlockPos(4, 2, 1);
        BlockPos piston = casing.east();
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    site.set(piston, Blocks.PISTON.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.WEST));
                    site.power(piston.east());
                })
                .thenWaitUntil(() -> site.assertInvalid(WRONG_OUTER, casing))
                .thenExecute(() -> {
                    site.set(piston.east(), AIR);
                    site.set(piston, AIR);
                    site.set(casing.west(), AIR);
                    site.restore(casing);
                })
                .thenWaitUntil(site::assertFormed)
                .thenSucceed();
    }

    private static void meltdown(GameTestHelper helper) {
        var site = MultiblockSite.build(helper,
                MultiblockLayouts.fission(5, 5, 5, pos -> block("fission_reactor_solid_fuel_cell")));
        BlockPos port = site.layout.ports().getFirst();
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> site.insertItem(port, "fuel_uranium_heu_235_ox", 1))
                .thenWaitUntil(() -> {
                    long corium = site.layout.find("fission_reactor_solid_fuel_cell").stream()
                            .filter(pos -> site.level.getFluidState(site.at(pos)).is(Corium.MOLTEN_CORIUM.get())).count();
                    helper.assertTrue(corium > 0, "No corium");
                    var instance = MultiblockHandler.getInstance(site.level, site.controllerPos());
                    helper.assertTrue(instance == null || !instance.formed, "Reactor is still formed after melting down");
                })
                .thenSucceed();
    }

    // ---- Chunk reloads ----

    /** An own area far from the test grid, so that unloading its chunks affects nothing else. */
    private static BlockPos remoteOrigin(GameTestHelper helper) {
        BlockPos base = helper.absolutePos(BlockPos.ZERO);
        int index = REMOTE_SITES.getAndIncrement();
        // Loaded chunks keep about 14 rings of neighbours from unloading. Odd offsets make most layouts cross a chunk border.
        return new BlockPos((base.getX() & ~15) + 2048 + 13, 80, (base.getZ() & ~15) + index * 512 + 11);
    }

    private static void forEachChunk(BlockPos origin, MultiblockLayout layout, BiConsumer<Integer, Integer> action) {
        BlockPos max = origin.offset(layout.size());
        for (int x = SectionPos.blockToSectionCoord(origin.getX()); x <= SectionPos.blockToSectionCoord(max.getX()); x++) {
            for (int z = SectionPos.blockToSectionCoord(origin.getZ()); z <= SectionPos.blockToSectionCoord(max.getZ()); z++) {
                action.accept(x, z);
            }
        }
    }

    private static void force(ServerLevel level, BlockPos origin, MultiblockLayout layout, boolean forced) {
        forEachChunk(origin, layout, (x, z) -> level.setChunkForced(x, z, forced));
    }

    /** An inaccessible chunk can still be revived with its block entities, so also wait for the controller's removal. */
    private static void assertUnloaded(GameTestHelper helper, BlockPos origin, MultiblockLayout layout,
                                       MultiblockControllerBE controller) {
        helper.assertTrue(controller.isRemoved(), "Controller is still loaded");
        forEachChunk(origin, layout, (x, z) -> helper.assertTrue(
                helper.getLevel().getChunkSource().getChunkNow(x, z) == null, "Chunk " + x + ", " + z + " is still loaded"));
    }

    private static void chunkReload(GameTestHelper helper, Machine machine) {
        var level = helper.getLevel();
        var layout = machine.layout(level);
        var origin = remoteOrigin(helper);
        force(level, origin, layout, true);
        var site = MultiblockSite.buildAt(helper, layout, origin);
        // Most fusion blocks on the lowest layer are optional magnets, so take a wall block there.
        BlockPos hole = (machine == Machine.FUSION_REACTOR ? layout.find("fusion_reactor_glass")
                : layout.find(state -> !(state.getBlock() instanceof MultiblockControllerBlock))).getFirst();
        var original = new MultiblockControllerBE[1];
        var sequence = helper.startSequence().thenWaitUntil(site::assertFormed);
        for (int cycle = 0; cycle < 2; cycle++) {
            sequence.thenExecute(() -> {
                        original[0] = site.controller();
                        force(level, origin, layout, false);
                    })
                    .thenWaitUntil(() -> assertUnloaded(helper, origin, layout, original[0]))
                    .thenIdle(20)
                    .thenExecute(() -> {
                        assertUnloaded(helper, origin, layout, original[0]);
                        force(level, origin, layout, true);
                    })
                    .thenWaitUntil(() -> {
                        site.assertFormed();
                        helper.assertTrue(site.controller() != original[0], "Controller was not reloaded");
                    });
        }
        // A reloaded machine must still watch its blocks.
        sequence.thenExecute(() -> site.set(hole, AIR))
                .thenWaitUntil(() -> site.check(!site.instance().formed && !site.instance().dirty, "Hole not noticed after reload"))
                .thenExecute(() -> site.restore(hole))
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> force(level, origin, layout, false))
                .thenSucceed();
    }

    private static void burningReactorReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var layout = Machine.FISSION_REACTOR.layout(level);
        var origin = remoteOrigin(helper);
        force(level, origin, layout, true);
        var site = MultiblockSite.buildAt(helper, layout, origin);
        BlockPos port = layout.ports().getFirst();
        long[] energy = new long[1];
        double[] burnt = new double[1];
        var original = new MultiblockControllerBE[1];
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> site.insertItem(port, "fuel_uranium_leu_235_ox", 1))
                .thenWaitUntil(() -> site.check(site.fissionProgress() > 100, "Reactor does not burn"))
                .thenExecute(() -> {
                    energy[0] = site.controller().energyStorage.getEnergyStoredL();
                    burnt[0] = site.fissionProgress();
                    original[0] = site.controller();
                    force(level, origin, layout, false);
                })
                .thenWaitUntil(() -> assertUnloaded(helper, origin, layout, original[0]))
                .thenExecute(() -> force(level, origin, layout, true))
                .thenWaitUntil(site::assertFormed)
                .thenExecuteFor(100, () -> {
                    // A restarted burn would overtake the old progress soon, so compare from the first tick on.
                    double now = site.fissionProgress();
                    site.check(now >= burnt[0], "Burn progress went back from " + burnt[0] + " to " + now);
                    burnt[0] = now;
                    helper.assertValueEqual(site.itemAmount(port, "fuel_uranium_leu_235_ox"), 0L, "refunded fuel");
                    site.check(site.controller().energyStorage.getEnergyStoredL() >= energy[0], "Stored energy was lost");
                })
                .thenExecute(() -> site.check(site.controller(FissionReactorControllerBE.class).energyPerTick > 0,
                        "Burn did not resume"))
                .thenExecute(() -> force(level, origin, layout, false))
                .thenSucceed();
    }

    /**
     * The controller keeps running while the other end of its accelerator goes out of range. Chunks this close are only
     * demoted, without an unload event, and the running machine keeps the chunk of its output port alive.
     */
    private static void farEndDemoted(GameTestHelper helper) {
        partialReload(helper, 96, (site, farPort) -> {
            var result = site.instance().lastResult;
            site.check(result == null || result.valid(), "Blocks out of range were reported as a mistake");
        });
    }

    /** 50 chunks long, so that the chunks between both ends really unload. The accelerator has to pause without an error. */
    private static void farEndUnloaded(GameTestHelper helper) {
        partialReload(helper, 800, (site, farPort) -> {
            site.check(!site.controller().formed, "Operates with most of its blocks unloaded");
            var result = site.instance().lastResult;
            site.check(result == null || result.valid(), "Unloaded blocks were reported as a mistake");
            helper.assertFalse(site.level.hasChunkAt(site.at(farPort)), "Validation loaded the far end by itself");
        });
    }

    private static void partialReload(GameTestHelper helper, int length, BiConsumer<MultiblockSite, BlockPos> whileAway) {
        var level = helper.getLevel();
        var layout = MultiblockLayouts.linearAccelerator(length);
        var origin = remoteOrigin(helper);
        force(level, origin, layout, true);
        var site = new MultiblockSite[1];
        BlockPos farPort = new BlockPos(length - 1, 2, 2);
        int nearChunk = SectionPos.blockToSectionCoord(origin.getX());
        var controller = new MultiblockControllerBE[1];
        var sequence = helper.startSequence()
                .thenExecute(() -> site[0] = MultiblockSite.buildAt(helper, layout, origin))
                .thenWaitUntil(() -> site[0].assertFormed());
        for (int cycle = 0; cycle < 3; cycle++) {
            sequence.thenExecute(() -> {
                        controller[0] = site[0].controller();
                        forEachChunk(origin, layout, (x, z) -> level.setChunkForced(x, z, x == nearChunk));
                    })
                    .thenIdle(100)
                    .thenWaitUntil(() -> whileAway.accept(site[0], farPort))
                    .thenExecuteFor(200, () -> whileAway.accept(site[0], farPort))
                    .thenExecute(() -> force(level, origin, layout, true))
                    .thenWaitUntil(() -> {
                        site[0].assertFormed();
                        helper.assertTrue(site[0].controller() == controller[0], "Controller was reloaded as well");
                    });
        }
        sequence.thenExecute(() -> site[0].set(farPort, AIR))
                .thenWaitUntil(() -> site[0].check(!site[0].instance().formed && !site[0].instance().dirty,
                        "Lost far port not noticed"))
                .thenExecute(() -> site[0].restore(farPort))
                .thenWaitUntil(() -> site[0].assertFormed())
                .thenExecute(() -> force(level, origin, layout, false))
                .thenSucceed();
    }

    // ---- Lag ----

    private static void lowTps(GameTestHelper helper) {
        var site = MultiblockSite.build(helper, Machine.FISSION_REACTOR.layout(helper.getLevel()));
        BlockPos wall = new BlockPos(0, 2, 2);
        BlockPos inside = new BlockPos(2, 2, 2);
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> site.set(wall, AIR))
                .thenWaitUntil(() -> site.assertInvalid(WRONG_OUTER, wall))
                .thenExecute(() -> site.restore(wall))
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> site.set(inside, Blocks.STONE.defaultBlockState()))
                .thenWaitUntil(() -> site.assertInvalid("multiblock.validation.wrong_inner", inside))
                .thenExecute(() -> {
                    site.restore(inside);
                    site.set(site.layout.controller(), AIR);
                    site.placeControllerByHand();
                })
                .thenWaitUntil(site::assertFormed)
                .thenExecuteFor(40, site::assertFormed)
                .thenSucceed();
    }

    /**
     * Slow ticks make validation timing predictable: a check started in one tick is published in the next. Edits in
     * between must discard its result. A stale "valid" would otherwise survive until the 200-tick integrity check.
     */
    private static void editsDuringValidation(GameTestHelper helper) {
        var site = MultiblockSite.build(helper, Machine.FISSION_REACTOR.layout(helper.getLevel()));
        BlockPos wall = new BlockPos(0, 2, 2);
        BlockPos other = new BlockPos(4, 2, 2);
        long[] edited = new long[1];
        var sequence = helper.startSequence();
        for (int delay = 1; delay <= 4; delay++) {
            sequence.thenWaitUntil(site::assertFormed)
                    .thenIdle(10)
                    .thenExecute(() -> site.set(other, block("fission_reactor_casing")))
                    .thenExecuteAfter(delay, () -> {
                        site.set(wall, AIR);
                        edited[0] = helper.getTick();
                    })
                    .thenWaitUntil(() -> site.assertInvalid(WRONG_OUTER, wall))
                    .thenExecute(() -> {
                        long ticks = helper.getTick() - edited[0];
                        site.check(ticks <= 10, "Hole noticed only after " + ticks + " ticks");
                        site.restore(other);
                    })
                    .thenExecuteAfter(delay, () -> {
                        site.restore(wall);
                        edited[0] = helper.getTick();
                    })
                    .thenWaitUntil(site::assertFormed)
                    .thenExecute(() -> {
                        long ticks = helper.getTick() - edited[0];
                        site.check(ticks <= 50, "Repair noticed only after " + ticks + " ticks");
                    });
        }
        sequence.thenSucceed();
    }

    /** Workers give up on world data after 5 seconds. That must delay the result, not decide it. */
    private static void serverStall(GameTestHelper helper) {
        var site = MultiblockSite.build(helper, Machine.FISSION_REACTOR.layout(helper.getLevel()));
        BlockPos wall = new BlockPos(0, 2, 2);
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    site.set(wall, AIR);
                    site.restore(wall);
                    ServerLag.stallOnce(6000);
                })
                .thenExecuteFor(60, () -> site.check(site.instance().lastResult.valid(), "A timeout was reported as a mistake"))
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    site.set(wall, AIR);
                    ServerLag.stallOnce(6000);
                })
                .thenWaitUntil(() -> site.assertInvalid(WRONG_OUTER, wall))
                .thenSucceed();
    }

    // ---- Datapack reload ----

    private static void dataReload(GameTestHelper helper) {
        var site = MultiblockSite.build(helper, Machine.FISSION_REACTOR.layout(helper.getLevel()));
        BlockPos port = site.layout.ports().getFirst();
        BlockPos wall = new BlockPos(0, 2, 2);
        List<CompletableFuture<Void>> reload = new ArrayList<>();
        double[] burnt = new double[1];
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> site.insertItem(port, "fuel_uranium_leu_235_ox", 2))
                .thenWaitUntil(() -> site.check(site.fissionProgress() > 100, "Reactor does not burn"))
                .thenExecute(() -> {
                    burnt[0] = site.fissionProgress();
                    helper.onEachTick(() -> {
                        double now = site.fissionProgress();
                        site.check(now >= burnt[0], "Burn progress went back from " + burnt[0] + " to " + now);
                        burnt[0] = now;
                    });
                    var server = site.level.getServer();
                    reload.add(server.reloadResources(server.getPackRepository().getSelectedIds()));
                })
                .thenWaitUntil(() -> helper.assertTrue(reload.getFirst().isDone(), "Still reloading"))
                .thenExecute(() -> helper.assertFalse(reload.getFirst().isCompletedExceptionally(), "Reload failed"))
                .thenExecuteFor(100, () -> {
                    site.assertFormed();
                    site.check(site.controller(FissionReactorControllerBE.class).energyPerTick > 0, "Reaction stopped");
                })
                .thenExecute(() -> {
                    helper.assertValueEqual(site.itemAmount(port, "fuel_uranium_leu_235_ox"), 1L, "fuel left");
                    // Block tags are replaced by the reload and decide what counts as casing.
                    site.set(wall, AIR);
                })
                .thenWaitUntil(() -> site.assertInvalid(WRONG_OUTER, wall))
                .thenExecute(() -> site.restore(wall))
                .thenWaitUntil(site::assertFormed)
                .thenSucceed();
    }
}
