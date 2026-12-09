package igentuman.nc.smoke;

import igentuman.nc.block.entity.MultiblockControllerBE;
import igentuman.nc.block.entity.MultiblockPortBE;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

final class MultiblockPortCheck {
    private static final int TEST_ENERGY = 20;

    static boolean isAttached(MultiblockControllerBE controller, MultiblockPortBE port) {
        var reactor = controller.getMultiblock();
        return port != null && !port.isRemoved() && reactor.isFormed()
                && reactor.getPorts().contains(port) && port.getMultiblock() == reactor
                && port.isConnectedToController();
    }

    static boolean canExtractEnergy(MultiblockControllerBE controller, MultiblockPortBE port) {
        var energy = port.getCapability(ForgeCapabilities.ENERGY).orElse(null);
        if (energy == null) {
            return false;
        }
        var storage = controller.energyStorage();
        int before = storage.getEnergyStored();
        storage.addEnergy(TEST_ENERGY);
        try {
            return energy.extractEnergy(TEST_ENERGY, false) == TEST_ENERGY
                    && storage.getEnergyStored() == before;
        } finally {
            storage.setEnergy(before);
        }
    }

    static boolean canReceiveEnergy(MultiblockControllerBE controller, MultiblockPortBE port) {
        var energy = port.getCapability(ForgeCapabilities.ENERGY).orElse(null);
        if (energy == null) {
            return false;
        }
        var storage = controller.energyStorage();
        int before = storage.getEnergyStored();
        try {
            return energy.receiveEnergy(TEST_ENERGY, false) == TEST_ENERGY
                    && storage.getEnergyStored() == before + TEST_ENERGY;
        } finally {
            storage.setEnergy(before);
        }
    }

    private MultiblockPortCheck() {
    }
}
