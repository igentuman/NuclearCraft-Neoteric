package igentuman.nc.gametest.multiblock;

import igentuman.nc.gametest.GameTestCase;
import igentuman.nc.gametest.GameTestCase.Environment;
import igentuman.nc.gametest.multiblock.MultiblockLayouts.Machine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static igentuman.nc.gametest.GameTestCase.arena;
import static igentuman.nc.gametest.multiblock.MultiblockLayout.AIR;
import static igentuman.nc.gametest.multiblock.MultiblockLayout.block;

/**
 * Negative cases. A formed machine gets one mistake, must report exactly that mistake at the right block, and must
 * form again once the mistake is undone. Layouts that are wrong from the start must never form.
 */
public final class MultiblockValidationTests {

    private static final int TICKS = 4000;
    /** Longer than two of the 40-tick rechecks that rejected structures get. */
    private static final int RECHECK_TICKS = 90;
    private static final BlockPos ANYWHERE = null;

    /** Collects the block changes that make up one mistake. */
    private static final class Edits {
        private final MultiblockLayout layout;
        private final Map<BlockPos, BlockState> blocks = new HashMap<>();

        private Edits(MultiblockLayout layout) {
            this.layout = layout;
        }

        private Edits set(int x, int y, int z, BlockState state) {
            blocks.put(new BlockPos(x, y, z), state);
            return this;
        }

        private Edits remove(int x, int y, int z) {
            return set(x, y, z, AIR);
        }

        private Edits replaceAll(String from, BlockState to) {
            layout.find(from).forEach(pos -> blocks.put(pos, to));
            return this;
        }
    }

    private final List<GameTestCase> tests = new ArrayList<>();
    private Machine machine;

    private MultiblockValidationTests() {}

    public static List<GameTestCase> tests() {
        var suite = new MultiblockValidationTests();
        suite.fission();
        suite.moltenSalt();
        suite.turbine();
        suite.heatExchanger();
        suite.fusion();
        suite.linearAccelerator();
        suite.ringAccelerator();
        suite.beamDiverter();
        suite.targetChamber();
        suite.decayChamber();
        suite.collisionChamber();
        suite.kugelblitz();
        return List.copyOf(suite.tests);
    }

    private void fission() {
        machine = Machine.FISSION_REACTOR;
        String outer = "multiblock.validation.wrong_outer";
        rejects("missing_wall_block", outer, at(0, 2, 2), e -> e.remove(0, 2, 2));
        rejects("missing_corner", outer, at(4, 4, 4), e -> e.remove(4, 4, 4));
        rejects("foreign_wall_block", outer, at(4, 2, 2), e -> e.set(4, 2, 2, stone()));
        rejects("hole_opposite_controller", outer, at(2, 1, 4), e -> e.remove(2, 1, 4));
        rejects("foreign_interior_block", "multiblock.validation.wrong_inner", at(2, 2, 2), e -> e.set(2, 2, 2, stone()));
        rejects("casing_inside", "multiblock.validation.wrong_inner", at(2, 2, 2),
                e -> e.set(2, 2, 2, block("fission_reactor_casing")));
        rejects("second_controller_in_wall", "multiblock.validation.extra_controller", at(0, 3, 2),
                e -> e.set(0, 3, 2, block("fission_reactor_controller")));
        rejects("second_controller_inside", "multiblock.validation.extra_controller", at(1, 1, 1),
                e -> e.set(1, 1, 1, block("fission_reactor_controller")));
        rejects("open_back", "multiblock.validation.dimensions_unresolved", at(2, 1, 0), e -> {
            for (int x = 0; x < 5; x++) {
                for (int y = 0; y < 5; y++) e.remove(x, y, 4);
            }
        });
        neverForms("too_long", "multiblock.discovery.wrong_size", () -> MultiblockLayouts.hollowFission(27, 3, 3));
        neverForms("too_low", "multiblock.discovery.wrong_size", () -> MultiblockLayouts.hollowFission(3, 2, 3));
    }

    private void moltenSalt() {
        machine = Machine.MOLTEN_SALT_REACTOR;
        rejects("missing_wall_block", "multiblock.validation.wrong_outer", at(0, 3, 3), e -> e.remove(0, 3, 3));
        rejects("solid_fuel_cell_inside", "multiblock.validation.wrong_inner", at(3, 3, 3),
                e -> e.set(3, 3, 3, block("fission_reactor_solid_fuel_cell")));
        rejects("second_controller", "multiblock.validation.extra_controller", at(0, 1, 3),
                e -> e.set(0, 1, 3, block("msr_controller")));
        neverForms("too_small", "multiblock.discovery.wrong_size", () -> MultiblockLayouts.moltenSalt(5, 4, 5));
        neverForms("too_wide", "multiblock.discovery.wrong_size", () -> MultiblockLayouts.moltenSalt(12, 5, 5));
        neverForms("too_deep", "multiblock.validation.dimensions_unresolved", () -> MultiblockLayouts.moltenSalt(5, 5, 12));
    }

    private void turbine() {
        machine = Machine.TURBINE;
        BlockPos controller = at(4, 1, 6);
        Supplier<BlockState> casing = () -> block("turbine_casing");
        rejects("missing_wall_block", "multiblock.validation.wrong_outer", at(4, 6, 3), e -> e.remove(4, 6, 3));
        rejects("foreign_interior_block", "multiblock.validation.wrong_inner", at(4, 1, 1), e -> e.set(4, 1, 1, stone()));
        rejects("missing_bearing", "multiblock.turbine.bearing_count", controller, e -> e.set(0, 3, 3, casing.get()));
        rejects("third_bearing", "multiblock.turbine.bearing_count", controller,
                e -> e.set(4, 6, 3, block("turbine_bearing")));
        rejects("bearings_not_aligned", "multiblock.turbine.bearings_not_aligned", at(0, 2, 2),
                e -> e.set(0, 3, 3, casing.get()).set(0, 2, 2, block("turbine_bearing")));
        rejects("bearings_off_center", "multiblock.turbine.wrong_bearing_position", ANYWHERE, e -> e
                .set(0, 3, 3, casing.get()).set(8, 3, 3, casing.get())
                .set(0, 2, 3, block("turbine_bearing")).set(8, 2, 3, block("turbine_bearing")));
        rejects("rotor_gap", "multiblock.turbine.wrong_rotor_line", at(4, 3, 3), e -> e.remove(4, 3, 3));
        rejects("rotor_outside_shaft", "multiblock.turbine.wrong_rotor_line", at(4, 1, 1),
                e -> e.set(4, 1, 1, block("turbine_rotor_shaft", Direction.EAST)));
        rejects("rotor_facing_sideways", "multiblock.turbine.rotor_facing", at(4, 3, 3),
                e -> e.set(4, 3, 3, block("turbine_rotor_shaft", Direction.UP)));
        rejects("missing_blade", "multiblock.turbine.incomplete_blade_set", controller, e -> e.remove(4, 1, 3));
        neverForms("even_cross_section", "multiblock.turbine.wrong_proportions",
                () -> MultiblockLayouts.turbine(5, 6, 6));
        neverForms("flat_cross_section", "multiblock.turbine.wrong_proportions",
                () -> MultiblockLayouts.turbine(5, 5, 7));
    }

    private void heatExchanger() {
        machine = Machine.HEAT_EXCHANGER;
        rejects("missing_wall_block", "multiblock.validation.wrong_outer", at(1, 0, 2), e -> e.remove(1, 0, 2));
        rejects("radiator_in_corner", "multiblock.heat_exchanger.wrong_corner", at(0, 0, 0),
                e -> e.set(0, 0, 0, block("heat_exchanger_radiator")));
        rejects("casing_inside", "multiblock.validation.wrong_inner", at(3, 3, 3),
                e -> e.set(3, 3, 3, block("heat_exchanger_casing")));
        rejects("second_controller", "multiblock.validation.extra_controller", at(0, 3, 2),
                e -> e.set(0, 3, 2, block("heat_exchanger_controller")));
        neverForms("too_small", "multiblock.discovery.wrong_size", () -> MultiblockLayouts.heatExchanger(5, 5, 4));
        neverForms("too_long", "multiblock.discovery.wrong_size", () -> MultiblockLayouts.heatExchanger(16, 5, 5));
    }

    private void fusion() {
        machine = Machine.FUSION_REACTOR;
        rejects("missing_connector", "multiblock.fusion.incomplete_connectors", at(3, 1, 5), e -> e.remove(3, 1, 5));
        rejects("inner_wall_hole", "multiblock.fusion.wrong_inner_wall", at(2, 1, 2), e -> e.remove(2, 1, 2));
        rejects("outer_wall_hole", "multiblock.fusion.wrong_outer_wall", at(0, 1, 5), e -> e.remove(0, 1, 5));
        rejects("floor_hole", "multiblock.fusion.wrong_bottom_wall", at(1, 0, 5), e -> e.remove(1, 0, 5));
        rejects("roof_hole", "multiblock.fusion.wrong_top_wall", at(1, 2, 5), e -> e.remove(1, 2, 5));
        rejects("blocked_plasma_channel", "multiblock.fusion.interior_not_empty", at(1, 1, 5),
                e -> e.set(1, 1, 5, stone()));
    }

    private void linearAccelerator() {
        machine = Machine.LINEAR_ACCELERATOR;
        BlockPos controller = at(12, 1, 4);
        Supplier<BlockState> basic = () -> block("basic_electromagnet");
        rejects("glass_edge", "multiblock.linear.wrong_corner", at(5, 4, 4),
                e -> e.set(5, 4, 4, block("accelerator_casing_glass")));
        rejects("missing_wall_block", "multiblock.linear.wrong_shell", at(5, 2, 0), e -> e.remove(5, 2, 0));
        rejects("beam_port_in_side_wall", "multiblock.linear.unexpected_endpoint", at(5, 2, 0),
                e -> e.set(5, 2, 0, block("accelerator_beam_port", Direction.NORTH)));
        rejects("missing_endpoint", "multiblock.linear.wrong_endpoint", at(0, 2, 2),
                e -> e.set(0, 2, 2, block("accelerator_casing")));
        rejects("endpoint_facing_inward", "multiblock.linear.endpoint_facing", at(0, 2, 2),
                e -> e.set(0, 2, 2, block("accelerator_beam_port", Direction.EAST)));
        rejects("two_ion_sources", "multiblock.linear.endpoint_count", controller,
                e -> e.set(0, 2, 2, block("accelerator_ion_source_port", Direction.WEST)));
        rejects("beam_gap", "multiblock.linear.wrong_beam", at(10, 2, 2), e -> e.remove(10, 2, 2));
        rejects("foreign_interior_block", "multiblock.linear.wrong_inner", at(1, 1, 1), e -> e.set(1, 1, 1, stone()));
        rejects("second_controller", "multiblock.linear.controller_position", at(15, 1, 4),
                e -> e.set(15, 1, 4, block("linear_accelerator_controller", Direction.SOUTH)));
        rejects("magnet_in_rf_slice", "multiblock.linear.mixed_optics", at(9, 2, 2), e -> e.set(9, 1, 2, basic.get()));
        rejects("incomplete_rf_slice", "multiblock.linear.incomplete_rf_slice", at(9, 2, 2), e -> e.remove(9, 1, 1));
        rejects("mixed_rf_tiers", "multiblock.linear.mixed_rf_tier", at(9, 2, 2),
                e -> e.set(9, 1, 1, block("basic_rf_amplifier")));
        rejects("mixed_quadrupole_tiers", "multiblock.linear.mixed_quadrupole_tier", at(3, 2, 2),
                e -> e.set(3, 1, 2, block("bscco_electromagnet")));
        rejects("mixed_dipole_tiers", "multiblock.linear.mixed_dipole_tier", at(3, 2, 2),
                e -> e.remove(3, 2, 1).remove(3, 2, 3).set(3, 1, 2, block("bscco_electromagnet")));
        rejects("three_magnets", "multiblock.linear.invalid_magnet_slice", at(3, 2, 2), e -> e.remove(3, 1, 2));
        rejects("extra_layer", "multiblock.discovery.wrong_size", controller,
                e -> e.set(12, 5, 4, block("accelerator_casing")));
        neverForms("too_short", "multiblock.discovery.expected_linear_tube",
                () -> MultiblockLayouts.linearAccelerator(5));
    }

    private void ringAccelerator() {
        machine = Machine.RING_ACCELERATOR;
        BlockPos controller = at(19, 1, 7);
        Supplier<BlockState> glass = () -> block("accelerator_casing_glass");
        rejects("glass_edge", "multiblock.ring.wrong_corner", at(10, 0, 19), e -> e.set(10, 0, 19, glass.get()));
        rejects("missing_wall_block", "multiblock.ring.wrong_shell", at(10, 2, 0), e -> e.remove(10, 2, 0));
        rejects("beam_port_facing_sideways", "multiblock.ring.beam_port_facing", at(19, 2, 2),
                e -> e.set(19, 2, 2, block("accelerator_beam_port", Direction.NORTH)));
        rejects("beam_port_above_beam", "multiblock.ring.unexpected_beam_port", at(19, 3, 10),
                e -> e.set(19, 3, 10, block("accelerator_beam_port", Direction.EAST)));
        rejects("single_beam_port", "multiblock.ring.not_enough_beam_ports", controller,
                e -> e.set(17, 2, 19, glass.get()).set(19, 2, 17, glass.get()));
        rejects("second_controller", "multiblock.ring.controller_position", at(19, 1, 11),
                e -> e.set(19, 1, 11, block("ring_accelerator_controller", Direction.EAST)));
        rejects("beam_gap", "multiblock.ring.wrong_beam", at(10, 2, 2), e -> e.remove(10, 2, 2));
        rejects("foreign_interior_block", "multiblock.ring.wrong_inner", at(2, 1, 10), e -> e.set(2, 1, 10, stone()));
        rejects("incomplete_rf_slice", "multiblock.ring.incomplete_rf_slice", at(17, 2, 9), e -> e.remove(16, 1, 9));
        rejects("missing_corner_yoke", "multiblock.ring.wrong_corner_fill", at(1, 1, 1), e -> e.remove(1, 1, 1));
        rejects("missing_corner_magnet", "multiblock.ring.wrong_corner_dipole", at(2, 1, 2),
                e -> e.set(2, 1, 2, block("electromagnet_yoke")));
        rejects("mixed_corner_magnets", "multiblock.ring.mixed_dipole_tier", at(2, 3, 2),
                e -> e.set(2, 1, 2, block("bscco_electromagnet")));
        rejects("extra_layer", "multiblock.discovery.wrong_size", controller,
                e -> e.set(19, 5, 7, block("accelerator_casing")));
        neverForms("too_small", "multiblock.discovery.wrong_size", () -> MultiblockLayouts.ringAccelerator(10));
    }

    private void beamDiverter() {
        machine = Machine.BEAM_DIVERTER;
        Supplier<BlockState> glass = () -> block("accelerator_casing_glass");
        rejects("glass_corner", "multiblock.diverter.wrong_corner", at(4, 4, 4), e -> e.set(4, 4, 4, glass.get()));
        rejects("missing_wall_block", "multiblock.diverter.wrong_shell", at(2, 4, 1), e -> e.remove(2, 4, 1));
        rejects("missing_beam_port", "multiblock.diverter.missing_beam_port", at(2, 2, 0), e -> e.set(2, 2, 0, glass.get()));
        rejects("beam_port_facing_inward", "multiblock.diverter.beam_port_facing", at(2, 2, 0),
                e -> e.set(2, 2, 0, block("accelerator_beam_port", Direction.SOUTH)));
        rejects("fifth_beam_port", "multiblock.diverter.unexpected_beam_port", at(2, 4, 1),
                e -> e.set(2, 4, 1, block("accelerator_beam_port", Direction.NORTH)));
        rejects("second_controller", "multiblock.diverter.controller_position", at(3, 1, 4),
                e -> e.set(3, 1, 4, block("beam_diverter_controller", Direction.SOUTH)));
        rejects("beam_gap", "multiblock.diverter.wrong_beam", at(2, 2, 2), e -> e.remove(2, 2, 2));
        rejects("missing_magnet", "multiblock.diverter.wrong_magnet", at(2, 1, 2),
                e -> e.set(2, 1, 2, block("electromagnet_yoke")));
        rejects("mixed_magnets", "multiblock.diverter.mixed_magnet_tier", at(2, 3, 2),
                e -> e.set(2, 1, 2, block("bscco_electromagnet")));
        rejects("foreign_interior_block", "multiblock.diverter.wrong_inner", at(1, 1, 1), e -> e.set(1, 1, 1, stone()));
        rejects("extra_layer", "multiblock.discovery.wrong_size", at(0, 1, 3),
                e -> e.set(0, 5, 3, block("accelerator_casing")));
    }

    private void targetChamber() {
        machine = Machine.TARGET_CHAMBER;
        Supplier<BlockState> glass = () -> block("target_chamber_casing_glass");
        rejects("glass_corner", "multiblock.target.wrong_corner", at(4, 4, 0), e -> e.set(4, 4, 0, glass.get()));
        rejects("missing_wall_block", "multiblock.target.wrong_shell", at(1, 4, 1), e -> e.remove(1, 4, 1));
        rejects("missing_beam_port", "multiblock.target.missing_beam_port", at(0, 2, 2), e -> e.set(0, 2, 2, glass.get()));
        rejects("beam_port_facing_inward", "multiblock.target.beam_port_facing", at(0, 2, 2),
                e -> e.set(0, 2, 2, block("target_chamber_beam_port", Direction.EAST)));
        rejects("fifth_beam_port", "multiblock.target.unexpected_beam_port", at(1, 4, 1),
                e -> e.set(1, 4, 1, block("target_chamber_beam_port", Direction.NORTH)));
        rejects("second_controller", "multiblock.target.controller_position", at(3, 4, 2),
                e -> e.set(3, 4, 2, block("target_chamber_controller", Direction.SOUTH)));
        rejects("missing_camera", "multiblock.target.wrong_camera", at(2, 2, 2),
                e -> e.set(2, 2, 2, block("particle_beam")));
        rejects("second_camera", "multiblock.target.extra_camera", at(1, 1, 1),
                e -> e.set(1, 1, 1, block("target_chamber_camera")));
        rejects("beam_gap", "multiblock.target.wrong_beam", at(1, 2, 2), e -> e.remove(1, 2, 2));
        rejects("foreign_interior_block", "multiblock.target.wrong_inner", at(1, 1, 1), e -> e.set(1, 1, 1, stone()));
        rejects("no_detectors", "multiblock.target.no_valid_detectors", at(2, 2, 2),
                e -> e.replaceAll("bubble_chamber", AIR).replaceAll("silicon_tracker", AIR));
        rejects("extra_layer", "multiblock.discovery.expected_odd_cube", at(2, 3, 4),
                e -> e.set(2, 5, 4, block("target_chamber_casing")));
    }

    private void decayChamber() {
        machine = Machine.DECAY_CHAMBER;
        rejects("missing_wall_block", "multiblock.decay.wrong_shell", at(1, 4, 1), e -> e.remove(1, 4, 1));
        rejects("missing_beam_port", "multiblock.decay.missing_beam_port", at(0, 2, 2),
                e -> e.set(0, 2, 2, block("target_chamber_casing_glass")));
        rejects("missing_camera", "multiblock.decay.wrong_camera", at(2, 2, 2), e -> e.remove(2, 2, 2));
        rejects("target_controller_in_wall", "multiblock.decay.wrong_shell", at(3, 4, 2),
                e -> e.set(3, 4, 2, block("target_chamber_controller", Direction.SOUTH)));
        rejects("no_detectors", "multiblock.decay.no_valid_detectors", at(2, 2, 2), e -> e
                .replaceAll("em_calorimeter", AIR).replaceAll("wire_chamber", AIR).replaceAll("silicon_tracker", AIR));
    }

    private void collisionChamber() {
        machine = Machine.COLLISION_CHAMBER;
        BlockPos controller = at(8, 1, 4);
        Supplier<BlockState> glass = () -> block("target_chamber_casing_glass");
        rejects("glass_edge", "multiblock.collision.wrong_corner", at(8, 4, 0), e -> e.set(8, 4, 0, glass.get()));
        rejects("missing_wall_block", "multiblock.collision.wrong_shell", at(8, 4, 2), e -> e.remove(8, 4, 2));
        rejects("missing_input_port", "multiblock.collision.missing_input_port", at(0, 2, 2), e -> e.set(0, 2, 2, glass.get()));
        rejects("input_port_facing_inward", "multiblock.collision.input_port_facing", at(0, 2, 2),
                e -> e.set(0, 2, 2, block("target_chamber_beam_port", Direction.EAST)));
        rejects("output_port_facing_inward", "multiblock.collision.output_port_facing", at(2, 2, 0),
                e -> e.set(2, 2, 0, block("target_chamber_beam_port", Direction.SOUTH)));
        rejects("missing_output_port", "multiblock.collision.output_port_count", controller,
                e -> e.set(2, 2, 0, glass.get()));
        rejects("output_port_without_camera", "multiblock.collision.output_port_no_camera", ANYWHERE,
                e -> e.set(2, 2, 2, block("particle_beam")));
        rejects("blocked_output_corridor", "multiblock.collision.wrong_corridor", at(2, 2, 1), e -> e.remove(2, 2, 1));
        rejects("no_cameras", "multiblock.collision.camera_count", controller,
                e -> e.replaceAll("target_chamber_camera", block("particle_beam")));
        rejects("beam_gap", "multiblock.collision.wrong_beam", at(8, 2, 2), e -> e.remove(8, 2, 2));
        rejects("foreign_interior_block", "multiblock.collision.wrong_inner", at(8, 1, 1), e -> e.set(8, 1, 1, stone()));
        rejects("extra_layer", "multiblock.discovery.expected_collision_box", controller,
                e -> e.set(8, 5, 4, block("target_chamber_casing")));
    }

    private void kugelblitz() {
        machine = Machine.KUGELBLITZ_CHAMBER;
        rejects("missing_concentrator", "multiblock.kugelblitz.center_not_found", at(9, 2, 5), e -> e.remove(5, 0, 5));
        rejects("foreign_wall_block", "multiblock.kugelblitz.wrong_wall", at(3, 0, 3), e -> e.set(3, 0, 3, stone()));
        rejects("asymmetric_walls", "multiblock.kugelblitz.asymmetric_walls", at(3, 0, 3),
                e -> e.set(3, 0, 3, block("event_horizon_stabilizer")));
        rejects("missing_frame", "multiblock.kugelblitz.wrong_frame", at(3, 1, 2), e -> e.remove(3, 1, 2));
        rejects("missing_corner", "multiblock.kugelblitz.wrong_corner", at(2, 2, 2), e -> e.remove(2, 2, 2));
        rejects("foreign_interior_block", "multiblock.kugelblitz.wrong_inner", at(5, 5, 5), e -> e.set(5, 5, 5, stone()));
        rejects("second_terminal", "multiblock.validation.extra_controller", at(9, 2, 3),
                e -> e.set(9, 2, 3, block("chamber_terminal", Direction.EAST)));
    }

    /** One mistake in the reference layout: exact error, then recovery after the repair. */
    private void rejects(String name, String key, @Nullable BlockPos position, Consumer<Edits> mistake) {
        Machine tested = machine;
        add(name, helper -> {
            loadSurroundings(helper);
            var site = MultiblockSite.build(helper, tested.layout(helper.getLevel()));
            var edits = new Edits(site.layout);
            mistake.accept(edits);
            helper.startSequence()
                    .thenWaitUntil(site::assertFormed)
                    .thenExecute(() -> site.edit(edits.blocks))
                    .thenWaitUntil(() -> site.assertInvalid(key, position))
                    .thenExecuteFor(RECHECK_TICKS, () -> site.check(!site.instance().formed, "Formed with a mistake"))
                    .thenWaitUntil(() -> site.assertInvalid(key, position))
                    .thenExecute(() -> edits.blocks.keySet().forEach(site::restore))
                    .thenWaitUntil(site::assertFormed)
                    .thenSucceed();
        });
    }

    private void neverForms(String name, String key, Supplier<MultiblockLayout> layout) {
        add(name, helper -> {
            loadSurroundings(helper);
            var site = MultiblockSite.build(helper, layout.get());
            helper.startSequence()
                    .thenWaitUntil(() -> site.assertInvalid(key, site.layout.controller()))
                    .thenExecuteFor(RECHECK_TICKS, () -> site.check(!site.instance().formed, "Formed with illegal dimensions"))
                    .thenWaitUntil(() -> site.assertInvalid(key, site.layout.controller()))
                    .thenSucceed();
        });
    }

    private void add(String name, Consumer<GameTestHelper> run) {
        tests.add(arena("multiblock/" + machine.id() + "/rejects/" + name, TICKS, Environment.MULTIBLOCK, run));
    }

    /**
     * Size discovery probes up to one maximum structure size past the controller. Unloaded chunks there would turn a
     * definite error into "waiting", so load what a nearby player would.
     */
    private static void loadSurroundings(GameTestHelper helper) {
        BlockPos min = helper.absolutePos(BlockPos.ZERO).offset(-16, 0, -16);
        BlockPos max = helper.absolutePos(new BlockPos(GameTestCase.ARENA_SIZE, 0, GameTestCase.ARENA_SIZE)).offset(16, 0, 16);
        for (int x = SectionPos.blockToSectionCoord(min.getX()); x <= SectionPos.blockToSectionCoord(max.getX()); x++) {
            for (int z = SectionPos.blockToSectionCoord(min.getZ()); z <= SectionPos.blockToSectionCoord(max.getZ()); z++) {
                helper.getLevel().setChunkForced(x, z, true);
            }
        }
    }

    private static BlockPos at(int x, int y, int z) {
        return new BlockPos(x, y, z);
    }

    private static BlockState stone() {
        return Blocks.STONE.defaultBlockState();
    }
}
