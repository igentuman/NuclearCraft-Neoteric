package igentuman.nc.gametest.multiblock;

import igentuman.nc.block.MultiblockControllerBlock;
import igentuman.nc.block.MultiblockPartBlock;
import igentuman.nc.block_entity.MultiblockControllerBE;
import igentuman.nc.gametest.GameTestCase;
import igentuman.nc.gametest.GameTestCase.Environment;
import igentuman.nc.gametest.multiblock.MultiblockLayouts.Machine;
import igentuman.nc.multiblock.MultiblockHandler;
import igentuman.nc.multiblock.MultiblockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static igentuman.nc.gametest.GameTestCase.arena;

/** Every multiblock assembles, links its ports, survives serialization and comes apart cleanly. */
public final class MultiblockFormationTests {

    private static final int FORM_TICKS = 2000;

    private MultiblockFormationTests() {}

    public static List<GameTestCase> tests() {
        List<GameTestCase> tests = new ArrayList<>();
        tests.add(arena("multiblock/every_registered_machine_is_covered", 20, Environment.MULTIBLOCK,
                MultiblockFormationTests::everyRegisteredMachineIsCovered));
        for (Machine machine : Machine.values()) {
            String prefix = "multiblock/" + machine.id() + "/";
            for (Rotation rotation : Rotation.values()) {
                tests.add(arena(prefix + "forms_" + rotation.getSerializedName(), FORM_TICKS, Environment.MULTIBLOCK,
                        helper -> forms(helper, machine, rotation)));
            }
            tests.add(arena(prefix + "controller_replacement", FORM_TICKS, Environment.MULTIBLOCK,
                    helper -> controllerReplacement(helper, machine)));
            // Breaking a fusion core cell takes the whole core with it, see the operation tests.
            if (machine != Machine.FUSION_REACTOR) {
                tests.add(arena(prefix + "port_replacement", FORM_TICKS, Environment.MULTIBLOCK,
                        helper -> portReplacement(helper, machine)));
            }
        }
        tests.add(arena("multiblock/turbine/large_template_forms", FORM_TICKS, Environment.MULTIBLOCK, helper -> {
            var site = MultiblockSite.build(helper, MultiblockLayout.template(helper.getLevel(),
                    "mbtool_structures/steam_turbine/large_steam_turbine.nbt"));
            helper.succeedWhen(site::assertFormed);
        }));
        tests.add(arena("multiblock/size_limits/minimum", FORM_TICKS, Environment.MULTIBLOCK,
                MultiblockFormationTests::minimumSizes));
        return tests;
    }

    /** Fails when a machine or a shipped template is added without a test layout. */
    private static void everyRegisteredMachineIsCovered(GameTestHelper helper) {
        var covered = Arrays.stream(Machine.values()).map(Machine::id).collect(Collectors.toCollection(TreeSet::new));
        helper.assertValueEqual(new TreeSet<>(MultiblockRegistry.ENTRIES.keySet()), covered, "multiblocks with a test layout");

        var resources = helper.getLevel().getServer().getResourceManager();
        for (String directory : List.of("structures", "mbtool_structures")) {
            var templates = resources.listResources(directory, id -> id.getNamespace().equals("nuclearcraft"));
            helper.assertFalse(templates.isEmpty(), "No templates in " + directory);
            for (var id : templates.keySet()) {
                var layout = MultiblockLayout.template(helper.getLevel(), id.getPath());
                var entry = MultiblockRegistry.getByController(
                        ((MultiblockControllerBlock) layout.state(layout.controller()).getBlock()).getMultiblockName());
                helper.assertTrue(entry != null, id + " has no known controller");
                boolean tested = id.getPath().endsWith("large_steam_turbine.nbt")
                        || Machine.valueOf(entry.name().toUpperCase(Locale.ROOT)).layout(helper.getLevel()).blocks()
                        .equals(layout.blocks());
                helper.assertTrue(tested, id + " differs from the layout under test");
            }
        }
        helper.succeed();
    }

    private static void forms(GameTestHelper helper, Machine machine, Rotation rotation) {
        var site = MultiblockSite.build(helper, machine.layout(helper.getLevel()).rotated(rotation));
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecuteFor(60, site::assertFormed)
                .thenExecute(() -> {
                    helper.assertValueEqual(site.instance().entry.name(), machine.id(), "multiblock type");
                    BlockPos center = new BlockPos(site.layout.size()).offset(-1, -1, -1);
                    helper.assertValueEqual(MultiblockHandler.getControllerForPos(site.level,
                            site.at(center.getX() / 2, center.getY() / 2, center.getZ() / 2)), site.controllerPos(),
                            "owner of the center block");
                    assertRoundTrip(site);
                })
                .thenSucceed();
    }

    /** Saving, loading and saving again must not change a formed controller. */
    private static void assertRoundTrip(MultiblockSite site) {
        var registries = site.level.registryAccess();
        var controller = site.controller();
        var saved = controller.saveWithFullMetadata(registries);
        site.check(saved.getCompoundOrEmpty("cache").getLongArray("ports").orElse(new long[0]).length
                == site.layout.ports().size(), "Saved controller lost its ports");
        var loaded = BlockEntity.loadStatic(controller.getBlockPos(), controller.getBlockState(), saved, registries);
        site.check(loaded instanceof MultiblockControllerBE, "Controller did not deserialize");
        var again = loaded.saveWithFullMetadata(registries);
        // The multiblock cache and runtime live in the registered instance, which a detached controller does not have.
        for (String key : List.of("cache", "runtime")) {
            saved.remove(key);
            again.remove(key);
        }
        site.helper.assertValueEqual(again, saved, "controller data after a save and load");
    }

    private static void controllerReplacement(GameTestHelper helper, Machine machine) {
        var site = MultiblockSite.build(helper, machine.layout(helper.getLevel()));
        var originalInstance = new MultiblockHandler.MultiblockInstance[1];
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    originalInstance[0] = site.instance();
                    site.set(site.layout.controller(), MultiblockLayout.AIR);
                    helper.assertTrue(MultiblockHandler.getInstance(site.level, site.controllerPos()) == null,
                            "Removed controller is still registered");
                    helper.assertTrue(MultiblockHandler.getControllerForPos(site.level, site.controllerPos().above()) == null,
                            "Removed controller still owns blocks");
                    assertPortsReleased(site);
                })
                .thenIdle(50)
                .thenExecute(site::placeControllerByHand)
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> helper.assertTrue(site.instance() != originalInstance[0], "Old instance was reused"))
                .thenSucceed();
    }

    private static void assertPortsReleased(MultiblockSite site) {
        for (BlockPos pos : site.layout.ports()) {
            if (!(site.level.getBlockState(site.at(pos)).getBlock() instanceof MultiblockPartBlock)) continue;
            site.helper.assertTrue(site.port(pos).getControllerPos() == null, "Port " + pos + " kept its controller");
        }
    }

    /** Replacing a port must link the new block entity, not the removed one. */
    private static void portReplacement(GameTestHelper helper, Machine machine) {
        var site = MultiblockSite.build(helper, machine.layout(helper.getLevel()));
        BlockPos port = site.layout.ports().getFirst();
        var original = new BlockEntity[1];
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    original[0] = site.port(port);
                    site.set(port, MultiblockLayout.AIR);
                })
                .thenWaitUntil(() -> site.check(!site.instance().formed && !site.instance().dirty, "Missing port ignored"))
                .thenExecute(() -> site.restore(port))
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> helper.assertTrue(site.port(port) != original[0] && original[0].isRemoved(),
                        "Port block entity was not replaced"))
                .thenSucceed();
    }

    /** The smallest legal version of each configurable machine; one block less is covered by the negative tests. */
    private static void minimumSizes(GameTestHelper helper) {
        List<MultiblockLayout> layouts = List.of(
                MultiblockLayouts.hollowFission(3, 3, 3),
                MultiblockLayouts.moltenSalt(5, 5, 5),
                MultiblockLayouts.turbine(5, 5, 5),
                MultiblockLayouts.linearAccelerator(6),
                MultiblockLayouts.ringAccelerator(11));
        List<MultiblockSite> sites = new ArrayList<>();
        int[][] corners = {{0, 0, 0}, {8, 0, 0}, {16, 0, 0}, {0, 0, 10}, {10, 0, 10}};
        for (int i = 0; i < layouts.size(); i++) {
            sites.add(MultiblockSite.buildAt(helper, layouts.get(i),
                    helper.absolutePos(new BlockPos(corners[i][0], corners[i][1], corners[i][2]))));
        }
        helper.succeedWhen(() -> sites.forEach(MultiblockSite::assertFormed));
    }
}
