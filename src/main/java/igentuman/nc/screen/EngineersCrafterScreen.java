package igentuman.nc.screen;

import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import igentuman.nc.container.EngineersCrafterContainer;
import igentuman.nc.client.crafter.PendingCraftDenied;
import igentuman.nc.handler.crafter.AggregatedInventory;
import igentuman.nc.handler.crafter.AggregatedInventory.Entry;
import igentuman.nc.handler.crafter.AggregatedInventory.ItemKey;
import igentuman.nc.handler.crafter.CraftingPattern;
import igentuman.nc.network.PacketCrafterExtract;
import igentuman.nc.network.PacketCrafterInsert;
import igentuman.nc.network.PacketCrafterOpenEncoder;
import igentuman.nc.screen.element.EnergyBar;
import igentuman.nc.screen.element.NcPanel;
import igentuman.nc.screen.element.ScrollableItemGrid;
import igentuman.nc.screen.element.ScrollableItemGrid.Cell;
import igentuman.nc.screen.element.SlotMover;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import igentuman.nc.handler.item.CustomInventoryHandler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class EngineersCrafterScreen extends AbstractContainerScreen<EngineersCrafterContainer> {

    private static final int MODE_STORED = 0;
    private static final int MODE_CRAFTABLE = 1;
    private static final int MODE_BOTH = 2;

    private static final int GRID_COLS = 9;
    private static final int GRID_ROWS = 3;
    private static final int SEARCH_Y = 16;
    private static final int PROGRESS_Y = 31;
    private static final int GRID_Y = 36;

    private static final int BASE_IMAGE_HEIGHT = 238;
    private static final int MAX_EXTRA_ROWS = 9;
    private static final int VERTICAL_MARGIN = 20;
    private static final int SECTION_MARGIN = 6;

    private ScrollableItemGrid grid;
    private EditBox searchBox;
    private Button modeButton;
    private String searchText = "";
    private int mode = MODE_BOTH;
    private int gridRows = GRID_ROWS;
    private int contentShift = 0;
    private int appliedSlotShift = 0;
    /** Window height including the extra grid rows; {@code imageHeight} is final and stays at the base height. */
    private int dynHeight = BASE_IMAGE_HEIGHT;

    public EngineersCrafterScreen(EngineersCrafterContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 194, BASE_IMAGE_HEIGHT);
    }

    @Override
    protected void init() {
        int extraRows = !SlotMover.available() ? 0
                : Mth.clamp((height - BASE_IMAGE_HEIGHT - SECTION_MARGIN - VERTICAL_MARGIN * 2) / 18, 0, MAX_EXTRA_ROWS);
        gridRows = GRID_ROWS + extraRows;
        contentShift = extraRows * 18 + SECTION_MARGIN;
        dynHeight = BASE_IMAGE_HEIGHT + contentShift;

        super.init();
        topPos = (height - dynHeight) / 2;

        if (contentShift != appliedSlotShift) {
            shiftSlots(contentShift - appliedSlotShift);
            appliedSlotShift = contentShift;
        }

        grid = new ScrollableItemGrid(leftPos + 8, topPos + GRID_Y, GRID_COLS, gridRows, this::buildCells);
        addRenderableWidget(grid);

        searchBox = new EditBox(font, leftPos + 8, topPos + SEARCH_Y, 150, 14, Component.empty());
        searchBox.setMaxLength(50);
        searchBox.setHint(Component.translatable("screen.nuclearcraft.crafter.search"));
        searchBox.setResponder(t -> searchText = t.toLowerCase(Locale.ROOT));
        searchBox.setValue(searchText);
        setInitialFocus(searchBox);
        addRenderableWidget(searchBox);

        modeButton = Button.builder(modeLabelShort(), b -> {
            mode = (mode + 1) % 3;
            b.setMessage(modeLabelShort());
            b.setTooltip(Tooltip.create(modeLabelFull()));
        }).bounds(leftPos + 160, topPos + 15, 26, 16).tooltip(Tooltip.create(modeLabelFull())).build();
        addRenderableWidget(modeButton);

        WidgetSprites encoderSprites = new WidgetSprites(
                Identifier.withDefaultNamespace("recipe_book/button"),
                Identifier.withDefaultNamespace("recipe_book/button_highlighted"));
        ImageButton encoderButton = new ImageButton(leftPos + EngineersCrafterContainer.ENCODER_BTN_X,
                topPos + 92 + contentShift, 20, 18, encoderSprites,
                b -> ClientPacketDistributor.sendToServer(new PacketCrafterOpenEncoder(menu.getBlockPos())),
                Component.translatable("screen.nuclearcraft.crafter.encoder"));
        encoderButton.setTooltip(Tooltip.create(Component.translatable("screen.nuclearcraft.crafter.encoder")));
        addRenderableWidget(encoderButton);

        EnergyBar energyBar = new EnergyBar(leftPos + EngineersCrafterContainer.ENERGY_X, topPos + 92 + contentShift, 12, 52,
                () -> menu.blockEntity.energy);
        addRenderableWidget(energyBar);
    }

    private void shiftSlots(int dy) {
        if (dy == 0) return;
        for (Slot s : menu.slots) SlotMover.setY(s, s.y + dy);
    }

    private List<Cell> buildCells() {
        AggregatedInventory agg = new AggregatedInventory(menu.blockEntity.containerSlots);
        List<Entry> stored = agg.entries();
        LinkedHashMap<ItemKey, ItemStack> craftable = craftableOutputs();
        List<Cell> out = new ArrayList<>();

        if (mode != MODE_CRAFTABLE) {
            for (Entry e : stored) {
                out.add(new Cell(e.stack(), e.count(), craftable.containsKey(e.key())));
            }
        }
        if (mode != MODE_STORED) {
            Set<ItemKey> occupied = new LinkedHashSet<>();
            if (mode == MODE_BOTH) {
                for (Entry e : stored) occupied.add(e.key());
            }
            for (var en : craftable.entrySet()) {
                if (occupied.contains(en.getKey())) continue;
                out.add(new Cell(en.getValue(), 0, true));
            }
        }
        if (!searchText.isEmpty()) {
            out.removeIf(c -> !c.stack().getHoverName().getString().toLowerCase(Locale.ROOT).contains(searchText));
        }
        return out;
    }

    /** Processor name of the first processing pattern producing this item, or null for grid patterns. */
    private String processorFor(ItemStack stack) {
        CustomInventoryHandler patterns = menu.blockEntity.patterns;
        for (int i = 0; i < patterns.getSlots(); i++) {
            CraftingPattern p = CraftingPattern.from(patterns.getStackInSlot(i));
            if (p == null || !p.isProcessing()) continue;
            for (ItemStack output : p.itemOutputs()) {
                if (ItemStack.isSameItemSameComponents(output, stack)) return p.processor();
            }
        }
        return null;
    }

    private LinkedHashMap<ItemKey, ItemStack> craftableOutputs() {
        LinkedHashMap<ItemKey, ItemStack> map = new LinkedHashMap<>();
        CustomInventoryHandler patterns = menu.blockEntity.patterns;
        for (int i = 0; i < patterns.getSlots(); i++) {
            CraftingPattern p = CraftingPattern.from(patterns.getStackInSlot(i));
            if (p == null) continue;
            for (ItemStack output : p.itemOutputs()) {
                if (output.isEmpty()) continue;
                map.putIfAbsent(ItemKey.of(output), output.copyWithCount(1));
            }
        }
        return map;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
        var denied = PendingCraftDenied.take();
        if (denied != null) {
            minecraft.gui.setScreen(new CraftDeniedScreen(this, denied.items(), denied.fluids(), denied.tooComplex()));
            return;
        }
        super.extractRenderState(g, mouseX, mouseY, partialTicks);
        if (grid.isInBounds(mouseX, mouseY)) {
            Cell cell = grid.hovered(mouseX, mouseY);
            if (cell != null && !cell.stack().isEmpty()) {
                List<Component> tip = new ArrayList<>(getTooltipFromItem(minecraft, cell.stack()));
                if (cell.stored() > 0) {
                    tip.add(Component.translatable("screen.nuclearcraft.crafter.stored", cell.stored()));
                }
                if (cell.craftable()) {
                    tip.add(Component.translatable("screen.nuclearcraft.crafter.craftable_tt"));
                    String proc = processorFor(cell.stack());
                    if (proc != null) {
                        tip.add(Component.translatable("screen.nuclearcraft.crafter.processor",
                                Component.translatable("block.nuclearcraft." + proc)));
                    }
                }
                g.setComponentTooltipForNextFrame(font, tip, mouseX, mouseY);
            }
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
        super.extractBackground(g, mouseX, mouseY, partialTicks);
        NcPanel.drawPanel(g, leftPos, topPos, imageWidth, dynHeight);
        for (Slot s : menu.slots) {
            if (s instanceof ResultSlot) {
                NcPanel.drawOutputSlot(g, leftPos + s.x, topPos + s.y);
            } else {
                NcPanel.drawSlot(g, leftPos + s.x, topPos + s.y);
            }
        }
        int total = menu.blockEntity.craftOpTotal;
        if (total > 0) {
            int idx = Math.min(menu.blockEntity.craftOpIndex, total);
            int x = leftPos + 8;
            int y = topPos + PROGRESS_Y;
            g.fill(x, y, x + 162, y + 3, 0xFF1A1A1A);
            g.fill(x, y, x + 162 * idx / total, y + 3, 0xFF22BB22);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(font, title, (imageWidth - font.width(title)) / 2, 5, 0xFF404040, false);
    }

    @Override
    public int getImageHeight() {
        return dynHeight;
    }

    @Override
    protected boolean hasClickedOutside(double mx, double my, int xo, int yo) {
        return mx < xo || my < yo || mx >= xo + imageWidth || my >= yo + dynHeight;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (grid.isMouseOver(x, y) && grid.mouseScrolled(x, y, scrollX, scrollY)) {
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        if (!searchBox.isMouseOver(mx, my)) setFocused(null);
        if (grid.isInBounds(mx, my)) {
            handleGridClick(mx, my, event.button(), event.hasShiftDown());
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void handleGridClick(double mx, double my, int button, boolean shift) {
        BlockPos pos = menu.getBlockPos();
        if (!menu.getCarried().isEmpty()) {
            ClientPacketDistributor.sendToServer(new PacketCrafterInsert(pos, button == 1));
            return;
        }
        Cell cell = grid.hovered(mx, my);
        if (cell == null || cell.stack().isEmpty()) return;
        if (cell.stored() > 0) {
            ClientPacketDistributor.sendToServer(new PacketCrafterExtract(pos, cell.stack().copy(), button == 1, shift));
        } else if (cell.craftable()) {
            minecraft.gui.setScreen(new CraftConfirmScreen(this, pos, cell.stack().copy()));
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape()) return super.keyPressed(event);
        if (searchBox.isFocused()) {
            searchBox.keyPressed(event);
            // swallow everything else so inventory/hotbar keybinds don't fire while typing
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (searchBox.isFocused() && searchBox.charTyped(event)) return true;
        return super.charTyped(event);
    }

    private Component modeLabelShort() {
        return Component.literal(switch (mode) {
            case MODE_STORED -> "S";
            case MODE_CRAFTABLE -> "C";
            default -> "B";
        });
    }

    private Component modeLabelFull() {
        String key = switch (mode) {
            case MODE_STORED -> "screen.nuclearcraft.crafter.mode.stored";
            case MODE_CRAFTABLE -> "screen.nuclearcraft.crafter.mode.craftable";
            default -> "screen.nuclearcraft.crafter.mode.both";
        };
        return Component.translatable("screen.nuclearcraft.crafter.view", Component.translatable(key));
    }
}
