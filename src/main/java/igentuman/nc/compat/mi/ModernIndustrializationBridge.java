package igentuman.nc.compat.mi;

import aztech.modern_industrialization.api.energy.CableTier;
import aztech.modern_industrialization.api.energy.EnergyApi;
import aztech.modern_industrialization.api.energy.MIEnergyStorage;
import aztech.modern_industrialization.config.MIServerConfig;
import aztech.modern_industrialization.pipes.MIPipes;
import aztech.modern_industrialization.pipes.impl.PipeBlockEntity;
import dev.technici4n.grandpower.api.ILongEnergyStorage;
import igentuman.nc.block_entity.pipe.PipeConnectorBE;
import igentuman.nc.handler.energy.ElectricalAccess;
import igentuman.nc.handler.energy.ElectricalPolicy.Tier;
import igentuman.nc.handler.energy.EnergyUnits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.LevelAccessor;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

public final class ModernIndustrializationBridge extends GrandPowerBridge {
    private static final ILongEnergyStorage INERT_ITEM = new LongView(ElectricalAccess.INERT);
    private static final String WRAPPED_FE = EnergyApi.class.getName() + "$WrappedExternalStorage";
    private static final String INSERT_ONLY_FE = EnergyApi.class.getName() + "$InsertOnlyExternalStorage";

    @Override
    public List<Tier> resolveTiers() {
        return CableTier.allTiers().stream()
                .map(cable -> new Tier(cable.name, cable.shortEnglishName, cable.getMaxTransfer()))
                .filter(tier -> tier.limit() > 0)
                .toList();
    }

    @Override
    public int ratio() {
        return MIServerConfig.INSTANCE.forgeEnergyPerEu.get();
    }

    @Override
    public void registerBlock(RegisterCapabilitiesEvent event, BlockEntityType<?> type,
                              BiFunction<BlockEntity, Direction, IEnergyStorage> backing) {
        super.registerBlock(event, type, backing);
        event.registerBlockEntity(EnergyApi.SIDED, type, (be, side) ->
                ElectricalAccess.server().eu() ? new BlockView(be, side, backing) : EnergyApi.EMPTY);
    }

    @Override
    public void registerItem(RegisterCapabilitiesEvent event, Function<ItemStack, IEnergyStorage> backing, ItemLike... items) {
        super.registerItem(event, backing, items);
        event.registerItem(EnergyApi.ITEM, (stack, ignored) ->
                ElectricalAccess.server().eu() ? new ItemView(backing.apply(stack)) : INERT_ITEM, items);
    }

    @Override
    public igentuman.nc.api.ILongEnergyStorage block(ServerLevel level, BlockPos pos, Direction side, Tier tier) {
        if (!NativeEuEndpoints.block(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()))) return null;
        return blockView(level.getCapability(EnergyApi.SIDED, pos, side), tier);
    }

    @Override
    public Supplier<igentuman.nc.api.ILongEnergyStorage> cacheBlock(ServerLevel level, BlockPos pos, Direction side, Tier tier,
                                                                    BooleanSupplier valid) {
        CableTier cable = CableTier.getTier(tier.id());
        var cache = BlockCapabilityCache.create(EnergyApi.SIDED, level, pos, side, valid, () -> {});
        return new Supplier<>() {
            private Block lastBlock;
            private boolean nativeBlock;
            private MIEnergyStorage last;
            private ExternalView view;

            @Override
            public igentuman.nc.api.ILongEnergyStorage get() {
                if (!level.hasChunkAt(pos)) return null;
                Block block = level.getBlockState(pos).getBlock();
                if (block != lastBlock) {
                    lastBlock = block;
                    nativeBlock = NativeEuEndpoints.block(BuiltInRegistries.BLOCK.getKey(block));
                }
                if (!nativeBlock) return null;
                MIEnergyStorage storage = cache.getCapability();
                if (storage != last) {
                    last = storage;
                    view = nativeStorage(storage) ? new ExternalView(storage) : null;
                }
                return view != null && storage.canConnect(cable) ? view : null;
            }
        };
    }

    @Override
    public boolean cableMatches(LevelAccessor level, BlockPos pos, Tier tier) {
        if (!(level.getBlockEntity(pos) instanceof PipeBlockEntity pipe)) return false;
        for (var part : pipe.getPartShapes()) {
            CableTier cable = MIPipes.ELECTRICITY_PIPE_TIER.get(part.type);
            if (cable != null && cable.name.equals(tier.id())) return true;
        }
        return false;
    }

    private boolean matches(MIEnergyStorage storage, Tier tier) {
        return nativeStorage(storage) && (tier == null || storage.canConnect(CableTier.getTier(tier.id())));
    }

    private ExternalView blockView(MIEnergyStorage storage, Tier tier) {
        return matches(storage, tier) ? new ExternalView(storage) : null;
    }

    @Override
    public igentuman.nc.api.ILongEnergyStorage item(ItemStack stack) {
        if (!NativeEuEndpoints.item(BuiltInRegistries.ITEM.getKey(stack.getItem()))) return null;
        ILongEnergyStorage storage = stack.getCapability(EnergyApi.ITEM);
        return nativeStorage(storage) ? new ExternalView(storage) : null;
    }

    private static boolean nativeStorage(ILongEnergyStorage storage) {
        if (storage == null || storage == EnergyApi.EMPTY || storage == INERT_ITEM) return false;
        String implementation = storage.getClass().getName();
        return !implementation.equals(WRAPPED_FE) && !implementation.equals(INSERT_ONLY_FE);
    }

    private record ExternalView(ILongEnergyStorage storage) implements igentuman.nc.api.ILongEnergyStorage {
        @Override public long receiveEnergyL(long amount, boolean simulate) { return storage.receive(amount, simulate); }
        @Override public long extractEnergyL(long amount, boolean simulate) { return storage.extract(amount, simulate); }
        @Override public long getEnergyStoredL() { return storage.getAmount(); }
        @Override public long getMaxEnergyStoredL() { return storage.getCapacity(); }
        @Override public boolean canExtract() { return storage.canExtract(); }
        @Override public boolean canReceive() { return storage.canReceive(); }
    }

    private record ItemView(IEnergyStorage raw) implements ILongEnergyStorage {
        @Override public long receive(long amount, boolean simulate) { return transfer(true, amount, simulate); }
        @Override public long extract(long amount, boolean simulate) { return transfer(false, amount, simulate); }
        @Override public long getAmount() { return EnergyUnits.stored(raw) / ElectricalAccess.server().fePerEu(); }
        @Override public long getCapacity() { return EnergyUnits.capacity(raw) / ElectricalAccess.server().fePerEu(); }
        @Override public boolean canExtract() { return ElectricalAccess.server().eu() && raw.canExtract(); }
        @Override public boolean canReceive() { return ElectricalAccess.server().eu() && raw.canReceive(); }

        private long transfer(boolean receive, long amount, boolean simulate) {
            var policy = ElectricalAccess.server();
            return policy.eu() ? EnergyUnits.convert(raw, receive, amount, policy.fePerEu(), simulate) : 0;
        }
    }

    private record BlockView(BlockEntity block, Direction side,
                             BiFunction<BlockEntity, Direction, IEnergyStorage> backing) implements MIEnergyStorage {
        @Override
        public boolean canConnect(CableTier cable) {
            var policy = ElectricalAccess.server();
            if (cable == null || !policy.eu() || (!canReceive() && !canExtract())) return false;
            return cable.name.equals(ElectricalAccess.tier(policy, block).id());
        }

        @Override public long receive(long amount, boolean simulate) { return transfer(true, amount, simulate); }
        @Override public long extract(long amount, boolean simulate) { return transfer(false, amount, simulate); }
        @Override public long getAmount() { return amount(false); }
        @Override public long getCapacity() { return amount(true); }
        @Override public boolean canExtract() { return usable(false); }
        @Override public boolean canReceive() { return usable(true); }

        private boolean usable(boolean receive) {
            if (!ElectricalAccess.server().eu()) return false;
            if (block instanceof PipeConnectorBE connector) return connector.energyProxyAvailable();
            return ElectricalAccess.usable(block, ElectricalAccess.owner(block), backing.apply(block, side), receive);
        }

        private long amount(boolean capacity) {
            if (!canExtract() && !canReceive()) return 0;
            var raw = backing.apply(block, side);
            if (raw == null || block instanceof PipeConnectorBE) return 0;
            return (capacity ? EnergyUnits.capacity(raw) : EnergyUnits.stored(raw)) / ElectricalAccess.server().fePerEu();
        }

        private long transfer(boolean receive, long amount, boolean simulate) {
            var policy = ElectricalAccess.server();
            if (!policy.eu() || amount <= 0) return 0;
            if (block instanceof PipeConnectorBE connector) {
                return connector.transferEu(side, receive, amount, simulate);
            }
            return ElectricalAccess.blockTransfer(block, ElectricalAccess.owner(block), backing.apply(block, side),
                    receive, amount, simulate, policy);
        }
    }
}
