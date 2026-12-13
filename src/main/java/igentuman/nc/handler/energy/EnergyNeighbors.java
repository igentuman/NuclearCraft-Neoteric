package igentuman.nc.handler.energy;

import igentuman.nc.api.ILongEnergyStorage;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.function.Supplier;

public final class EnergyNeighbors {
    private final BlockEntity owner;
    private final Neighbor[] faces = new Neighbor[6];

    public EnergyNeighbors(BlockEntity owner) {
        this.owner = owner;
    }

    public IEnergyStorage get(ServerLevel level, Direction face, boolean eu) {
        var policy = ElectricalAccess.server();
        if (eu ? !policy.eu() : !policy.fe()) return null;
        var pos = owner.getBlockPos().relative(face);
        if (!level.hasChunkAt(pos)) return null;
        int index = face.get3DDataValue();
        Neighbor neighbor = faces[index];
        if (neighbor == null) {
            neighbor = new Neighbor();
            faces[index] = neighbor;
        }
        Direction opposite = face.getOpposite();
        if (eu) {
            var tier = ElectricalAccess.tier(policy, owner);
            if (neighbor.eu == null || neighbor.tier != tier) {
                neighbor.eu = ElectricalAccess.bridge().cacheBlock(level, pos, opposite, tier, () -> !owner.isRemoved());
                neighbor.tier = tier;
            }
            return neighbor.eu.get();
        }
        if (neighbor.fe == null) {
            neighbor.fe = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, level, pos, opposite,
                    () -> !owner.isRemoved(), () -> {});
        }
        return neighbor.fe.getCapability();
    }

    private static final class Neighbor {
        BlockCapabilityCache<IEnergyStorage, Direction> fe;
        Supplier<ILongEnergyStorage> eu;
        ElectricalPolicy.Tier tier;
    }
}
