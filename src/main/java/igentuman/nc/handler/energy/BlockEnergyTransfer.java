package igentuman.nc.handler.energy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandlerUtil;

import java.util.function.Predicate;

public final class BlockEnergyTransfer {
    private BlockEnergyTransfer() {}

    public static void push(Level level, BlockPos pos, LargeEnergyStorage source) {
        pushFrom(level, pos, source, source.getEnergyStored(), target -> false);
    }

    public static int pushFrom(Level level, BlockPos pos, LargeEnergyStorage source, int budget,
                               Predicate<BlockPos> internal) {
        for (Direction side : Direction.values()) {
            if (budget <= 0) break;
            BlockPos target = pos.relative(side);
            if (internal.test(target) || !level.hasChunkAt(target)) continue;
            EnergyHandler receiver = level.getCapability(Capabilities.Energy.BLOCK, target, side.getOpposite());
            budget -= EnergyHandlerUtil.move(source, receiver, budget, null);
        }
        return budget;
    }
}
