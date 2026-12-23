package igentuman.nc.api.multiblock;

import igentuman.nc.block_entity.MultiblockControllerBE;
import igentuman.nc.block_entity.MultiblockPortBE;
import igentuman.nc.handler.energy.BlockEnergyTransfer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.function.Predicate;

public abstract class AbstractMultiblockLogic<C extends AbstractMultiblockCache> implements IMultiblockLogic {

    public void onFormed(ServerLevel level, BlockPos controllerPos, C cache) {
        linkPorts(level, controllerPos, cache.ports());
    }

    public void onBroken(ServerLevel level, BlockPos controllerPos, C cache) {
        unlinkPorts(level, controllerPos, cache.ports());
        resetRuntime();
    }

    public void onPortsChanged(ServerLevel level, BlockPos controllerPos, C cache, Set<Long> removed) {
        unlinkPorts(level, controllerPos, removed);
        linkPorts(level, controllerPos, cache.ports());
    }

    public void tickServer(ServerLevel level, BlockPos controllerPos, C cache) {
    }

    protected final void pushEnergy(ServerLevel level, MultiblockControllerBE controller, C cache, long reserve) {
        if (controller.isRemoved() || controller.energyStorage == null) return;
        int budget = controller.energyStorage.getExtractableEnergy(reserve);
        if (budget == 0) return;

        BlockPos origin = controller.getBlockPos();
        Set<Long> ports = cache.ports();
        // Adjacent core proxies can accept FE into the same buffer we are extracting from.
        Predicate<BlockPos> internal = pos -> origin.equals(pos) || ports.contains(pos.asLong());
        budget = BlockEnergyTransfer.pushFrom(level, origin, controller.energyStorage, budget, internal);
        for (long key : ports) {
            if (budget == 0) break;
            BlockPos pos = BlockPos.of(key);
            MultiblockPortBE port = portAt(level, pos);
            if (port == null || port.isRemoved() || !origin.equals(port.getControllerPos())) continue;
            budget = BlockEnergyTransfer.pushFrom(level, pos, controller.energyStorage, budget, internal);
        }
    }

    public void resetRuntime() {
    }

    public void saveRuntime(CompoundTag tag, HolderLookup.Provider registries) {
    }

    public void loadRuntime(CompoundTag tag, HolderLookup.Provider registries) {
    }

    @SuppressWarnings("unchecked")
    public final void onPortsChangedUnchecked(ServerLevel level, BlockPos controllerPos,
                                              AbstractMultiblockCache cache, Set<Long> removed) {
        onPortsChanged(level, controllerPos, (C) cache, removed);
    }

    protected final void linkPorts(ServerLevel level, BlockPos controllerPos, Set<Long> ports) {
        BlockEntity controllerEntity = level.getBlockEntity(controllerPos);
        for (long key : ports) {
            BlockPos pos = BlockPos.of(key);
            MultiblockPortBE port = portAt(level, pos);
            if (port == null) continue;
            port.setControllerPos(controllerPos);
            if (controllerEntity instanceof MultiblockControllerBE controller) {
                port.configureFromController(controller);
            }
        }
    }

    protected final void unlinkPorts(ServerLevel level, BlockPos controllerPos, Set<Long> ports) {
        for (long key : ports) {
            BlockPos pos = BlockPos.of(key);
            MultiblockPortBE port = portAt(level, pos);
            if (port == null || !controllerPos.equals(port.getControllerPos())) continue;
            port.setControllerPos(null);
            port.clearStructureConfiguration();
        }
    }

    @Nullable
    private static MultiblockPortBE portAt(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        BlockEntity be = level.getBlockEntity(pos);
        return be instanceof MultiblockPortBE port ? port : null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public final void onFormed(Level level, BlockPos controllerPos, IMultiblockCache cache) {
        if (level instanceof ServerLevel serverLevel && cache instanceof AbstractMultiblockCache typed) {
            onFormed(serverLevel, controllerPos, (C) typed);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public final void onBroken(Level level, BlockPos controllerPos, IMultiblockCache cache) {
        if (level instanceof ServerLevel serverLevel && cache instanceof AbstractMultiblockCache typed) {
            onBroken(serverLevel, controllerPos, (C) typed);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public final void tickServer(Level level, BlockPos controllerPos, IMultiblockCache cache) {
        if (level instanceof ServerLevel serverLevel && cache instanceof AbstractMultiblockCache typed) {
            tickServer(serverLevel, controllerPos, (C) typed);
        }
    }

    @Override
    public void tickClient(Level level, BlockPos controllerPos) {
    }
}
