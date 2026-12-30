package igentuman.nc.handler.energy;

import igentuman.nc.api.ILongEnergyStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

public interface ElectricalBridge {
    void registerBlock(RegisterCapabilitiesEvent event, BlockEntityType<?> type,
                       BiFunction<BlockEntity, Direction, IEnergyStorage> backing);
    void registerItem(RegisterCapabilitiesEvent event, Function<ItemStack, IEnergyStorage> backing, ItemLike... items);

    default int ratio() { return 10; }
    default List<ElectricalPolicy.Tier> resolveTiers() { return List.of(); }
    default boolean cableMatches(LevelAccessor level, BlockPos pos, ElectricalPolicy.Tier tier) { return false; }
    default Supplier<ILongEnergyStorage> cacheBlock(ServerLevel level, BlockPos pos, Direction side,
                                                      ElectricalPolicy.Tier tier, BooleanSupplier valid) {
        return () -> null;
    }
    default ILongEnergyStorage block(ServerLevel level, BlockPos pos, Direction side, ElectricalPolicy.Tier tier) { return null; }
    default ILongEnergyStorage item(ItemStack stack) { return null; }
}
