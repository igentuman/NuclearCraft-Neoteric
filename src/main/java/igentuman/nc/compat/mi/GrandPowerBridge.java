package igentuman.nc.compat.mi;

import dev.technici4n.grandpower.api.ILongEnergyStorage;
import igentuman.nc.handler.energy.ElectricalAccess;
import igentuman.nc.handler.energy.ElectricalBridge;
import igentuman.nc.handler.energy.EnergyUnits;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.function.BiFunction;
import java.util.function.Function;

public class GrandPowerBridge implements ElectricalBridge {
    private static final ILongEnergyStorage INERT = new LongView(ElectricalAccess.INERT);

    @Override
    public void registerBlock(RegisterCapabilitiesEvent event, BlockEntityType<?> type,
                              BiFunction<BlockEntity, Direction, IEnergyStorage> backing) {
        event.registerBlockEntity(ILongEnergyStorage.BLOCK, type,
                (be, side) -> feView(ElectricalAccess.feBlock(be, side, backing)));
    }

    @Override
    public void registerItem(RegisterCapabilitiesEvent event, Function<ItemStack, IEnergyStorage> backing, ItemLike... items) {
        event.registerItem(ILongEnergyStorage.ITEM,
                (stack, ignored) -> feView(ElectricalAccess.server().fe() ? backing.apply(stack) : null), items);
    }

    private static ILongEnergyStorage feView(IEnergyStorage storage) {
        return storage == null ? INERT : new LongView(storage);
    }

    protected record LongView(IEnergyStorage storage) implements ILongEnergyStorage {
        @Override public long receive(long amount, boolean simulate) { return EnergyUnits.move(storage, true, amount, simulate); }
        @Override public long extract(long amount, boolean simulate) { return EnergyUnits.move(storage, false, amount, simulate); }
        @Override public long getAmount() { return EnergyUnits.stored(storage); }
        @Override public long getCapacity() { return EnergyUnits.capacity(storage); }
        @Override public boolean canExtract() { return storage.canExtract(); }
        @Override public boolean canReceive() { return storage.canReceive(); }
    }
}
