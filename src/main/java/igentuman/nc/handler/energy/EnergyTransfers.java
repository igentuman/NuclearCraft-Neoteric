package igentuman.nc.handler.energy;

import igentuman.nc.api.ILongEnergyStorage;
import igentuman.nc.api.pipe.PipeEnergyTransfer;
import igentuman.nc.block_entity.pipe.PipeConnectorBE;
import igentuman.nc.block_entity.GlobalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

public final class EnergyTransfers {
    private EnergyTransfers() {}

    public static boolean adjacent(GlobalBlockEntity block, Direction face, boolean receive, long maximumFe) {
        if (!(block.getLevel() instanceof ServerLevel level)) return false;
        BlockPos neighbor = block.getBlockPos().relative(face);
        if (!level.hasChunkAt(neighbor)) return false;
        var policy = ElectricalAccess.server();
        Direction opposite = face.getOpposite();
        var raw = block.getEnergyHandler(face);
        if (!usable(raw, receive)) return false;
        var eu = block.energyNeighbors().get(level, face, true);
        if (usable(eu, !receive)
                && (!(level.getBlockEntity(neighbor) instanceof PipeConnectorBE connector)
                || PipeEnergyTransfer.hasRoute(connector, opposite, !receive))) {
            long available = ElectricalAccess.blockTransfer(block, block, raw, receive,
                    maximumFe / policy.fePerEu(), true, policy);
            long moved = boundedMove(eu, !receive, available, false);
            return ElectricalAccess.blockTransfer(block, block, raw, receive, moved, false, policy) > 0;
        }
        if (!policy.fe()) return false;
        var fe = block.energyNeighbors().get(level, face, false);
        return usable(fe, !receive) && transfer(raw, fe, receive, maximumFe) > 0;
    }

    public static boolean canCharge(ItemStack stack) {
        if (usable(ElectricalAccess.euItem(stack), true)) return true;
        return ElectricalAccess.server().fe() && usable(stack.getCapability(Capabilities.EnergyStorage.ITEM), true);
    }

    public static boolean chargeItem(ItemStack stack, LargeEnergyStorage charger, long maximumFe) {
        var policy = ElectricalAccess.server();
        var eu = ElectricalAccess.euItem(stack);
        if (usable(eu, true)) {
            int ratio = policy.fePerEu();
            long available = EnergyUnits.move(charger, false, maximumFe, true) / ratio;
            long accepted = boundedMove(eu, true, available, false);
            return EnergyUnits.move(charger, false, accepted * ratio, false) > 0;
        }
        if (!policy.fe()) return false;
        var fe = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        return usable(fe, true) && transfer(charger, fe, false, maximumFe) > 0;
    }

    public static boolean chargeTool(ServerLevel level, BlockPos pos, Direction face, IEnergyStorage tool) {
        var policy = ElectricalAccess.server();
        ILongEnergyStorage eu = ElectricalAccess.euBlock(level, pos, face, null);
        if (usable(eu, false)) {
            int ratio = policy.fePerEu();
            long room = EnergyUnits.move(tool, true, Integer.MAX_VALUE, true) / ratio;
            long extracted = boundedMove(eu, false, room, false);
            return EnergyUnits.move(tool, true, extracted * ratio, false) > 0;
        }
        if (!policy.fe()) return false;
        for (Direction side : Direction.values()) {
            if (chargeToolFe(level, pos, side, tool)) return true;
        }
        return chargeToolFe(level, pos, null, tool);
    }

    private static boolean chargeToolFe(ServerLevel level, BlockPos pos, Direction side, IEnergyStorage tool) {
        var fe = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, side);
        return usable(fe, false) && transfer(tool, fe, true, Integer.MAX_VALUE) > 0;
    }

    public static boolean inject(ServerLevel level, BlockPos pos, Direction face, long amountFe) {
        var policy = ElectricalAccess.server();
        var eu = ElectricalAccess.euBlock(level, pos, face, null);
        if (usable(eu, true)) {
            long power = amountFe / policy.fePerEu();
            return power > 0 && EnergyUnits.capacity(eu) - EnergyUnits.stored(eu) >= power
                    && boundedMove(eu, true, power, false) > 0;
        }
        if (!policy.fe()) return false;
        var fe = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, face);
        return usable(fe, true) && EnergyUnits.capacity(fe) - EnergyUnits.stored(fe) >= amountFe
                && boundedMove(fe, true, amountFe, false) > 0;
    }

    private static long transfer(IEnergyStorage local, IEnergyStorage neighbor, boolean receive, long request) {
        // Commit against the foreign handler first and settle the actual result against NCN's local buffer.
        long available = boundedMove(local, receive, request, true);
        long moved = boundedMove(neighbor, !receive, available, false);
        return boundedMove(local, receive, moved, false);
    }

    private static long boundedMove(IEnergyStorage storage, boolean receive, long amount, boolean simulate) {
        return Math.clamp(EnergyUnits.move(storage, receive, amount, simulate), 0, amount);
    }

    private static boolean usable(IEnergyStorage storage, boolean receive) {
        return storage != null && (receive ? storage.canReceive() : storage.canExtract());
    }
}
