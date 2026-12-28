package igentuman.nc.gametest.multiblock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

import static igentuman.nc.gametest.multiblock.MultiblockLayout.block;

/** The multiblocks under test: one reference layout per registered machine, plus builders for odd sizes. */
public final class MultiblockLayouts {

    /** Reference layout for each {@code MultiblockRegistry} entry. All but the heat exchanger ship with the mod. */
    public enum Machine {
        FISSION_REACTOR("mbtool_structures/nuclearcraft_fission_reactor.nbt"),
        MOLTEN_SALT_REACTOR("mbtool_structures/molten_salt_reactor.nbt"),
        TURBINE("mbtool_structures/steam_turbine/steam_turbine.nbt"),
        HEAT_EXCHANGER(null),
        FUSION_REACTOR("mbtool_structures/nuclearcraft_fusion_reactor.nbt"),
        LINEAR_ACCELERATOR("mbtool_structures/linear_accelerator.nbt"),
        RING_ACCELERATOR("mbtool_structures/ring_accelerator.nbt"),
        BEAM_DIVERTER("mbtool_structures/beam_diverter.nbt"),
        TARGET_CHAMBER("mbtool_structures/target_chamber.nbt"),
        DECAY_CHAMBER("mbtool_structures/decay_chamber.nbt"),
        COLLISION_CHAMBER("mbtool_structures/collision_chamber.nbt"),
        KUGELBLITZ_CHAMBER("mbtool_structures/nuclearcraft_kugelblitz_chamber.nbt");

        private final String template;

        Machine(String template) {
            this.template = template;
        }

        /** Name in {@code MultiblockRegistry}. */
        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public MultiblockLayout layout(ServerLevel level) {
            return template == null ? heatExchanger(5, 5, 5) : MultiblockLayout.template(level, template);
        }
    }

    private MultiblockLayouts() {}

    /** Glass box with the controller in the middle of the north face and a port in the middle of the west face. */
    public static MultiblockLayout fission(int width, int height, int depth, Function<BlockPos, BlockState> interior) {
        BlockPos controller = new BlockPos(width / 2, height / 2, 0);
        BlockPos port = new BlockPos(0, height / 2, depth / 2);
        BlockState casing = block("fission_reactor_casing");
        return MultiblockLayout.box(width, height, depth, pos -> pos.equals(controller)
                ? block("fission_reactor_controller", Direction.NORTH)
                : pos.equals(port) ? block("fission_reactor_port") : casing, interior);
    }

    public static MultiblockLayout hollowFission(int width, int height, int depth) {
        return fission(width, height, depth, pos -> null);
    }

    public static MultiblockLayout moltenSalt(int width, int height, int depth) {
        BlockPos controller = new BlockPos(width / 2, height / 2, 0);
        BlockPos port = new BlockPos(0, height / 2, depth / 2);
        return MultiblockLayout.box(width, height, depth, pos -> pos.equals(controller)
                ? block("msr_controller", Direction.NORTH)
                : pos.equals(port) ? block("msr_port") : block("fission_reactor_casing"), pos -> block("msr_fuel_cell"));
    }

    public static MultiblockLayout heatExchanger(int width, int height, int depth) {
        BlockPos controller = new BlockPos(width / 2, height / 2, 0);
        BlockPos hot = new BlockPos(0, height / 2, depth / 2);
        BlockPos cold = new BlockPos(width - 1, height / 2, depth / 2);
        BlockPos radiator = new BlockPos(width / 2, height - 1, depth / 2);
        return MultiblockLayout.box(width, height, depth, pos -> {
            if (pos.equals(controller)) return block("heat_exchanger_controller", Direction.NORTH);
            if (pos.equals(hot)) return block("heat_exchanger_hot_coolant_port");
            if (pos.equals(cold)) return block("heat_exchanger_cold_coolant_port");
            return block(pos.equals(radiator) ? "heat_exchanger_radiator" : "heat_exchanger_casing");
        }, pos -> block("heat_exchanger"));
    }

    /** Turbine along the X axis with a full rotor, one blade per direction and magnesium coils around the bearings. */
    public static MultiblockLayout turbine(int length, int height, int depth) {
        int y = height / 2;
        int z = depth / 2;
        BlockPos controller = new BlockPos(length / 2, 1, 0);
        BlockPos port = new BlockPos(length / 2, 1, depth - 1);
        return MultiblockLayout.box(length, height, depth, pos -> {
            if (pos.equals(controller)) return block("turbine_controller", Direction.NORTH);
            if (pos.equals(port)) return block("turbine_port");
            int distance = Math.abs(pos.getY() - y) + Math.abs(pos.getZ() - z);
            boolean end = pos.getX() == 0 || pos.getX() == length - 1;
            if (end && distance == 0) return block("turbine_bearing");
            return block(end && distance == 1 ? "turbine_magnesium_coil" : "turbine_casing");
        }, pos -> {
            int dy = pos.getY() - y;
            int dz = pos.getZ() - z;
            if (dy == 0 && dz == 0) return block("turbine_rotor_shaft", Direction.EAST);
            if (Math.abs(dy) + Math.abs(dz) != 1) return null;
            return block("turbine_basic_rotor_blade", Direction.getApproximateNearest(0, dy, dz));
        });
    }

    /** Beam tube along the X axis: beam ports on both ends, one dipole, controller on the north side at x = 2. */
    public static MultiblockLayout linearAccelerator(int length) {
        BlockPos controller = new BlockPos(2, 1, 0);
        BlockPos port = new BlockPos(length - 2, 1, 0);
        BlockPos input = new BlockPos(0, 2, 2);
        BlockPos output = new BlockPos(length - 1, 2, 2);
        return MultiblockLayout.box(length, 5, 5, pos -> {
            if (pos.equals(controller)) return block("linear_accelerator_controller", Direction.NORTH);
            if (pos.equals(port)) return block("accelerator_port", Direction.NORTH);
            if (pos.equals(input)) return block("accelerator_beam_port", Direction.WEST);
            if (pos.equals(output)) return block("accelerator_beam_port", Direction.EAST);
            return block("accelerator_casing");
        }, pos -> {
            if (pos.getY() == 2 && pos.getZ() == 2) return block("particle_beam");
            return pos.getX() == 1 && pos.getZ() == 2 ? block("basic_electromagnet") : null;
        });
    }

    /** Square ring with yoke-filled corners, basic corner dipoles and beam ports in the north and south walls. */
    public static MultiblockLayout ringAccelerator(int side) {
        int last = side - 1;
        BlockState yoke = block("electromagnet_yoke");
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        for (BlockPos cursor : BlockPos.betweenClosed(0, 0, 0, last, 4, last)) {
            int x = Math.min(cursor.getX(), last - cursor.getX());
            int z = Math.min(cursor.getZ(), last - cursor.getZ());
            if (x > 4 && z > 4) continue;
            int y = cursor.getY();
            boolean corner = x <= 4 && z <= 4;
            boolean inside = y > 0 && y < 4 && x > 0 && z > 0 && (corner || Math.min(x, z) < 4);
            BlockState state;
            if (!inside) state = block("accelerator_casing");
            else if (y == 2 && Math.min(x, z) == 2) state = block("particle_beam");
            else if (x == 2 && z == 2) state = block("basic_electromagnet");
            else state = x < 4 && z < 4 ? yoke : null;
            if (state != null) blocks.put(cursor.immutable(), state);
        }
        blocks.put(new BlockPos(side / 2, 1, 0), block("ring_accelerator_controller", Direction.NORTH));
        blocks.put(new BlockPos(side / 2 + 1, 1, 0), block("accelerator_port", Direction.NORTH));
        blocks.put(new BlockPos(2, 2, 0), block("accelerator_beam_port", Direction.NORTH));
        blocks.put(new BlockPos(2, 2, last), block("accelerator_beam_port", Direction.SOUTH));
        return new MultiblockLayout(new Vec3i(side, 5, side), blocks);
    }
}
