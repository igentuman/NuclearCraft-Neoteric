package igentuman.nc.block_entity;

import igentuman.nc.handler.energy.BlockEnergyTransfer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public class SteamTurbineBE extends UniversalProcessorBE {

    public SteamTurbineBE(BlockPos pos, BlockState state, String name) {
        super(pos, state, name);
    }

    @Override
    public boolean generatesRecipeEnergy() {
        return true;
    }

    @Override
    public void serverTick() {
        super.serverTick();
        if (level == null || energyStorage == null || !energyStorage.canExtract()) return;
        BlockEnergyTransfer.push(level, worldPosition, energyStorage);
    }
}
