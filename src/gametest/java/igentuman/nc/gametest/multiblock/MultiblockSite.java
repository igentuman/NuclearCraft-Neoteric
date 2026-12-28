package igentuman.nc.gametest.multiblock;

import igentuman.nc.api.multiblock.AbstractMultiblockValidator;
import igentuman.nc.block.MultiblockControllerBlock;
import igentuman.nc.block.accelerator.BeamPortMode;
import igentuman.nc.block.particle.ParticleChamberBeamPortBlock;
import igentuman.nc.block_entity.IBeamPort;
import igentuman.nc.block_entity.MultiblockControllerBE;
import igentuman.nc.block_entity.MultiblockPortBE;
import igentuman.nc.gametest.GameTestCase;
import igentuman.nc.multiblock.MultiblockHandler;
import igentuman.nc.setup.ModEntries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static igentuman.nc.NuclearCraft.rl;

/** A layout placed in the world. Positions passed in are relative to the layout unless stated otherwise. */
public final class MultiblockSite {

    public final GameTestHelper helper;
    public final ServerLevel level;
    public final MultiblockLayout layout;
    private final BlockPos origin;
    private final BlockPos controllerPos;

    private MultiblockSite(GameTestHelper helper, MultiblockLayout layout, BlockPos origin) {
        this.helper = helper;
        this.level = helper.getLevel();
        this.layout = layout;
        this.origin = origin.immutable();
        this.controllerPos = at(layout.controller());
    }

    /** Builds in the center of the test arena, the way {@code /setblock}, structure tools and the builder block do. */
    public static MultiblockSite build(GameTestHelper helper, MultiblockLayout layout) {
        return buildAt(helper, layout, helper.absolutePos(new BlockPos(
                (GameTestCase.ARENA_SIZE - layout.size().getX()) / 2,
                (GameTestCase.ARENA_SIZE - layout.size().getY()) / 2,
                (GameTestCase.ARENA_SIZE - layout.size().getZ()) / 2)));
    }

    /** Builds with the minimum corner at an absolute position whose chunks are already loaded. */
    public static MultiblockSite buildAt(GameTestHelper helper, MultiblockLayout layout, BlockPos absoluteOrigin) {
        MultiblockSite site = new MultiblockSite(helper, layout, absoluteOrigin);
        for (BlockPos pos : layout.find(state -> !(state.getBlock() instanceof MultiblockControllerBlock))) {
            site.restore(pos);
        }
        site.restore(layout.controller());
        return site;
    }

    public BlockPos at(BlockPos pos) {
        return origin.offset(pos);
    }

    public BlockPos at(int x, int y, int z) {
        return origin.offset(x, y, z);
    }

    public void set(BlockPos pos, BlockState state) {
        level.setBlockAndUpdate(at(pos), state);
    }

    public void set(int x, int y, int z, BlockState state) {
        set(new BlockPos(x, y, z), state);
    }

    public void edit(Map<BlockPos, BlockState> edits) {
        edits.forEach(this::set);
    }

    public void restore(BlockPos pos) {
        set(pos, layout.state(pos));
        // Chamber inputs and outputs are chosen by the player, so apply the layout's choice the way a wrench does.
        if (layout.state(pos).is(ModEntries.get("target_chamber_beam_port").block().get())
                && level.getBlockEntity(at(pos)) instanceof IBeamPort port) {
            port.configureMode(layout.state(pos).getValue(ParticleChamberBeamPortBlock.PORT_MODE), 0);
        }
    }

    /** Places the controller like a player would, including the {@code setPlacedBy} callback. */
    public void placeControllerByHand() {
        BlockState state = layout.state(layout.controller());
        level.setBlockAndUpdate(controllerPos, state);
        state.getBlock().setPlacedBy(level, controllerPos, state, null, ItemStack.EMPTY);
    }

    /** Puts a full-strength redstone source at a free position next to the machine. */
    public void power(BlockPos pos) {
        set(pos, Blocks.REDSTONE_BLOCK.defaultBlockState());
    }

    public BlockPos controllerPos() {
        return controllerPos;
    }

    public MultiblockControllerBE controller() {
        return controller(MultiblockControllerBE.class);
    }

    public <T extends MultiblockControllerBE> T controller(Class<T> type) {
        var entity = level.getBlockEntity(controllerPos);
        check(type.isInstance(entity), "Expected " + type.getSimpleName() + " at " + controllerPos + ", found " + entity);
        return type.cast(entity);
    }

    public MultiblockHandler.MultiblockInstance instance() {
        var instance = MultiblockHandler.getInstance(level, controllerPos);
        check(instance != null, "Controller at " + controllerPos + " has no multiblock instance");
        return instance;
    }

    public <T> T cache(Class<T> type) {
        return type.cast(instance().cache);
    }

    /** Asserts a published, linked structure that covers exactly this layout. */
    public void assertFormed() {
        var controller = controller();
        var instance = instance();
        check(instance.formed && !instance.dirty && controller.formed && controller.validationFailure() == null,
                "Not formed");
        check(at(BlockPos.ZERO).equals(instance.cache.min())
                        && at(new BlockPos(layout.size()).offset(-1, -1, -1)).equals(instance.cache.max()),
                "Wrong bounds " + instance.cache.min() + " -> " + instance.cache.max());
        Set<Long> expectedPorts = new HashSet<>();
        for (BlockPos pos : layout.ports()) {
            expectedPorts.add(at(pos).asLong());
            check(controllerPos.equals(port(pos).getControllerPos()), "Port " + pos + " is not linked");
        }
        check(expectedPorts.equals(instance.cache.ports()), "Registered ports differ from the layout's ports");
    }

    /**
     * Asserts that validation finished with one specific error and that the controller stopped acting as formed.
     * A {@code null} position accepts any.
     */
    public void assertInvalid(String key, @Nullable BlockPos position) {
        var controller = controller();
        var instance = instance();
        var result = instance.lastResult;
        check(result != null && !instance.formed && !instance.dirty && !controller.formed, "Still formed or validating");
        check(result.outcome() == AbstractMultiblockValidator.Outcome.INVALID && key.equals(result.errorKey()),
                "Expected error " + key);
        check(position == null || at(position).equals(result.errorPos()),
                "Expected " + key + " at " + (position == null ? null : at(position)));
        var failure = controller.validationFailure();
        check(failure != null && key.equals(failure.key()), "Controller does not report " + key + " to players");
        for (BlockPos pos : layout.ports()) {
            check(!(level.getBlockEntity(at(pos)) instanceof MultiblockPortBE port)
                    || !controllerPos.equals(port.getControllerPos()), "Port " + pos + " is still linked");
        }
    }

    public MultiblockPortBE port(BlockPos pos) {
        var entity = level.getBlockEntity(at(pos));
        check(entity instanceof MultiblockPortBE, "No port at " + pos);
        return (MultiblockPortBE) entity;
    }

    public ResourceHandler<FluidResource> fluids(BlockPos port) {
        var handler = level.getCapability(Capabilities.Fluid.BLOCK, at(port), Direction.UP);
        check(handler != null, "Port " + port + " exposes no fluid handler");
        return handler;
    }

    public ResourceHandler<ItemResource> items(BlockPos port) {
        var handler = level.getCapability(Capabilities.Item.BLOCK, at(port), Direction.UP);
        check(handler != null, "Port " + port + " exposes no item handler");
        return handler;
    }

    public EnergyHandler energy(BlockPos port) {
        var handler = level.getCapability(Capabilities.Energy.BLOCK, at(port), Direction.UP);
        check(handler != null, "Port " + port + " exposes no energy handler");
        return handler;
    }

    public int insertFluid(BlockPos port, String fluid, int amount) {
        try (var transaction = Transaction.openRoot()) {
            int inserted = fluids(port).insert(FluidResource.of(fluid(fluid)), amount, transaction);
            transaction.commit();
            return inserted;
        }
    }

    public int extractFluid(BlockPos port, String fluid, int amount) {
        try (var transaction = Transaction.openRoot()) {
            int extracted = fluids(port).extract(FluidResource.of(fluid(fluid)), amount, transaction);
            transaction.commit();
            return extracted;
        }
    }

    public int insertItem(BlockPos port, String item, int amount) {
        try (var transaction = Transaction.openRoot()) {
            int inserted = items(port).insert(item(item), amount, transaction);
            transaction.commit();
            return inserted;
        }
    }

    /** Total amount of one fluid across every tank visible through a port. */
    public long fluidAmount(BlockPos port, String fluid) {
        var handler = fluids(port);
        long amount = 0;
        for (int tank = 0; tank < handler.size(); tank++) {
            if (handler.getResource(tank).equals(FluidResource.of(fluid(fluid)))) amount += handler.getAmountAsLong(tank);
        }
        return amount;
    }

    public long itemAmount(BlockPos port, String item) {
        var handler = items(port);
        long amount = 0;
        for (int slot = 0; slot < handler.size(); slot++) {
            if (handler.getResource(slot).equals(item(item))) amount += handler.getAmountAsLong(slot);
        }
        return amount;
    }

    public void setEnergy(long amount) {
        var storage = controller().energyStorage;
        check(storage != null, "Controller has no energy storage");
        storage.setEnergyStored(amount);
    }

    public BeamPortMode beamMode(BlockPos port) {
        check(port(port) instanceof IBeamPort, "No beam port at " + port);
        return ((IBeamPort) port(port)).beamPortMode();
    }

    /** Progress of the current fission burn in processed fuel ticks. */
    public double fissionProgress() {
        CompoundTag runtime = new CompoundTag();
        instance().logic.saveRuntime(runtime, level.registryAccess());
        return runtime.getDoubleOr("ticksProcessed", 0);
    }

    public void check(boolean condition, String message) {
        if (!condition) throw helper.assertionException(Component.literal(message + " [" + describe() + "]"));
    }

    private String describe() {
        var instance = MultiblockHandler.getInstance(level, controllerPos);
        if (instance == null) return "no instance at " + controllerPos;
        var controller = level.getBlockEntity(controllerPos) instanceof MultiblockControllerBE be ? be : null;
        var result = instance.lastResult;
        return instance.entry.name() + " at " + controllerPos.toShortString() + ", formed=" + instance.formed
                + ", dirty=" + instance.dirty + ", controller formed=" + (controller == null ? "missing" : controller.formed)
                + ", last result=" + (result == null ? "none" : result.outcome() + " " + result.errorKey() + " at "
                + (result.errorPos() == null ? null : result.errorPos().subtract(origin).toShortString())
                + ", expected " + result.expected() + ", actual " + result.actual());
    }

    private static Fluid fluid(String name) {
        return Objects.requireNonNull(ModEntries.fluidOf(name), "Missing fluid " + name);
    }

    private static ItemResource item(String name) {
        return ItemResource.of(BuiltInRegistries.ITEM.getOptional(rl(name))
                .orElseThrow(() -> new IllegalArgumentException("Missing item nuclearcraft:" + name)));
    }
}
