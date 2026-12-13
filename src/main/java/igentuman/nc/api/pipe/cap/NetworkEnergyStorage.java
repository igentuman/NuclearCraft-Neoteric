package igentuman.nc.api.pipe.cap;

import igentuman.nc.api.pipe.PipeEnergyTransfer;
import igentuman.nc.block_entity.pipe.PipeConnectorBE;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.energy.IEnergyStorage;

public class NetworkEnergyStorage extends NetworkHandler implements IEnergyStorage {
    public NetworkEnergyStorage(PipeConnectorBE connector, Direction side) {
        super(connector, side);
    }

    @Override public int receiveEnergy(int amount, boolean simulate) {
        return (int) PipeEnergyTransfer.passive(connector, side, true, false, amount, simulate);
    }

    @Override public int extractEnergy(int amount, boolean simulate) {
        return (int) PipeEnergyTransfer.passive(connector, side, false, false, amount, simulate);
    }

    @Override public int getEnergyStored() { return 0; }
    @Override public int getMaxEnergyStored() { return Integer.MAX_VALUE; }
    @Override public boolean canExtract() { return connector.energyProxyAvailable(); }
    @Override public boolean canReceive() { return connector.energyProxyAvailable(); }
}
