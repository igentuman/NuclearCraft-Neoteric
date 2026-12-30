package igentuman.nc.handler.energy;

import igentuman.nc.api.ILongEnergyStorage;
import igentuman.nc.block_entity.GlobalBlockEntity;
import igentuman.nc.block_entity.MultiblockControllerBE;
import igentuman.nc.block_entity.MultiblockPortBE;
import igentuman.nc.block_entity.UniversalProcessorBE;
import igentuman.nc.block_entity.energy.AbstractEnergyBE;
import igentuman.nc.block_entity.fission.FissionPortBE;
import igentuman.nc.block_entity.fusion.FusionCoreProxyBE;
import igentuman.nc.block_entity.fusion.FusionReactorControllerBE;
import igentuman.nc.block_entity.kugelblitz.ChamberPortBE;
import igentuman.nc.block_entity.kugelblitz.EXPLProxyBE;
import igentuman.nc.block_entity.pipe.PipeConnectorBE;
import igentuman.nc.block_entity.storage.BatteryBE;
import igentuman.nc.block_entity.turbine.TurbinePortBE;
import igentuman.nc.compat.mi.GrandPowerBridge;
import igentuman.nc.compat.mi.ModernIndustrializationBridge;
import igentuman.nc.config.ElectricalConfig;
import igentuman.nc.handler.energy.ElectricalPolicy.Tier;
import igentuman.nc.item.HEVItem;
import igentuman.nc.item.QNPItem;
import igentuman.nc.item.ResoniteCrystalItem;
import igentuman.nc.network.PacketElectricalPolicy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiFunction;
import java.util.function.Function;

public final class ElectricalAccess {
    public static final ILongEnergyStorage INERT = new ILongEnergyStorage() {
        @Override public long receiveEnergyL(long amount, boolean simulate) { return 0; }
        @Override public long extractEnergyL(long amount, boolean simulate) { return 0; }
        @Override public long getEnergyStoredL() { return 0; }
        @Override public long getMaxEnergyStoredL() { return 0; }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return false; }
    };

    private static volatile ElectricalPolicy server = ElectricalPolicy.FE;
    private static volatile ElectricalPolicy client = ElectricalPolicy.FE;
    private static ElectricalBridge bridge;
    private static boolean miLoaded;
    private static final Map<BlockEntity, TickEnergyBudget> BUDGETS = new WeakHashMap<>();
    private static final Map<BlockEntity, TickEnergyBudget> OUTPUT_BUDGETS = new WeakHashMap<>();
    private static final Map<BlockEntity, TickEnergyBudget> EXPORT_RATES = new WeakHashMap<>();

    private ElectricalAccess() {}

    public static void initialize() {
        miLoaded = ModList.get().isLoaded("modern_industrialization");
        if (miLoaded) bridge = new ModernIndustrializationBridge();
        else if (ModList.get().isLoaded("grandpower")) bridge = new GrandPowerBridge();
    }

    public static void start() {
        server = ElectricalConfig.read(miLoaded, miLoaded ? bridge.ratio() : 10, miLoaded ? bridge.resolveTiers() : List.of());
    }

    public static void refresh(MinecraftServer minecraftServer) {
        var current = server;
        int ratio = miLoaded ? bridge.ratio() : current.fePerEu();
        if (ratio == current.fePerEu()) return;
        server = new ElectricalPolicy(current.mode(), true, ratio,
                current.tiers(), current.overrides(), current.ladder());
        minecraftServer.getPlayerList().getPlayers().forEach(ElectricalAccess::sync);
    }

    public static void stop() {
        server = ElectricalPolicy.FE;
        BUDGETS.clear();
        OUTPUT_BUDGETS.clear();
        EXPORT_RATES.clear();
    }

    public static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new PacketElectricalPolicy(server));
    }

    public static ElectricalPolicy server() { return server; }
    public static ElectricalPolicy display() { return client; }
    public static void display(ElectricalPolicy policy) { client = policy; }
    public static ElectricalBridge bridge() { return bridge; }

    public static void registerBlock(RegisterCapabilitiesEvent event, BlockEntityType<?> type,
                                     BiFunction<BlockEntity, Direction, IEnergyStorage> backing) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type,
                (be, side) -> publicFe(feBlock(be, side, backing)));
        if (bridge != null) bridge.registerBlock(event, type, backing);
    }

    public static void registerItem(RegisterCapabilitiesEvent event, Function<ItemStack, IEnergyStorage> backing,
                                    ItemLike... items) {
        event.registerItem(Capabilities.EnergyStorage.ITEM,
                (stack, ignored) -> publicFe(server.fe() ? backing.apply(stack) : null), items);
        if (bridge != null) bridge.registerItem(event, backing, items);
    }

    public static IEnergyStorage feBlock(BlockEntity block, Direction side,
                                        BiFunction<BlockEntity, Direction, IEnergyStorage> backing) {
        if (!server.fe()) return null;
        var storage = backing.apply(block, side);
        if (storage == null || !scaledOutput(owner(block))) return storage;
        return new ExportView(block, side, backing);
    }

    private record ExportView(BlockEntity block, Direction side,
                              BiFunction<BlockEntity, Direction, IEnergyStorage> backing) implements ILongEnergyStorage {
        private IEnergyStorage storage() {
            if (!server.fe() || block.isRemoved()) return INERT;
            var storage = backing.apply(block, side);
            return storage == null ? INERT : storage;
        }
        @Override public long receiveEnergyL(long amount, boolean simulate) {
            return EnergyUnits.move(storage(), true, amount, simulate);
        }
        @Override public long extractEnergyL(long amount, boolean simulate) {
            long moved = EnergyUnits.move(storage(), false, amount, simulate);
            if (!simulate && moved > 0) recordExport(owner(block), moved);
            return moved;
        }
        @Override public long getEnergyStoredL() { return EnergyUnits.stored(storage()); }
        @Override public long getMaxEnergyStoredL() { return EnergyUnits.capacity(storage()); }
        @Override public boolean canExtract() { return storage().canExtract(); }
        @Override public boolean canReceive() { return storage().canReceive(); }
    }

    private static void recordExport(BlockEntity owner, long amount) {
        if (owner.getLevel() instanceof ServerLevel level) {
            EXPORT_RATES.computeIfAbsent(owner, ignored -> new TickEnergyBudget())
                    .spend(level.getGameTime(), false, amount);
        }
    }

    public static long exportedLastTick(BlockEntity block) {
        var budget = EXPORT_RATES.get(block);
        return budget == null || block.getLevel() == null ? 0
                : budget.extractedLastTick(block.getLevel().getGameTime());
    }

    private static IEnergyStorage publicFe(IEnergyStorage storage) {
        return storage == null && bridge != null ? INERT : storage;
    }

    public static IEnergyStorage internalItem(ItemStack stack) {
        return switch (stack.getItem()) {
            case QNPItem item -> QNPItem.getEnergy(stack);
            case HEVItem item -> HEVItem.getEnergy(stack);
            case ResoniteCrystalItem item -> ResoniteCrystalItem.energyStorage(stack);
            default -> null;
        };
    }

    public static BlockEntity owner(BlockEntity block) {
        if (block instanceof MultiblockPortBE port) {
            var controller = port.controller();
            if (controller != null) return controller;
        }
        if (block instanceof EXPLProxyBE proxy) {
            var core = proxy.getCoreBE();
            if (core != null) return core;
        }
        return block;
    }

    public static boolean outputPort(BlockEntity block) {
        return block instanceof FissionPortBE || block instanceof FusionCoreProxyBE || block instanceof TurbinePortBE;
    }

    public static boolean scaledOutput(BlockEntity block) {
        return block instanceof MultiblockControllerBE controller
                && switch (controller.name) {
                    case "fission_reactor_controller", "fusion_reactor_core", "turbine_controller" -> true;
                    default -> false;
                };
    }

    private static Tier minimumTier(ElectricalPolicy policy, BlockEntity block) {
        // The controller can be outside the client's loaded chunks when a port menu is open.
        if (block instanceof MultiblockPortBE port) {
            Tier minimum = switch (port) {
                case FissionPortBE ignored -> policy.tier("reactor", "fission_reactor_controller");
                case TurbinePortBE ignored -> policy.tier("turbine", "turbine_controller");
                case ChamberPortBE ignored -> policy.tier("kugelblitz", "chamber_terminal");
                default -> null;
            };
            return minimum == null ? null : policy.overrides().getOrDefault(port.name, minimum);
        }
        return block instanceof FusionReactorControllerBE core ? policy.tier("reactor", core.name) : null;
    }

    public static List<Tier> tierChoices(ElectricalPolicy policy, BlockEntity block) {
        Tier minimum = minimumTier(policy, block);
        return policy.eu() && minimum != null ? policy.choices(minimum) : List.of();
    }

    public static boolean selectTier(BlockEntity block, int index) {
        if (block == null || block.isRemoved() || !(block.getLevel() instanceof ServerLevel level)) return false;
        var choices = tierChoices(server, block);
        if (index < 0 || index >= choices.size()) return false;
        Tier selected = choices.get(index);
        if (selected.equals(tier(server, block))) return false;
        if (block instanceof MultiblockPortBE port) {
            port.selectedEuTier = selected.id();
        } else if (block instanceof FusionReactorControllerBE core) {
            core.selectedEuTier = selected.id();
            core.refreshProxyConnections(level);
        }
        block.setChanged();
        var pos = block.getBlockPos();
        var state = block.getBlockState();
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        level.invalidateCapabilities(pos);
        level.updateNeighborsAt(pos, state.getBlock());
        return true;
    }

    public static Tier tier(ElectricalPolicy policy, BlockEntity block) {
        return tier(policy, block, owner(block));
    }

    private static Tier tier(ElectricalPolicy policy, BlockEntity block, BlockEntity owner) {
        if (block instanceof MultiblockPortBE port) {
            Tier minimum = minimumTier(policy, port);
            if (minimum != null) return policy.selected(minimum, port.selectedEuTier);
        }
        if (owner instanceof FusionReactorControllerBE core) {
            return policy.selected(minimumTier(policy, core), core.selectedEuTier);
        }
        if (owner instanceof PipeConnectorBE) return policy.tier("pipe", "pipe_connector");
        if (!(owner instanceof GlobalBlockEntity global)) {
            return policy.tier("engineers_crafter", "engineers_crafting_table");
        }
        String id = global.name;
        if (global instanceof UniversalProcessorBE processor) {
            return policy.processorTier(id, processor.energyUpgradeCount());
        }
        String family;
        if (global instanceof AbstractEnergyBE) family = "generator";
        else if (global instanceof BatteryBE) family = "battery";
        else if (id.startsWith("fission_") || id.startsWith("fusion_")) family = "reactor";
        else if (id.startsWith("turbine_")) family = "turbine";
        else if (id.contains("accelerator") || id.startsWith("beam_diverter")) family = "accelerator";
        else if (id.startsWith("heat_exchanger")) family = "heat_exchanger";
        else if (id.startsWith("expl")) family = "expl";
        else if (id.equals("chamber_terminal") || id.equals("chamber_port")) family = "kugelblitz";
        else if (id.contains("chamber")) family = "particle_chamber";
        else family = "charging_station";
        return policy.tier(family, id);
    }

    public static boolean usable(BlockEntity block, BlockEntity owner, IEnergyStorage raw, boolean receive) {
        if (raw == null || block.isRemoved() || owner.isRemoved()) return false;
        if (block instanceof MultiblockPortBE
                && (!(owner instanceof MultiblockControllerBE controller) || !controller.structureFormed())) return false;
        if (!receive && scaledOutput(owner) && !outputPort(block)) return false;
        return receive ? raw.canReceive() : raw.canExtract();
    }

    public static long blockTransfer(BlockEntity block, BlockEntity owner, IEnergyStorage raw, boolean receive,
                                     long request, boolean simulate, ElectricalPolicy policy) {
        if (request <= 0 || !usable(block, owner, raw, receive) || !(block.getLevel() instanceof ServerLevel level)) return 0;
        long limit = tier(policy, block, owner).limit();
        long tick = level.getGameTime();
        TickEnergyBudget budget = BUDGETS.computeIfAbsent(receive || !outputPort(block) ? owner : block, ignored -> new TickEnergyBudget());
        long allowed = budget.remaining(tick, receive, limit);
        TickEnergyBudget aggregate = null;
        if (!receive && scaledOutput(owner) && raw instanceof LargeEnergyStorage large) {
            aggregate = OUTPUT_BUDGETS.computeIfAbsent(owner, ignored -> new TickEnergyBudget());
            long remainingFe = aggregate.remaining(tick, false, large.extractionLimit());
            allowed = Math.min(allowed, remainingFe / policy.fePerEu());
        }
        long moved = EnergyUnits.convert(raw, receive, Math.min(request, allowed), policy.fePerEu(), simulate);
        if (!simulate && moved > 0) {
            budget.spend(tick, receive, moved);
            if (aggregate != null) {
                long fe = moved * policy.fePerEu();
                aggregate.spend(tick, false, fe);
                recordExport(owner, fe);
            }
        }
        return moved;
    }

    public static ILongEnergyStorage euBlock(ServerLevel level, BlockPos pos, Direction side, ElectricalPolicy.Tier tier) {
        return server.eu() && level.hasChunkAt(pos) ? bridge.block(level, pos, side, tier) : null;
    }

    public static ILongEnergyStorage euItem(ItemStack stack) {
        return server.eu() ? bridge.item(stack) : null;
    }
}
