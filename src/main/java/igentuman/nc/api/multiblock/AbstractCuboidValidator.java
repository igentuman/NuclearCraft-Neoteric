package igentuman.nc.api.multiblock;

import igentuman.nc.block.MultiblockPartBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import static igentuman.nc.NuclearCraft.rl;
import static igentuman.nc.multiblock.MultiblockDebug.step;

public abstract class AbstractCuboidValidator<C extends AbstractMultiblockCache> extends AbstractMultiblockValidator<C> {

    protected abstract boolean resolveBlocks();

    protected abstract int minSize();

    protected abstract int maxSize();

    @Override
    @Nullable
    public StructureSizeRange structureSizeRange() {
        int min = minSize();
        int max = maxSize();
        return min <= max ? StructureSizeRange.cube(min, max) : null;
    }

    protected abstract boolean isController(BlockState state);

    protected abstract boolean isShell(BlockState state);

    protected abstract boolean acceptShell(C cache, BlockPos pos, BlockState state, boolean corner);

    protected abstract boolean acceptInterior(C cache, BlockPos pos, BlockState state);

    @Override
    protected final boolean findBounds(C cache) {
        int max = maxSize();
        int min = minSize();
        BlockPos origin = cache.controllerPos();
        if (!resolveBlocks()) return unresolved(origin);
        step("detecting cuboid bounds from {}", origin);

        int xNeg = scan(cache, origin, Axis.X, -1, max - 1);
        int xPos = scan(cache, origin, Axis.X, 1, max - 1);
        int yNeg = scan(cache, origin, Axis.Y, -1, max - 1);
        int yPos = scan(cache, origin, Axis.Y, 1, max - 1);
        int zNeg = scan(cache, origin, Axis.Z, -1, max - 1);
        int zPos = scan(cache, origin, Axis.Z, 1, max - 1);

        int width = xNeg + 1 + xPos;
        int height = yNeg + 1 + yPos;
        int depth = zNeg + 1 + zPos;

        if (width == 1) {
            int[] probed = probe(cache, origin, Axis.X, max - 1);
            if (probed == null) return missingWall(cache, origin, Axis.X, Axis.Y, yNeg, yPos);
            width = probed[0];
            xNeg = probed[1];
        }
        if (height == 1) {
            int[] probed = probe(cache, origin, Axis.Y, max - 1);
            if (probed == null) return missingWall(cache, origin, Axis.Y, Axis.X, xNeg, xPos);
            height = probed[0];
            yNeg = probed[1];
        }
        if (depth == 1) {
            int[] probed = probe(cache, origin, Axis.Z, max - 1);
            if (probed == null) return missingWall(cache, origin, Axis.Z, Axis.X, xNeg, xPos);
            depth = probed[0];
            zNeg = probed[1];
        }

        if (width < min || width > max || height < min || height > max || depth < min || depth > max) {
            BlockPos gap = width < min ? findGap(cache, origin, Axis.X, xNeg, xPos) : null;
            if (gap == null && height < min) gap = findGap(cache, origin, Axis.Y, yNeg, yPos);
            if (gap == null && depth < min) gap = findGap(cache, origin, Axis.Z, zNeg, zPos);
            if (gap != null) {
                return fail("multiblock.validation.wrong_outer", gap, rl("multiblock_shell"), cache.getBlockState(gap));
            }
            return fail("multiblock.discovery.wrong_size", origin, null, (ResourceLocation) null);
        }
        BlockPos minimum = origin.offset(-xNeg, -yNeg, -zNeg);
        cache.setWorkingBounds(minimum, minimum.offset(width - 1, height - 1, depth - 1));
        return true;
    }

    @Nullable
    private BlockPos findGap(C cache, BlockPos origin, Axis axis, int negative, int positive) {
        for (Axis across : Axis.values()) {
            if (across == axis || !isShell(cache.getBlockState(origin.relative(across, -1)))
                    || !isShell(cache.getBlockState(origin.relative(across, 1)))) continue;
            for (int offset : new int[]{-negative - 1, positive + 1}) {
                BlockPos pos = origin.relative(axis, offset);
                if (isShell(cache.getBlockState(pos.relative(across, -1)))
                        && isShell(cache.getBlockState(pos.relative(across, 1)))) return pos;
            }
        }
        return null;
    }

    private boolean missingWall(C cache, BlockPos origin, Axis axis, Axis across, int negative, int positive) {
        if (negative == 0 || positive == 0) return unresolved(origin);
        BlockPos left = origin.relative(across, -negative);
        BlockPos right = origin.relative(across, positive);
        for (int sign : new int[]{1, -1}) {
            int length = scan(cache, left, axis, sign, maxSize() - 1);
            if (length < minSize() - 1 || length != scan(cache, right, axis, sign, maxSize() - 1)) continue;
            BlockPos gap = origin.relative(axis, sign * length);
            boolean surrounded = true;
            for (Direction side : Direction.values()) {
                if (side.getAxis() != axis && !isShell(cache.getBlockState(gap.relative(side)))) {
                    surrounded = false;
                    break;
                }
            }
            if (surrounded) {
                return fail("multiblock.validation.wrong_outer", gap, rl("multiblock_shell"), cache.getBlockState(gap));
            }
        }
        return unresolved(origin);
    }

    private boolean unresolved(BlockPos origin) {
        return fail("multiblock.validation.dimensions_unresolved", origin, rl("valid_dimensions"),
                (ResourceLocation) null);
    }

    private int scan(C cache, BlockPos origin, Axis axis, int sign, int maxSteps) {
        int count = 0;
        for (int step = 1; step <= maxSteps; step++) {
            BlockPos pos = origin.relative(axis, sign * step);
            if (!isShell(cache.getBlockState(pos))) break;
            count = step;
        }
        return count;
    }

    private int[] probe(C cache, BlockPos origin, Axis axis, int maxSteps) {
        for (int step = 1; step <= maxSteps; step++) {
            if (isShell(cache.getBlockState(origin.relative(axis, step)))) {
                return new int[]{step + 1, 0};
            }
        }
        for (int step = 1; step <= maxSteps; step++) {
            if (isShell(cache.getBlockState(origin.relative(axis, -step)))) {
                return new int[]{step + 1, step};
            }
        }
        return null;
    }

    @Override
    protected final boolean validateShell(C cache) {
        BlockPos min = cache.workingMin();
        BlockPos max = cache.workingMax();
        BlockPos origin = cache.controllerPos();
        step("validating cuboid shell {} -> {}", min, max);
        for (int x = min.getX(); x <= max.getX(); x++) {
            boolean edgeX = x == min.getX() || x == max.getX();
            for (int y = min.getY(); y <= max.getY(); y++) {
                boolean edgeY = y == min.getY() || y == max.getY();
                for (int z = min.getZ(); z <= max.getZ(); z++) {
                    boolean edgeZ = z == min.getZ() || z == max.getZ();
                    if (!edgeX && !edgeY && !edgeZ) continue;
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = cache.getBlockState(pos);
                    if (pos.equals(origin)) {
                        if (!isController(state)) {
                            return fail("multiblock.validation.wrong_controller", pos, rl("multiblock_controller"), state);
                        }
                        continue;
                    }
                    if (isController(state)) {
                        return fail("multiblock.validation.extra_controller", pos, rl("multiblock_shell"), state);
                    }
                    if (!acceptShell(cache, pos, state, edgeX && edgeY && edgeZ)) return false;
                    if (state.getBlock() instanceof MultiblockPartBlock) cache.addWorkingPort(pos);
                }
            }
        }
        return true;
    }

    @Override
    protected final boolean validateInterior(C cache) {
        BlockPos min = cache.workingMin();
        BlockPos max = cache.workingMax();
        for (int x = min.getX() + 1; x < max.getX(); x++) {
            for (int y = min.getY() + 1; y < max.getY(); y++) {
                for (int z = min.getZ() + 1; z < max.getZ(); z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = cache.getBlockState(pos);
                    if (isController(state)) {
                        return fail("multiblock.validation.extra_controller", pos, rl("multiblock_interior"), state);
                    }
                    if (!acceptInterior(cache, pos, state)) return false;
                    if (state.getBlock() instanceof MultiblockPartBlock) cache.addWorkingPort(pos);
                }
            }
        }
        return true;
    }
}
