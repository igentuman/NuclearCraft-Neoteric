package igentuman.nc.gametest.multiblock;

import igentuman.nc.block.MultiblockControllerBlock;
import igentuman.nc.block.accelerator.BeamPortMode;
import igentuman.nc.block.fission.HeatSinkBlock;
import igentuman.nc.block.kugelblitz.EXPLBlock;
import igentuman.nc.block.turbine.TurbineCoilBlock;
import igentuman.nc.block_entity.accelerator.BeamDiverterControllerBE;
import igentuman.nc.block_entity.accelerator.LinearAcceleratorControllerBE;
import igentuman.nc.block_entity.accelerator.RingAcceleratorControllerBE;
import igentuman.nc.block_entity.fission.FissionPortBE;
import igentuman.nc.block_entity.fission.FissionReactorControllerBE;
import igentuman.nc.block_entity.fission.MsrControllerBE;
import igentuman.nc.block_entity.fusion.FusionReactorControllerBE;
import igentuman.nc.block_entity.heat_exchanger.HeatExchangerControllerBE;
import igentuman.nc.block_entity.kugelblitz.BlackHoleBE;
import igentuman.nc.block_entity.kugelblitz.ChamberTerminalBE;
import igentuman.nc.block_entity.kugelblitz.EXPLBE;
import igentuman.nc.block_entity.particle.CreativeParticleSourceBE;
import igentuman.nc.block_entity.particle.ParticleChamberControllerBE;
import igentuman.nc.block_entity.storage.BatteryBE;
import igentuman.nc.block_entity.turbine.TurbineControllerBE;
import igentuman.nc.config.Multiblocks;
import igentuman.nc.gametest.GameTestCase;
import igentuman.nc.gametest.GameTestCase.Environment;
import igentuman.nc.gametest.multiblock.MultiblockLayouts.Machine;
import igentuman.nc.multiblock.StructureRole;
import igentuman.nc.multiblock.fission.FissionReactorCache;
import igentuman.nc.multiblock.particle_chamber.ParticleChamberCache;
import igentuman.nc.setup.Registers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.neoforged.neoforge.capabilities.Capabilities;

import static igentuman.nc.NuclearCraft.rl;
import static igentuman.nc.gametest.GameTestCase.arena;
import static igentuman.nc.gametest.multiblock.MultiblockLayout.AIR;
import static igentuman.nc.gametest.multiblock.MultiblockLayout.block;

/** Each formed machine does its job when supplied through its ports, and stays idle when something is missing. */
public final class MultiblockOperationTests {

    private static final int TICKS = 6000;
    /** How long an unsupplied machine is watched before it counts as idle. */
    private static final int IDLE_TICKS = 100;

    private MultiblockOperationTests() {}

    public static List<GameTestCase> tests() {
        List<GameTestCase> tests = new ArrayList<>();
        add(tests, Machine.FISSION_REACTOR, "burns_fuel_and_charges_battery", MultiblockOperationTests::fissionBurnsFuel);
        add(tests, Machine.FISSION_REACTOR, "produces_depleted_fuel", MultiblockOperationTests::fissionDepletesFuel);
        add(tests, Machine.FISSION_REACTOR, "boils_water_in_steam_mode", MultiblockOperationTests::fissionBoilsWater);
        add(tests, Machine.FISSION_REACTOR, "idles_without_fuel_cells", MultiblockOperationTests::fissionWithoutCells);
        add(tests, Machine.FISSION_REACTOR, "redstone_switch_stops_reaction", MultiblockOperationTests::fissionSwitch);
        add(tests, Machine.FISSION_REACTOR, "broken_wall_stops_reaction", MultiblockOperationTests::fissionBrokenWall);
        add(tests, Machine.MOLTEN_SALT_REACTOR, "reaches_criticality", MultiblockOperationTests::moltenSaltReactor);
        add(tests, Machine.MOLTEN_SALT_REACTOR, "rejects_wrong_supplies", MultiblockOperationTests::moltenSaltWrongSupplies);
        add(tests, Machine.TURBINE, "turns_steam_into_energy", MultiblockOperationTests::turbine);
        add(tests, Machine.TURBINE, "ignores_water", MultiblockOperationTests::turbineWithWater);
        add(tests, Machine.HEAT_EXCHANGER, "moves_heat_between_loops", MultiblockOperationTests::heatExchanger);
        add(tests, Machine.HEAT_EXCHANGER, "needs_redstone_and_energy", MultiblockOperationTests::heatExchangerUnpowered);
        add(tests, Machine.FUSION_REACTOR, "ignites", MultiblockOperationTests::fusionReactor);
        add(tests, Machine.FUSION_REACTOR, "idles_without_redstone", MultiblockOperationTests::fusionWithoutSignal);
        add(tests, Machine.FUSION_REACTOR, "breaking_a_core_cell_removes_the_core", MultiblockOperationTests::fusionCoreCell);
        add(tests, Machine.LINEAR_ACCELERATOR, "feeds_target_chamber", MultiblockOperationTests::linearAccelerator);
        add(tests, Machine.LINEAR_ACCELERATOR, "idles_without_signal_or_energy", MultiblockOperationTests::linearIdle);
        add(tests, Machine.RING_ACCELERATOR, "accelerates_protons", MultiblockOperationTests::ringAccelerator);
        add(tests, Machine.RING_ACCELERATOR, "rejects_slow_and_neutral_particles", MultiblockOperationTests::ringRejects);
        add(tests, Machine.BEAM_DIVERTER, "routes_to_every_output", MultiblockOperationTests::beamDiverter);
        add(tests, Machine.BEAM_DIVERTER, "cannot_turn_neutrons", MultiblockOperationTests::beamDiverterNeutral);
        add(tests, Machine.TARGET_CHAMBER, "irradiates_target", MultiblockOperationTests::targetChamber);
        add(tests, Machine.TARGET_CHAMBER, "idles_without_energy_or_match", MultiblockOperationTests::targetChamberIdle);
        add(tests, Machine.DECAY_CHAMBER, "decays_neutrons", MultiblockOperationTests::decayChamber);
        add(tests, Machine.COLLISION_CHAMBER, "collides_two_beams", MultiblockOperationTests::collisionChamber);
        add(tests, Machine.COLLISION_CHAMBER, "needs_both_beams", MultiblockOperationTests::collisionSingleBeam);
        for (Machine machine : List.of(Machine.TARGET_CHAMBER, Machine.DECAY_CHAMBER, Machine.COLLISION_CHAMBER)) {
            add(tests, machine, "shipped_design_fits_energy_buffer", helper -> chamberEnergyBudget(helper, machine));
        }
        add(tests, Machine.KUGELBLITZ_CHAMBER, "six_lasers_create_black_hole", helper -> kugelblitz(helper, 6));
        add(tests, Machine.KUGELBLITZ_CHAMBER, "five_lasers_do_not", helper -> kugelblitz(helper, 5));
        return tests;
    }

    private static void add(List<GameTestCase> tests, Machine machine, String name, Consumer<GameTestHelper> run) {
        tests.add(arena("multiblock/" + machine.id() + "/operation/" + name, TICKS, Environment.MULTIBLOCK, run));
    }

    private static MultiblockSite build(GameTestHelper helper, Machine machine) {
        return MultiblockSite.build(helper, machine.layout(helper.getLevel()));
    }

    private static void assertPowered(MultiblockSite site, boolean powered) {
        site.check(site.controller().getBlockState().getValue(MultiblockControllerBlock.POWERED) == powered,
                "Controller should be " + (powered ? "running" : "idle"));
    }

    // ---- Fission ----

    private static void fissionBurnsFuel(GameTestHelper helper) {
        var site = build(helper, Machine.FISSION_REACTOR);
        BlockPos port = site.layout.ports().getFirst();
        site.set(port.west(), block("basic_lithium_ion_battery"));
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    var cache = site.cache(FissionReactorCache.class);
                    helper.assertValueEqual(cache.fuelCellCount,
                            site.layout.find("fission_reactor_solid_fuel_cell").size(), "fuel cells");
                    helper.assertValueEqual(cache.heatSinkCount, site.layout.find(
                            state -> state.getBlock() instanceof HeatSinkBlock).size(),
                            "active heat sinks in the shipped design");
                    helper.assertValueEqual(site.insertItem(port, "fuel_uranium_leu_235_ox", 2), 2, "fuel accepted by the port");
                })
                .thenWaitUntil(() -> {
                    var reactor = site.controller(FissionReactorControllerBE.class);
                    site.check(reactor.energyPerTick > 0 && reactor.reactivity == 100, "Reactor did not reach full output");
                    site.check(battery(site, port.west()).energyStorage.getAmountAsLong() > 0,
                            "Reactor did not charge the battery at its port");
                    helper.assertValueEqual(site.itemAmount(port, "fuel_uranium_leu_235_ox"), 1L, "fuel left in the slot");
                    assertPowered(site, true);
                })
                .thenExecuteFor(200, () -> {
                    var heat = site.controller().heatBuffer();
                    site.check(heat.currentHeat < heat.capacity / 2, "Shipped design overheats on LEU-235");
                })
                .thenExecute(site::assertFormed)
                .thenSucceed();
    }

    private static BatteryBE battery(MultiblockSite site, BlockPos pos) {
        var entity = site.level.getBlockEntity(site.at(pos));
        site.check(entity instanceof BatteryBE, "Missing battery");
        return (BatteryBE) entity;
    }

    private static void fissionDepletesFuel(GameTestHelper helper) {
        var site = build(helper, Machine.FISSION_REACTOR);
        BlockPos port = site.layout.ports().getFirst();
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> site.insertItem(port, "fuel_uranium_leu_235_ox", 1))
                .thenWaitUntil(() -> assertPowered(site, true))
                .thenExecute(() -> {
                    // Skip most of the burn: only its end is interesting here.
                    var registries = site.level.registryAccess();
                    CompoundTag runtime = new CompoundTag();
                    site.instance().logic.saveRuntime(runtime, registries);
                    runtime.putDouble("ticksProcessed", 4300);
                    site.instance().logic.loadRuntime(runtime, registries);
                    helper.assertValueEqual(site.itemAmount(port, "depleted_fuel_uranium_leu_235_ox"), 0L, "early output");
                })
                .thenWaitUntil(() -> {
                    helper.assertValueEqual(site.itemAmount(port, "depleted_fuel_uranium_leu_235_ox"), 1L, "depleted fuel");
                    assertPowered(site, false);
                })
                .thenExecute(() -> {
                    try (var transaction = Transaction.openRoot()) {
                        var depleted = site.items(port).getResource(1);
                        helper.assertValueEqual(site.items(port).extract(depleted, 1, transaction), 1,
                                "depleted fuel extracted through the port");
                    }
                })
                .thenSucceed();
    }

    private static void fissionBoilsWater(GameTestHelper helper) {
        var site = build(helper, Machine.FISSION_REACTOR);
        BlockPos port = site.layout.ports().getFirst();
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    site.controller(FissionReactorControllerBE.class).requestToggleMode();
                    site.insertItem(port, "fuel_uranium_leu_235_ox", 1);
                })
                .thenWaitUntil(() -> site.check(site.controller(FissionReactorControllerBE.class).isSteamMode(),
                        "Steam mode did not switch on"))
                .thenExecute(() -> helper.assertValueEqual(site.insertFluid(port, "water", 100_000), 100_000, "water accepted"))
                .thenWaitUntil(() -> {
                    long steam = site.fluidAmount(port, "steam");
                    site.check(steam > 0, "No steam");
                    helper.assertValueEqual(site.fluidAmount(port, "water") + steam, 100_000L, "water plus steam");
                    helper.assertValueEqual(site.controller(FissionReactorControllerBE.class).energyPerTick, 0,
                            "energy output in steam mode");
                })
                .thenSucceed();
    }

    private static void fissionWithoutCells(GameTestHelper helper) {
        var site = MultiblockSite.build(helper, MultiblockLayouts.hollowFission(5, 5, 5));
        BlockPos port = site.layout.ports().getFirst();
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> site.insertItem(port, "fuel_uranium_leu_235_ox", 1))
                .thenExecuteFor(IDLE_TICKS, () -> {
                    assertPowered(site, false);
                    helper.assertValueEqual(site.itemAmount(port, "fuel_uranium_leu_235_ox"), 1L, "unused fuel");
                    helper.assertValueEqual(site.controller().energyStorage.getEnergyStoredL(), 0L, "energy without cells");
                })
                .thenSucceed();
    }

    private static void fissionSwitch(GameTestHelper helper) {
        var site = build(helper, Machine.FISSION_REACTOR);
        BlockPos port = site.layout.ports().getFirst();
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> site.insertItem(port, "fuel_uranium_leu_235_ox", 1))
                .thenWaitUntil(() -> assertPowered(site, true))
                .thenExecute(() -> {
                    var fissionPort = (FissionPortBE) site.port(port);
                    while (fissionPort.getRedstoneMode() != FissionPortBE.MODE_SWITCH) fissionPort.cycleRedstoneMode();
                })
                .thenWaitUntil(() -> assertPowered(site, false))
                .thenExecuteFor(IDLE_TICKS, () -> helper.assertValueEqual(
                        site.controller(FissionReactorControllerBE.class).energyPerTick, 0, "output while switched off"))
                .thenExecute(() -> site.power(port.west()))
                .thenWaitUntil(() -> assertPowered(site, true))
                .thenExecute(() -> helper.assertValueEqual(site.itemAmount(port, "fuel_uranium_leu_235_ox"), 0L,
                        "fuel in the slot after resuming the same burn"))
                .thenSucceed();
    }

    /** A breach pauses the burn without losing or refunding the fuel. */
    private static void fissionBrokenWall(GameTestHelper helper) {
        var site = build(helper, Machine.FISSION_REACTOR);
        BlockPos port = site.layout.ports().getFirst();
        BlockPos wall = new BlockPos(0, 2, 2);
        double[] burnt = new double[1];
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> site.insertItem(port, "fuel_uranium_leu_235_ox", 1))
                .thenWaitUntil(() -> site.check(site.fissionProgress() > 100, "Reactor does not burn"))
                .thenExecute(() -> {
                    burnt[0] = site.fissionProgress();
                    site.set(wall, AIR);
                })
                .thenWaitUntil(() -> site.assertInvalid("multiblock.validation.wrong_outer", wall))
                .thenExecuteFor(IDLE_TICKS, () -> {
                    assertPowered(site, false);
                    helper.assertValueEqual(site.controller(FissionReactorControllerBE.class).energyPerTick, 0,
                            "output of a breached reactor");
                    helper.assertTrue(site.level.getCapability(
                            Capabilities.Energy.BLOCK, site.at(port), Direction.UP) == null,
                            "Port of a breached reactor still exposes energy");
                })
                .thenExecute(() -> site.restore(wall))
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> site.check(site.fissionProgress() >= burnt[0], "Breach reset the burn"))
                .thenWaitUntil(() -> assertPowered(site, true))
                .thenExecute(() -> helper.assertValueEqual(site.itemAmount(port, "fuel_uranium_leu_235_ox"), 0L,
                        "fuel in the slot after resuming the same burn"))
                .thenSucceed();
    }

    // ---- Molten salt reactor ----

    /** Cooled salt is returned as fast as the reactor heats it, like a heat exchanger loop does. */
    private static void moltenSaltReactor(GameTestHelper helper) {
        var site = build(helper, Machine.MOLTEN_SALT_REACTOR);
        BlockPos port = site.layout.ports().getFirst();
        long[] cycled = new long[1];
        Runnable coolSalt = () -> {
            int hot = (int) site.fluidAmount(port, "flibe_hot_molten_salt");
            if (hot == 0) return;
            int extracted = site.extractFluid(port, "flibe_hot_molten_salt", hot);
            cycled[0] += extracted;
            helper.assertValueEqual(site.insertFluid(port, "flibe_molten_salt", extracted), extracted, "returned salt");
        };
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenWaitUntil(() -> site.check(site.controller(MsrControllerBE.class).fuelCellsCount == 125, "Cells not counted"))
                .thenExecute(() -> {
                    helper.assertValueEqual(site.insertFluid(port, "flibe_molten_salt", 60_000), 60_000, "salt accepted");
                    helper.assertValueEqual(site.insertItem(port, "fuel_uranium_heu_235_tr", 10), 10, "pebbles accepted");
                })
                .thenExecuteFor(300, coolSalt)
                .thenExecute(() -> {
                    var reactor = site.controller(MsrControllerBE.class);
                    site.check(reactor.isCritical && cycled[0] > 0, "Not critical: reactivity " + reactor.reactivitySync
                            + ", pebbles " + reactor.pebbleCountSync + ", hot salt " + cycled[0]);
                    site.check(reactor.temperatureSync < MsrControllerBE.MAX_TEMPERATURE, "Overheats at " + reactor.temperatureSync
                            + " K: reactivity " + reactor.reactivitySync + " %, " + cycled[0] / 300 + " mB of salt heated per tick");
                    helper.assertValueEqual(site.fluidAmount(port, "flibe_molten_salt")
                            + site.fluidAmount(port, "flibe_hot_molten_salt"), 60_000L, "total salt");
                    assertPowered(site, true);
                })
                .thenSucceed();
    }

    private static void moltenSaltWrongSupplies(GameTestHelper helper) {
        var site = build(helper, Machine.MOLTEN_SALT_REACTOR);
        BlockPos port = site.layout.ports().getFirst();
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertValueEqual(site.insertItem(port, "fuel_uranium_heu_235_ox", 1), 0, "oxide fuel accepted");
                    helper.assertValueEqual(site.insertFluid(port, "water", 1000), 0, "water accepted");
                    helper.assertValueEqual(site.insertItem(port, "fuel_uranium_heu_235_tr", 64), 64, "pebbles accepted");
                })
                .thenExecuteFor(IDLE_TICKS, () -> site.check(!site.controller(MsrControllerBE.class).isCritical,
                        "Critical without salt"))
                .thenSucceed();
    }

    // ---- Turbine and heat exchanger ----

    private static void turbine(GameTestHelper helper) {
        var site = build(helper, Machine.TURBINE);
        BlockPos port = site.layout.ports().getFirst();
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> helper.assertValueEqual(site.insertFluid(port, "steam", 100_000), 100_000, "steam accepted"))
                .thenWaitUntil(() -> {
                    var turbine = site.controller(TurbineControllerBE.class);
                    helper.assertValueEqual(turbine.bladeCount, site.layout.find("turbine_steel_rotor_blade").size(), "blades");
                    helper.assertValueEqual(turbine.activeCoils,
                            site.layout.find(state -> state.getBlock() instanceof TurbineCoilBlock).size(),
                            "active coils in the shipped design");
                    long steam = site.fluidAmount(port, "steam");
                    site.check(steam < 10, steam + " mB of steam left, more than one recipe operation");
                    helper.assertValueEqual(site.fluidAmount(port, "exhaust_steam") + steam, 100_000L, "exhaust plus steam");
                    site.check(turbine.energyStorage.getEnergyStoredL() > 0, "No energy generated");
                })
                .thenExecute(() -> {
                    try (var transaction = Transaction.openRoot()) {
                        site.check(site.energy(port).extract(1000, transaction) == 1000, "Port does not release energy");
                    }
                })
                .thenWaitUntil(() -> {
                    assertPowered(site, false);
                    site.check(site.controller(TurbineControllerBE.class).rotationSpeed == 0, "Rotor never stops");
                })
                .thenSucceed();
    }

    private static void turbineWithWater(GameTestHelper helper) {
        var site = build(helper, Machine.TURBINE);
        BlockPos port = site.layout.ports().getFirst();
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> site.insertFluid(port, "water", 10_000))
                .thenExecuteFor(IDLE_TICKS, () -> {
                    assertPowered(site, false);
                    helper.assertValueEqual(site.controller().energyStorage.getEnergyStoredL(), 0L, "energy from water");
                })
                .thenSucceed();
    }

    private static void heatExchanger(GameTestHelper helper) {
        var site = build(helper, Machine.HEAT_EXCHANGER);
        BlockPos hot = site.layout.find("heat_exchanger_hot_coolant_port").getFirst();
        BlockPos cold = site.layout.find("heat_exchanger_cold_coolant_port").getFirst();
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenIdle(2)
                .thenExecute(() -> {
                    site.setEnergy(1_000_000);
                    helper.assertValueEqual(site.insertFluid(hot, "water", 1000), 0, "water accepted by the hot port");
                    helper.assertValueEqual(site.insertFluid(cold, "hot_helium", 1000), 0, "helium accepted by the cold port");
                    helper.assertValueEqual(site.insertFluid(hot, "hot_helium", 10_000), 10_000, "hot helium accepted");
                    helper.assertValueEqual(site.insertFluid(cold, "water", 50_000), 50_000, "water accepted");
                    site.power(site.layout.controller().north());
                })
                .thenWaitUntil(() -> {
                    // 1,000 helium operations give 400,000 H, enough for 2,000 of the 5,000 water operations.
                    helper.assertValueEqual(site.fluidAmount(hot, "helium"), 10_000L, "cooled helium");
                    helper.assertValueEqual(site.fluidAmount(cold, "steam"), 20_000L, "steam");
                    helper.assertValueEqual(site.fluidAmount(cold, "water"), 30_000L, "water left without heat");
                    helper.assertValueEqual(site.controller(HeatExchangerControllerBE.class).getHeat(), 0.0, "heat left");
                    site.check(site.controller().energyStorage.getEnergyStoredL() < 1_000_000, "Ran without using energy");
                })
                .thenSucceed();
    }

    private static void heatExchangerUnpowered(GameTestHelper helper) {
        var site = build(helper, Machine.HEAT_EXCHANGER);
        BlockPos hot = site.layout.find("heat_exchanger_hot_coolant_port").getFirst();
        BlockPos signal = site.layout.controller().north();
        Runnable idle = () -> {
            assertPowered(site, false);
            helper.assertValueEqual(site.fluidAmount(hot, "hot_helium"), 10_000L, "untouched helium");
        };
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenIdle(2)
                .thenExecute(() -> {
                    site.setEnergy(1_000_000);
                    site.insertFluid(hot, "hot_helium", 10_000);
                })
                .thenExecuteFor(IDLE_TICKS, idle)
                .thenExecute(() -> {
                    site.setEnergy(0);
                    site.power(signal);
                })
                .thenExecuteFor(IDLE_TICKS, idle)
                .thenSucceed();
    }

    // ---- Fusion ----

    private static void fusionReactor(GameTestHelper helper) {
        var site = build(helper, Machine.FUSION_REACTOR);
        BlockPos proxy = new BlockPos(5, 2, 6);
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    site.setEnergy(100_000_000);
                    helper.assertValueEqual(site.insertFluid(proxy, "deuterium", 10_000), 10_000, "deuterium accepted");
                    helper.assertValueEqual(site.insertFluid(proxy, "tritium", 10_000), 10_000, "tritium accepted");
                    helper.assertValueEqual(site.insertFluid(proxy, "liquid_helium", 100_000), 100_000, "coolant accepted");
                    helper.assertValueEqual(site.insertFluid(proxy, "water", 1000), 0, "second coolant accepted");
                    site.power(proxy.south());
                })
                .thenWaitUntil(() -> {
                    var reactor = site.controller(FusionReactorControllerBE.class);
                    helper.assertValueEqual(reactor.functionalBlocksCharge, 100, "startup charge");
                    site.check(reactor.isRunning() && reactor.energyPerTick > 0, "No output: plasma " + reactor.plasmaTemperature
                            + " K, heat " + reactor.reactorHeat);
                    site.check(site.fluidAmount(proxy, "deuterium") < 10_000, "Runs without using fuel");
                    assertPowered(site, true);
                })
                .thenExecuteFor(200, () -> {
                    var reactor = site.controller(FusionReactorControllerBE.class);
                    site.check(reactor.reactorHeat < reactor.maxHeat, "Cooled reactor overheats");
                })
                .thenExecute(site::assertFormed)
                .thenSucceed();
    }

    private static void fusionWithoutSignal(GameTestHelper helper) {
        var site = build(helper, Machine.FUSION_REACTOR);
        BlockPos proxy = new BlockPos(5, 2, 6);
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    site.setEnergy(100_000_000);
                    site.insertFluid(proxy, "deuterium", 10_000);
                    site.insertFluid(proxy, "tritium", 10_000);
                })
                .thenExecuteFor(IDLE_TICKS, () -> {
                    var reactor = site.controller(FusionReactorControllerBE.class);
                    assertPowered(site, false);
                    helper.assertValueEqual(reactor.plasmaTemperature, 0L, "plasma without a signal");
                    helper.assertValueEqual(site.fluidAmount(proxy, "deuterium"), 10_000L, "untouched fuel");
                })
                .thenSucceed();
    }

    private static void fusionCoreCell(GameTestHelper helper) {
        var site = build(helper, Machine.FUSION_REACTOR);
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> site.set(4, 1, 4, AIR))
                .thenIdle(1)
                .thenExecute(() -> {
                    helper.assertTrue(site.level.getBlockState(site.controllerPos()).isAir(), "Core survived losing a cell");
                    for (BlockPos pos : site.layout.find("fusion_reactor_core_proxy")) {
                        helper.assertTrue(site.level.getBlockState(site.at(pos)).isAir(), "Orphaned core cell at " + pos);
                    }
                    site.placeControllerByHand();
                    helper.assertTrue(!site.level.getBlockState(site.at(4, 1, 4)).isAir(), "Placing the core built no cage");
                })
                .thenWaitUntil(site::assertFormed)
                .thenSucceed();
    }

    // ---- Particle machines ----

    /** Places a creative source outside a beam port. It emits into the port, which faces the source. */
    private static CreativeParticleSourceBE source(MultiblockSite site, BlockPos port, Direction portFacing,
                                                   String particle, long energyKeV) {
        BlockPos pos = port.relative(portFacing);
        site.set(pos, block("creative_particle_source", portFacing));
        var entity = site.level.getBlockEntity(site.at(pos));
        site.check(entity instanceof CreativeParticleSourceBE, "Missing particle source");
        var source = (CreativeParticleSourceBE) entity;
        site.check(source.updateSettings(rl(particle), 2.0, energyKeV, 0), "Source rejected " + particle);
        return source;
    }

    private static int particleId(String name) {
        return Registers.PARTICLE_DEFINITION_REGISTRY.getId(Registers.PARTICLE_DEFINITION_REGISTRY.getValue(rl(name)));
    }

    private static void linearAccelerator(GameTestHelper helper) {
        var site = build(helper, Machine.LINEAR_ACCELERATOR);
        // The accelerator's output faces west and the target chamber's input faces east.
        var target = MultiblockSite.buildAt(helper, Machine.TARGET_CHAMBER.layout(helper.getLevel()), site.at(-5, 0, 0));
        BlockPos ionSource = site.layout.find("accelerator_ion_source_port").getFirst();
        BlockPos beamPort = site.layout.find("accelerator_beam_port").getFirst();
        helper.startSequence()
                .thenWaitUntil(() -> {
                    site.assertFormed();
                    target.assertFormed();
                    helper.assertValueEqual(site.beamMode(beamPort), BeamPortMode.OUTPUT, "accelerator port mode");
                })
                .thenExecute(() -> {
                    site.setEnergy(100_000_000);
                    helper.assertValueEqual(site.insertFluid(ionSource, "hydrogen", 1000), 1000, "hydrogen accepted");
                    site.power(site.layout.controller().south());
                })
                .thenWaitUntil(() -> {
                    var accelerator = site.controller(LinearAcceleratorControllerBE.class);
                    assertPowered(site, true);
                    // Two 4 MV BSCCO cavities at full signal.
                    helper.assertValueEqual(accelerator.particleEnergyKeV, 8000L, "proton energy in keV");
                    helper.assertValueEqual(accelerator.particleTypeId, particleId("proton"), "accelerated species");
                    site.check(site.fluidAmount(ionSource, "hydrogen") < 1000, "No hydrogen used");
                    var chamber = target.controller(ParticleChamberControllerBE.class);
                    helper.assertValueEqual(chamber.inputParticleRegId[0], particleId("proton"), "species in the target chamber");
                    helper.assertValueEqual(chamber.inputParticleEnergy[0], 8000, "energy in the target chamber");
                })
                .thenExecuteFor(200, () -> site.check(!site.controller(LinearAcceleratorControllerBE.class).overheated,
                        "Shipped design overheats"))
                .thenSucceed();
    }

    private static void linearIdle(GameTestHelper helper) {
        var site = build(helper, Machine.LINEAR_ACCELERATOR);
        BlockPos ionSource = site.layout.find("accelerator_ion_source_port").getFirst();
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    helper.assertValueEqual(site.insertFluid(ionSource, "water", 1000), 0, "water accepted as ion source");
                    site.insertFluid(ionSource, "hydrogen", 1000);
                    site.setEnergy(100_000_000);
                })
                .thenExecuteFor(IDLE_TICKS, () -> {
                    assertPowered(site, false);
                    helper.assertValueEqual(site.fluidAmount(ionSource, "hydrogen"), 1000L, "hydrogen without a signal");
                })
                .thenExecute(() -> {
                    site.setEnergy(0);
                    site.power(site.layout.controller().south());
                })
                .thenExecuteFor(IDLE_TICKS, () -> assertPowered(site, false))
                .thenSucceed();
    }

    private static void ringAccelerator(GameTestHelper helper) {
        var site = build(helper, Machine.RING_ACCELERATOR);
        // Ports are numbered clockwise from the corner left of the controller; the first one becomes the input.
        BlockPos input = new BlockPos(19, 2, 17);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    site.assertFormed();
                    helper.assertValueEqual(site.beamMode(input), BeamPortMode.INPUT, "first port");
                    helper.assertValueEqual(site.beamMode(new BlockPos(19, 2, 2)), BeamPortMode.OUTPUT, "second port");
                })
                .thenExecute(() -> {
                    site.setEnergy(100_000_000);
                    site.power(site.layout.controller().east());
                    source(site, input, Direction.EAST, "proton", 10_000);
                })
                .thenWaitUntil(() -> {
                    var ring = site.controller(RingAcceleratorControllerBE.class);
                    assertPowered(site, true);
                    site.check(ring.particleEnergyKeV > 10_000 && ring.particleEnergyKeV <= ring.maximumEnergyKeV,
                            "Energy " + ring.particleEnergyKeV + " of " + ring.maximumEnergyKeV + " keV");
                    site.check(ring.energyStorage.getEnergyStoredL() < 100_000_000, "No energy used");
                })
                .thenSucceed();
    }

    private static void ringRejects(GameTestHelper helper) {
        var site = build(helper, Machine.RING_ACCELERATOR);
        BlockPos input = new BlockPos(19, 2, 17);
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    site.setEnergy(100_000_000);
                    site.power(site.layout.controller().east());
                    source(site, input, Direction.EAST, "proton", Multiblocks.ringAcceleratorMinimumInputEnergyKeV - 1);
                })
                .thenWaitUntil(() -> site.check(site.controller(RingAcceleratorControllerBE.class).inputEnergyTooLow,
                        "Slow protons are not reported"))
                .thenExecute(() -> {
                    assertPowered(site, false);
                    source(site, input, Direction.EAST, "neutron", 10_000);
                })
                .thenWaitUntil(() -> site.check(site.controller(RingAcceleratorControllerBE.class).incompatibleParticle,
                        "Neutrons are not reported"))
                .thenExecute(() -> {
                    assertPowered(site, false);
                    helper.assertValueEqual(site.controller().energyStorage.getEnergyStoredL(), 100_000_000L, "energy used");
                })
                .thenSucceed();
    }

    private static void beamDiverter(GameTestHelper helper) {
        var site = build(helper, Machine.BEAM_DIVERTER);
        BlockPos input = new BlockPos(0, 2, 2);
        List<BlockPos> outputs = List.of(new BlockPos(2, 2, 0), new BlockPos(2, 2, 4), new BlockPos(4, 2, 2));
        // A receiver behind the south output, turned so that its input port faces north.
        var receiver = MultiblockSite.buildAt(helper,
                Machine.TARGET_CHAMBER.layout(helper.getLevel()).rotated(Rotation.COUNTERCLOCKWISE_90), site.at(0, 0, 5));
        var sequence = helper.startSequence()
                .thenWaitUntil(() -> {
                    site.assertFormed();
                    receiver.assertFormed();
                    helper.assertValueEqual(site.beamMode(input), BeamPortMode.INPUT, "input port");
                })
                .thenExecute(() -> {
                    site.setEnergy(100_000_000);
                    source(site, input, Direction.WEST, "proton", 10_000);
                });
        for (int step = 0; step < 3; step++) {
            sequence.thenWaitUntil(() -> {
                assertPowered(site, true);
                var diverter = site.controller(BeamDiverterControllerBE.class);
                BlockPos selected = diverter.rolePositions(StructureRole.BEAM_OUTPUT)
                        .get(diverter.selectedOutputChannel);
                for (BlockPos output : outputs) {
                    helper.assertValueEqual(site.beamMode(output),
                            site.at(output).equals(selected) ? BeamPortMode.OUTPUT : BeamPortMode.DISABLED, "mode of " + output);
                }
                boolean southSelected = selected.equals(site.at(2, 2, 4));
                helper.assertValueEqual(receiver.controller(ParticleChamberControllerBE.class).inputParticleRegId[0],
                        southSelected ? particleId("proton") : -1, "species behind the south output");
            }).thenExecute(() -> site.check(site.controller(BeamDiverterControllerBE.class).cycleSelectedOutputChannel(),
                    "Output did not switch"));
        }
        sequence.thenSucceed();
    }

    private static void beamDiverterNeutral(GameTestHelper helper) {
        var site = build(helper, Machine.BEAM_DIVERTER);
        BlockPos input = new BlockPos(0, 2, 2);
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    site.setEnergy(100_000_000);
                    source(site, input, Direction.WEST, "neutron", 10_000);
                    var diverter = site.controller(BeamDiverterControllerBE.class);
                    var outputs = diverter.rolePositions(StructureRole.BEAM_OUTPUT);
                    int sideways = outputs.indexOf(site.at(2, 2, 0));
                    if (diverter.selectedOutputChannel != sideways) diverter.setSelectedOutputChannel(sideways);
                })
                .thenWaitUntil(() -> site.check(site.controller(BeamDiverterControllerBE.class).incompatibleTurn,
                        "Turning neutrons is not reported"))
                .thenExecute(() -> {
                    assertPowered(site, false);
                    var diverter = site.controller(BeamDiverterControllerBE.class);
                    diverter.setSelectedOutputChannel(diverter.rolePositions(
                            StructureRole.BEAM_OUTPUT).indexOf(site.at(4, 2, 2)));
                })
                .thenWaitUntil(() -> {
                    site.check(!site.controller(BeamDiverterControllerBE.class).incompatibleTurn, "Straight path refused");
                    assertPowered(site, true);
                })
                .thenSucceed();
    }

    /** Detectors use more per tick than the chambers' buffers hold for long, so keep them topped up. */
    private static void keepCharged(MultiblockSite site) {
        site.helper.onEachTick(() -> {
            var storage = site.controller().energyStorage;
            storage.setEnergyStored(storage.getMaxEnergyStoredL());
        });
    }

    private static void targetChamber(GameTestHelper helper) {
        var site = build(helper, Machine.TARGET_CHAMBER);
        BlockPos service = new BlockPos(1, 1, 4);
        BlockPos input = new BlockPos(4, 2, 2);
        keepCharged(site);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    site.assertFormed();
                    helper.assertValueEqual(site.beamMode(input), BeamPortMode.INPUT, "input port");
                })
                .thenExecute(() -> {
                    helper.assertValueEqual(site.insertItem(service, "beryllium_7", 1), 1, "target accepted");
                    site.power(site.layout.controller().south());
                    source(site, input, Direction.EAST, "neutron", 5000);
                })
                .thenWaitUntil(() -> {
                    assertPowered(site, true);
                    site.check(site.controller().progress > 0, "No progress");
                })
                .thenWaitUntil(() -> helper.assertValueEqual(site.itemAmount(service, "lithium_7"), 1L, "lithium 7"))
                .thenExecute(() -> helper.assertValueEqual(site.itemAmount(service, "beryllium_7"), 0L, "target left"))
                .thenSucceed();
    }

    private static void targetChamberIdle(GameTestHelper helper) {
        var site = build(helper, Machine.TARGET_CHAMBER);
        BlockPos service = new BlockPos(1, 1, 4);
        BlockPos input = new BlockPos(4, 2, 2);
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    site.insertItem(service, "beryllium_7", 1);
                    site.power(site.layout.controller().south());
                    // Right species, but above the reaction's 10 MeV limit.
                    source(site, input, Direction.EAST, "neutron", 50_000);
                    site.setEnergy(1_000_000);
                })
                .thenExecuteFor(IDLE_TICKS, () -> {
                    assertPowered(site, false);
                    helper.assertValueEqual(site.itemAmount(service, "beryllium_7"), 1L, "target without a reaction");
                })
                .thenExecute(() -> {
                    site.setEnergy(0);
                    source(site, input, Direction.EAST, "neutron", 5000);
                })
                .thenExecuteFor(IDLE_TICKS, () -> {
                    assertPowered(site, false);
                    helper.assertValueEqual(site.itemAmount(service, "lithium_7"), 0L, "product without energy");
                })
                .thenSucceed();
    }

    private static void decayChamber(GameTestHelper helper) {
        var site = build(helper, Machine.DECAY_CHAMBER);
        BlockPos input = new BlockPos(4, 2, 2);
        keepCharged(site);
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    site.power(site.layout.controller().south());
                    source(site, input, Direction.EAST, "neutron", 5000);
                })
                .thenWaitUntil(() -> {
                    var chamber = site.controller(ParticleChamberControllerBE.class);
                    assertPowered(site, true);
                    String[] products = {"proton", "electron_antineutrino", "electron"};
                    for (int channel = 0; channel < products.length; channel++) {
                        helper.assertValueEqual(chamber.outputParticleRegId[channel], particleId(products[channel]),
                                "product " + channel);
                        helper.assertValueEqual(chamber.outputParticleAmount[channel], 10_000, "amount of product " + channel);
                    }
                })
                .thenSucceed();
    }

    private static void collisionChamber(GameTestHelper helper) {
        var site = build(helper, Machine.COLLISION_CHAMBER);
        keepCharged(site);
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    site.power(site.layout.controller().south());
                    source(site, new BlockPos(0, 2, 2), Direction.WEST, "deuteron", 1000);
                    source(site, new BlockPos(16, 2, 2), Direction.EAST, "deuteron", 1000);
                })
                .thenWaitUntil(() -> {
                    var chamber = site.controller(ParticleChamberControllerBE.class);
                    assertPowered(site, true);
                    helper.assertValueEqual(chamber.outputParticleRegId[0], particleId("triton"), "first product");
                    helper.assertValueEqual(chamber.outputParticleRegId[1], particleId("proton"), "second product");
                    helper.assertValueEqual(chamber.outputParticleAmount[0], 10_000, "tritons");
                })
                .thenSucceed();
    }

    private static void collisionSingleBeam(GameTestHelper helper) {
        var site = build(helper, Machine.COLLISION_CHAMBER);
        keepCharged(site);
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    site.power(site.layout.controller().south());
                    source(site, new BlockPos(0, 2, 2), Direction.WEST, "deuteron", 1000);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(
                        site.controller(ParticleChamberControllerBE.class).inputParticleAmount[0]
                                + site.controller(ParticleChamberControllerBE.class).inputParticleAmount[1], 10_000, "single beam"))
                .thenExecuteFor(IDLE_TICKS, () -> {
                    assertPowered(site, false);
                    helper.assertValueEqual(site.controller(ParticleChamberControllerBE.class).outputParticleRegId[0], -1,
                            "product of a single beam");
                })
                .thenSucceed();
    }

    /** A chamber only runs when one full tick of detector power fits into its buffer. */
    private static void chamberEnergyBudget(GameTestHelper helper, Machine machine) {
        var site = build(helper, machine);
        helper.startSequence()
                .thenWaitUntil(site::assertFormed)
                .thenExecute(() -> {
                    long needed = site.cache(ParticleChamberCache.class).stats.energyPerTick();
                    long stored = site.controller().energyStorage.getMaxEnergyStoredL();
                    helper.assertTrue(needed <= stored, "Shipped " + machine.id() + " can never run: needs " + needed
                            + " FE per tick, stores " + stored);
                })
                .thenSucceed();
    }

    // ---- Kugelblitz ----

    private static void kugelblitz(GameTestHelper helper, int lasers) {
        var site = build(helper, Machine.KUGELBLITZ_CHAMBER);
        BlockPos center = new BlockPos(5, 5, 5);
        List<BlockPos> emitters = new ArrayList<>();
        for (Direction direction : Direction.values()) {
            if (emitters.size() == lasers) break;
            BlockPos pos = center.relative(direction, 10);
            site.set(pos, block("expl").setValue(EXPLBlock.FACING, direction.getOpposite()));
            emitters.add(pos);
        }
        Runnable fire = () -> {
            for (BlockPos pos : emitters) {
                var entity = site.level.getBlockEntity(site.at(pos));
                site.check(entity instanceof EXPLBE, "Missing laser at " + pos);
                ((EXPLBE) entity).aggregatedEnergy = Multiblocks.kugelblitzExplCharge;
            }
            // One laser synchronizes all others aimed at the same chamber.
            ((EXPLBE) site.level.getBlockEntity(site.at(emitters.getFirst()))).triggerBurst();
        };
        var sequence = helper.startSequence().thenWaitUntil(site::assertFormed).thenIdle(2).thenExecute(fire);
        if (lasers < 6) {
            sequence.thenExecuteFor(200, () -> {
                site.check(site.level.getBlockState(site.at(center)).isAir(), "Black hole from " + lasers + " lasers");
                assertPowered(site, false);
            }).thenSucceed();
            return;
        }
        sequence.thenWaitUntil(() -> {
                    var terminal = site.controller(ChamberTerminalBE.class);
                    site.check(site.level.getBlockEntity(site.at(center)) instanceof BlackHoleBE, "No black hole");
                    site.check(terminal.mass >= BlackHoleBE.MIN_MASS / 2 && terminal.energyPerTick > 0, "Black hole does not run");
                    assertPowered(site, true);
                })
                .thenExecute(() -> site.set(3, 0, 3, Blocks.STONE.defaultBlockState()))
                .thenWaitUntil(() -> {
                    site.assertInvalid("multiblock.kugelblitz.wrong_wall", new BlockPos(3, 0, 3));
                    site.check(site.level.getBlockState(site.at(center)).isAir(), "Black hole outlived its chamber");
                    helper.assertValueEqual(site.controller(ChamberTerminalBE.class).mass, 0L, "mass of a broken chamber");
                })
                .thenSucceed();
    }
}
