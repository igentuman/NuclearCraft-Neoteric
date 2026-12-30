package igentuman.nc.container;

import igentuman.nc.block_entity.MultiblockControllerBE;
import igentuman.nc.block_entity.MultiblockPortBE;
import igentuman.nc.handler.energy.ElectricalAccess;
import igentuman.nc.registration.ModEntry;
import igentuman.nc.setup.ModEntries;
import igentuman.nc.util.SlotDef;
import igentuman.nc.util.SlotsLayout;
import igentuman.nc.util.caps.FluidCapDefinition;
import igentuman.nc.util.caps.ItemCapDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

/** Menu opened from a multiblock port; mirrors the controller's inventory slots and exposes the redstone mode. */
public class MultiblockPortContainer extends AbstractContainerMenu {

    private final ModEntry portEntry;
    private final BlockPos position;
    private final Level level;
    @Nullable
    private final MultiblockPortBE port;
    @Nullable
    private final MultiblockControllerBE serverController;
    @Nullable
    private final BlockPos controllerPos;
    @Nullable
    private final ModEntry controllerEntry;
    private final PortLayout layout;
    private final ContainerLevelAccess access;
    private final ContainerData data;
    private final int beSlots;

    public MultiblockPortContainer(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, OpeningData.read(extraData), null, null, null);
    }

    public MultiblockPortContainer(int containerId, Inventory playerInventory,
                                   MultiblockPortBE port, ContainerData data) {
        this(containerId, playerInventory, port, data, port.controller());
    }

    private MultiblockPortContainer(int containerId, Inventory playerInventory, MultiblockPortBE port,
                                    ContainerData data, @Nullable MultiblockControllerBE controller) {
        this(containerId, playerInventory, new OpeningData(port.name, port.getBlockPos(),
                controller == null ? null : controller.getBlockPos(),
                controller == null ? "" : controller.getMultiblockName(), 0, data.getCount()),
                port, controller, data);
    }

    private MultiblockPortContainer(int containerId, Inventory playerInventory, OpeningData opening,
                                    @Nullable MultiblockPortBE serverPort,
                                    @Nullable MultiblockControllerBE serverController,
                                    @Nullable ContainerData serverData) {
        super(ModEntries.get(opening.portName()).menu().get(), containerId);
        this.portEntry = ModEntries.get(opening.portName());
        this.position = opening.position();
        this.level = playerInventory.player.level();
        this.serverController = serverController;
        this.controllerPos = opening.controllerPos();
        this.controllerEntry = controllerPos == null ? null : ModEntries.get(opening.controllerName());
        this.layout = controllerEntry == null ? new PortLayout()
                : createLayout(controllerEntry.name(), controllerEntry.itemCap(), controllerEntry.fluidCap());

        this.port = serverPort != null ? serverPort : findClientPort();
        this.access = serverPort == null ? ContainerLevelAccess.NULL : ContainerLevelAccess.create(level, position);
        this.data = serverData == null ? new SimpleContainerData(opening.dataCount()) : serverData;
        addDataSlots(this.data);

        IItemHandler items = serverController == null ? null : serverController.getItemHandler(null);
        // The inventory packet populates these slots even if the client cannot see the controller.
        if (serverPort == null && opening.itemSlots() > 0) {
            items = new ItemStackHandler(opening.itemSlots());
        }
        if (items != null) addMachineSlots(items);
        this.beSlots = slots.size();

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 10 + col * 18, 96 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 10 + col * 18, 154));
        }
    }

    private void addMachineSlots(IItemHandler items) {
        var positions = layout.items().slots;
        if (items.getSlots() < positions.size()) return;
        for (int i = 0; i < positions.size(); i++) {
            SlotDef def = positions.get(i);
            addSlot(new SlotItemHandler(items, i, def.x, def.y));
        }
    }

    public record PortLayout(SlotsLayout items, SlotsLayout tanks) {
        private PortLayout() {
            this(SlotsLayout.create(), SlotsLayout.create());
        }
    }

    // Controller screens have different dimensions. Keep port positions in handler order
    // so hiding tanks never changes the menu index of an item slot.
    static PortLayout createLayout(String controller, @Nullable ItemCapDefinition items, @Nullable FluidCapDefinition fluids) {
        PortLayout layout = new PortLayout();
        boolean showTanks = fluids != null && !controller.equals("fission_reactor_controller");
        addGroup(layout, false, 44, items == null ? 0 : items.inputSlots, showTanks ? fluids.inputTanks.size() : 0);
        addGroup(layout, true, 136, items == null ? 0 : items.outputSlots, showTanks ? fluids.outputTanks.size() : 0);
        return layout;
    }

    private static void addGroup(PortLayout layout, boolean output, int centerX, int items, int tanks) {
        int count = items + tanks;
        int rows = (count + 2) / 3;
        for (int i = 0; i < count; i++) {
            int row = i / 3;
            int columns = Math.min(3, count - row * 3);
            int x = centerX - 8 + (i % 3) * 20 - (columns - 1) * 10;
            int y = 36 + row * 20 - (rows - 1) * 10;
            SlotsLayout slots = i < items ? layout.items() : layout.tanks();
            if (output) slots.addOutput(x, y);
            else slots.addInput(x, y);
        }
    }

    @Nullable
    private MultiblockPortBE findClientPort() {
        return level.getBlockEntity(position) instanceof MultiblockPortBE clientPort
                && clientPort.name.equals(portEntry.name()) ? clientPort : null;
    }

    public void writeOpeningData(RegistryFriendlyByteBuf buffer) {
        buffer.writeUtf(portEntry.name());
        buffer.writeBlockPos(position);
        buffer.writeBoolean(controllerEntry != null);
        if (controllerEntry != null) {
            buffer.writeBlockPos(controllerPos);
            buffer.writeUtf(controllerEntry.name());
        }
        buffer.writeVarInt(beSlots);
        buffer.writeVarInt(data.getCount());
    }

    private record OpeningData(String portName, BlockPos position, @Nullable BlockPos controllerPos,
                               String controllerName, int itemSlots, int dataCount) {
        private static OpeningData read(RegistryFriendlyByteBuf buffer) {
            String portName = buffer.readUtf();
            BlockPos position = buffer.readBlockPos();
            boolean attached = buffer.readBoolean();
            BlockPos controllerPos = attached ? buffer.readBlockPos() : null;
            String controllerName = attached ? buffer.readUtf() : "";
            return new OpeningData(portName, position, controllerPos, controllerName,
                    buffer.readVarInt(), buffer.readVarInt());
        }
    }

    public BlockPos getPosition() {
        return position;
    }

    @Nullable
    public MultiblockPortBE getPort() {
        return port;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        return stillValid(player) && ElectricalAccess.selectTier(port, id);
    }

    public String[] getRedstoneModes() {
        return port == null ? new String[0] : port.redstoneModes();
    }

    public int getRedstoneMode() {
        int idx = port == null ? -1 : port.getSyncFieldIndex("redstoneMode");
        return idx >= 0 && idx < data.getCount() ? data.get(idx) : 0;
    }

    @Nullable
    public ModEntry getControllerEntry() {
        return controllerEntry;
    }

    @Nullable
    public MultiblockControllerBE getController() {
        if (!level.isClientSide()) return serverController;
        if (controllerPos == null || controllerEntry == null || !level.hasChunkAt(controllerPos)) return null;
        return level.getBlockEntity(controllerPos) instanceof MultiblockControllerBE controller
                && !controller.isRemoved() && controllerEntry.name().equals(controller.getMultiblockName())
                ? controller : null;
    }

    public PortLayout getLayout() {
        return layout;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(slotIndex);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();

        if (slotIndex < beSlots) {
            if (!moveItemStackTo(stack, beSlots, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!moveItemStackTo(stack, 0, beSlots, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }

        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        if (level.isClientSide()) return true;
        return port != null && !port.isRemoved() && port.getLevel() == player.level()
                && port.controller() == serverController
                && stillValid(access, player, portEntry.block().get());
    }
}
