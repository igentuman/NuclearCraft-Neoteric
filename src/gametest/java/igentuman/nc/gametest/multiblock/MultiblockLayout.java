package igentuman.nc.gametest.multiblock;

import igentuman.nc.block.MultiblockControllerBlock;
import igentuman.nc.block.MultiblockPartBlock;
import igentuman.nc.setup.ModEntries;
import igentuman.nc.util.MultiblockStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

import static igentuman.nc.NuclearCraft.rl;

/** Block states of one multiblock, relative to its minimum corner. Missing positions are air. */
public record MultiblockLayout(Vec3i size, Map<BlockPos, BlockState> blocks) {

    public static final BlockState AIR = Blocks.AIR.defaultBlockState();

    public MultiblockLayout {
        blocks = Map.copyOf(blocks);
    }

    public static BlockState block(String name) {
        return BuiltInRegistries.BLOCK.getOptional(rl(name))
                .orElseThrow(() -> new IllegalArgumentException("Missing block nuclearcraft:" + name)).defaultBlockState();
    }

    public static BlockState block(String name, Direction facing) {
        BlockState state = block(name);
        return state.hasProperty(BlockStateProperties.FACING)
                ? state.setValue(BlockStateProperties.FACING, facing)
                : state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }

    /** Loads a structure shipped with the mod, e.g. {@code mbtool_structures/beam_diverter.nbt}. */
    public static MultiblockLayout template(ServerLevel level, String path) {
        try (var stream = level.getServer().getResourceManager().getResourceOrThrow(rl(path)).open()) {
            CompoundTag nbt = NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());
            int expected = nbt.getListOrEmpty("blocks").size();
            Map<BlockPos, BlockState> parsed = new MultiblockStructure(nbt).getBlocks();
            if (parsed.size() != expected) {
                throw new IllegalArgumentException(path + " references blocks that no longer exist");
            }
            var size = nbt.getListOrEmpty("size");
            Map<BlockPos, BlockState> blocks = new HashMap<>(parsed);
            blocks.values().removeIf(BlockState::isAir);
            return new MultiblockLayout(new Vec3i(size.getIntOr(0, 0), size.getIntOr(1, 0), size.getIntOr(2, 0)), blocks);
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not read " + path, exception);
        }
    }

    /** A box whose shell and interior are chosen per position; {@code null} leaves a position empty. */
    public static MultiblockLayout box(int width, int height, int depth, Function<BlockPos, BlockState> shell,
                                       Function<BlockPos, BlockState> interior) {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        for (BlockPos cursor : BlockPos.betweenClosed(0, 0, 0, width - 1, height - 1, depth - 1)) {
            BlockPos pos = cursor.immutable();
            boolean outer = pos.getX() == 0 || pos.getY() == 0 || pos.getZ() == 0
                    || pos.getX() == width - 1 || pos.getY() == height - 1 || pos.getZ() == depth - 1;
            BlockState state = (outer ? shell : interior).apply(pos);
            if (state != null && !state.isAir()) blocks.put(pos, state);
        }
        return new MultiblockLayout(new Vec3i(width, height, depth), blocks);
    }

    public BlockState state(BlockPos pos) {
        return blocks.getOrDefault(pos, AIR);
    }

    public MultiblockLayout with(Map<BlockPos, BlockState> edits) {
        Map<BlockPos, BlockState> edited = new HashMap<>(blocks);
        edits.forEach((pos, state) -> {
            if (state.isAir()) edited.remove(pos);
            else edited.put(pos, state);
        });
        return new MultiblockLayout(size, edited);
    }

    public MultiblockLayout with(int x, int y, int z, BlockState state) {
        return with(Map.of(new BlockPos(x, y, z), state));
    }

    @SuppressWarnings("deprecation")
    public MultiblockLayout rotated(Rotation rotation) {
        if (rotation == Rotation.NONE) return this;
        boolean swapped = rotation != Rotation.CLOCKWISE_180;
        Map<BlockPos, BlockState> rotated = new HashMap<>();
        blocks.forEach((pos, state) -> rotated.put(rotate(pos, rotation), state.rotate(rotation)));
        return new MultiblockLayout(swapped ? new Vec3i(size.getZ(), size.getY(), size.getX()) : size, rotated);
    }

    public BlockPos rotate(BlockPos pos, Rotation rotation) {
        return switch (rotation) {
            case NONE -> pos;
            case CLOCKWISE_90 -> new BlockPos(size.getZ() - 1 - pos.getZ(), pos.getY(), pos.getX());
            case CLOCKWISE_180 -> new BlockPos(size.getX() - 1 - pos.getX(), pos.getY(), size.getZ() - 1 - pos.getZ());
            case COUNTERCLOCKWISE_90 -> new BlockPos(pos.getZ(), pos.getY(), size.getX() - 1 - pos.getX());
        };
    }

    public BlockPos controller() {
        List<BlockPos> controllers = find(state -> state.getBlock() instanceof MultiblockControllerBlock);
        if (controllers.size() != 1) throw new IllegalStateException("Expected one controller, found " + controllers);
        return controllers.getFirst();
    }

    public List<BlockPos> ports() {
        return find(state -> state.getBlock() instanceof MultiblockPartBlock);
    }

    public List<BlockPos> find(String name) {
        Block block = ModEntries.get(name).block().get();
        return find(state -> state.is(block));
    }

    public List<BlockPos> find(Predicate<BlockState> filter) {
        return blocks.entrySet().stream().filter(entry -> filter.test(entry.getValue())).map(Map.Entry::getKey)
                .sorted(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingInt(BlockPos::getZ)
                        .thenComparingInt(BlockPos::getX)).toList();
    }
}
