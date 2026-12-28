package igentuman.nc.multiblock;

import igentuman.nc.api.multiblock.AbstractMultiblockValidator.Result;
import igentuman.nc.api.multiblock.StructureSizeRange;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Client feedback for the last completed validation. Only sent in controller update tags. */
public record MultiblockFailure(String key, @Nullable BlockPos position, @Nullable ResourceLocation expected,
                                @Nullable ResourceLocation actual, @Nullable StructureSizeRange sizes) {

    @Nullable
    static MultiblockFailure from(Result result, BlockPos controller, @Nullable StructureSizeRange sizes) {
        if (result.valid()) return null;
        String key = result.errorKey() == null ? "multiblock.validation.invalid" : result.errorKey();
        boolean sizeError = key.startsWith("multiblock.discovery.expected_") || key.endsWith(".wrong_size")
                || key.endsWith(".too_large") || key.endsWith(".dimensions_unresolved")
                || key.endsWith(".size_unresolved") || key.endsWith(".wrong_proportions");
        BlockPos pos = result.errorPos();
        // Layout checks use the controller or chamber center as a placeholder, not a faulty block.
        if ((controller.equals(pos) && (result.actual() == null || sizeError)) || key.endsWith("_count")
                || key.endsWith(".no_valid_detectors") || key.endsWith(".center_not_found")
                || key.endsWith(".unloaded")) {
            pos = null;
        }
        boolean showBlocks = pos != null && !sizeError;
        return new MultiblockFailure(key, pos, showBlocks ? result.expected() : null,
                showBlocks ? result.actual() : null, sizeError ? sizes : null);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("key", key);
        if (position != null) tag.putLong("pos", position.asLong());
        if (expected != null) tag.putString("expected", expected.toString());
        if (actual != null) tag.putString("actual", actual.toString());
        if (sizes != null) {
            Vec3i min = sizes.minimum();
            Vec3i max = sizes.maximum();
            tag.putIntArray("sizes", new int[]{min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ()});
        }
        return tag;
    }

    @Nullable
    public static MultiblockFailure load(CompoundTag tag) {
        if (!tag.contains("key")) return null;
        int[] sizes = tag.getIntArray("sizes");
        return new MultiblockFailure(tag.getString("key"),
                tag.contains("pos") ? BlockPos.of(tag.getLong("pos")) : null,
                tag.contains("expected") ? ResourceLocation.tryParse(tag.getString("expected")) : null,
                tag.contains("actual") ? ResourceLocation.tryParse(tag.getString("actual")) : null,
                sizes.length == 6 ? new StructureSizeRange(new Vec3i(sizes[0], sizes[1], sizes[2]),
                        new Vec3i(sizes[3], sizes[4], sizes[5])) : null);
    }
}
