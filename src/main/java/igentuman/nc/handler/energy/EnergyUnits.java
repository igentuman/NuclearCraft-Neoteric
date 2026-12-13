package igentuman.nc.handler.energy;

import igentuman.nc.api.ILongEnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;

public final class EnergyUnits {
    private EnergyUnits() {}

    public static long stored(IEnergyStorage storage) {
        return storage instanceof ILongEnergyStorage large ? large.getEnergyStoredL() : storage.getEnergyStored();
    }

    public static long capacity(IEnergyStorage storage) {
        return storage instanceof ILongEnergyStorage large ? large.getMaxEnergyStoredL() : storage.getMaxEnergyStored();
    }

    public static long move(IEnergyStorage storage, boolean receive, long amount, boolean simulate) {
        if (amount <= 0) return 0;
        if (storage instanceof ILongEnergyStorage large) {
            return receive ? large.receiveEnergyL(amount, simulate) : large.extractEnergyL(amount, simulate);
        }
        int bounded = (int) Math.min(Integer.MAX_VALUE, amount);
        return receive ? storage.receiveEnergy(bounded, simulate) : storage.extractEnergy(bounded, simulate);
    }

    public static long convert(IEnergyStorage storage, boolean receive, long requestedEu, int ratio, boolean simulate) {
        long requestFe = Math.clamp(requestedEu, 0, Long.MAX_VALUE / ratio) * ratio;
        long wholeEu = move(storage, receive, requestFe, true) / ratio;
        return simulate ? wholeEu : move(storage, receive, wholeEu * ratio, false) / ratio;
    }
}
