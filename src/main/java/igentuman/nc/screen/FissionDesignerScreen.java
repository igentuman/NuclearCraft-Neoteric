package igentuman.nc.screen;

import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import igentuman.nc.block.fission.HeatSinkBlock;
import igentuman.nc.client.gui.fission.designer.ClientFissionDesignCache;
import igentuman.nc.client.gui.fission.designer.DesignBlocks;
import igentuman.nc.client.gui.fission.designer.DesignGrid;
import igentuman.nc.client.gui.fission.designer.DesignGridRenderer;
import igentuman.nc.client.gui.fission.designer.DesignSimulator;
import igentuman.nc.compat.mbtool.MbtoolHelper;
import igentuman.nc.config.Multiblocks;
import igentuman.nc.container.FissionDesignerContainer;
import igentuman.nc.hub.FirstUseNotice;
import igentuman.nc.hub.HubApiClient;
import igentuman.nc.hub.HubConfig;
import igentuman.nc.hub.HubExecutor;
import igentuman.nc.hub.HubResult;
import igentuman.nc.hub.PowSolver;
import igentuman.nc.hub.dto.ChallengeDto;
import igentuman.nc.hub.dto.CreateDesignRequestDto;
import igentuman.nc.hub.dto.CreateDesignResponseDto;
import igentuman.nc.item.FissionReactorPlanItem;
import igentuman.nc.network.PacketLoadDesignIntoMultitool;
import igentuman.nc.network.PacketLoadFissionDesign;
import igentuman.nc.network.PacketSaveFissionDesign;
import igentuman.nc.registration.HeatSinkEntry;
import igentuman.nc.screen.element.FuelDropdown;
import igentuman.nc.setup.ModEntries;
import igentuman.nc.util.FissionShellBuilder;
import igentuman.nc.util.ModUtil;
import igentuman.nc.util.TextUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static igentuman.nc.util.TextUtils.__;

/** Full-screen fission reactor designer GUI: per-layer 2D grid editor, palette, fuel selector and live stats. */
public class FissionDesignerScreen extends AbstractContainerScreen<FissionDesignerContainer> {

    protected DesignGrid grid = new DesignGrid(5, 5, 5);
    protected DesignSimulator simulator = new DesignSimulator(grid);
    protected Block[][] copiedLayer;
    protected int copiedSizeX, copiedSizeZ;

    protected final List<PaletteEntry> palette = new ArrayList<>();
    protected int selectedPaletteIndex = -1;
    protected int paletteScroll = 0;

    protected FuelDropdown fuelDropdown;

    protected boolean newMode = false;
    protected int pendingX = 5;
    protected int pendingY = 5;
    protected int pendingZ = 5;
    protected BlockPos designerPos;
    protected boolean designRestored = false;

    protected static final int MARGIN = 10;
    protected static final int BTN_W = 44;
    protected static final int BTN_H = 16;
    protected static final int PAL_SLOT = 18;
    protected static final int RIGHT_W = 162;
    protected static final int CELL_MAX = 20;
    protected static final int LABEL_H = 12;
    protected static final int LAYER_TOP_PAD = 10;
    protected static final int LAYER_BTN = 10;
    protected static final int LAYER_GAP_X = 10;
    protected static final int LAYER_GAP_Y = 6;
    protected int topBarY;
    protected int newBtnX, saveBtnX, loadBtnX, hubBtnX, uploadBtnX, mbtoolBtnX;
    protected boolean uploading = false;
    protected int contentTop;
    protected int rightX;
    protected int cell;
    protected int layerAreaX, layerAreaY, layerBlockW, layerBlockH;
    protected int layerColsFit, layerRowsVisible;
    protected int layerScroll = 0;
    protected int palX, palY, palCols, palVisibleRows;
    protected int fuelY, statsX, statsY;

    public FissionDesignerScreen(FissionDesignerContainer container, Inventory inv, Component name) {
        super(container, inv, name, 0, 0);
        this.designerPos = container.getBlockPos();
    }

    @Override
    protected void init() {
        super.init();
        if (palette.isEmpty()) {
            buildPalette();
        }
        fuelDropdown = new FuelDropdown(0, 0, RIGHT_W, 14);
        if (!designRestored) {
            designRestored = true;
            restoreFromCache();
        }
        layout();
    }

    protected void layout() {
        topBarY = 6;
        contentTop = 24 + LAYER_TOP_PAD;
        newBtnX = MARGIN;
        saveBtnX = MARGIN + BTN_W + 6;
        loadBtnX = MARGIN + (BTN_W + 6) * 2;
        hubBtnX = loadBtnX + BTN_W + 6;
        uploadBtnX = hubBtnX + BTN_W + 6;
        mbtoolBtnX = (HubConfig.isEnabled() ? uploadBtnX + BTN_W : loadBtnX + BTN_W) + 6;
        rightX = width - RIGHT_W - MARGIN;

        layerAreaX = MARGIN;
        layerAreaY = contentTop;
        int gridAreaW = rightX - MARGIN - layerAreaX;
        int gridAreaH = height - layerAreaY - MARGIN;
        int cols = Math.max(1, grid.sizeX);
        int rows = Math.max(1, grid.sizeZ);
        cell = Math.min(Math.min(gridAreaW / cols, (gridAreaH - LABEL_H) / rows), CELL_MAX);
        cell = Math.max(cell, 8);
        layerBlockW = cell * cols;
        layerBlockH = LABEL_H + cell * rows;
        layerColsFit = Math.max(1, (gridAreaW + LAYER_GAP_X) / (layerBlockW + LAYER_GAP_X));
        layerRowsVisible = Math.max(1, (gridAreaH + LAYER_GAP_Y) / (layerBlockH + LAYER_GAP_Y));
        int totalRows = (grid.sizeY + layerColsFit - 1) / layerColsFit;
        int maxScroll = Math.max(0, totalRows - layerRowsVisible);
        layerScroll = Math.max(0, Math.min(maxScroll, layerScroll));

        palX = rightX;
        palY = contentTop;
        palCols = Math.max(1, RIGHT_W / PAL_SLOT);
        palVisibleRows = 7;
        fuelY = palY + palVisibleRows * PAL_SLOT + 10;
        statsX = rightX;
        statsY = fuelY + 22;

        if (fuelDropdown != null) {
            fuelDropdown.setX(rightX);
            fuelDropdown.setY(fuelY);
        }
    }

    protected int[] layerGridOrigin(int layer) {
        int visIndex = layer - layerScroll * layerColsFit;
        if (visIndex < 0 || visIndex >= layerColsFit * layerRowsVisible) {
            return null;
        }
        int col = visIndex % layerColsFit;
        int row = visIndex / layerColsFit;
        int blockX = layerAreaX + col * (layerBlockW + LAYER_GAP_X);
        int blockY = layerAreaY + row * (layerBlockH + LAYER_GAP_Y);
        return new int[]{blockX, blockY + LABEL_H};
    }

    protected int[] layerButtonRects(int layer) {
        int[] o = layerGridOrigin(layer);
        if (o == null) {
            return null;
        }
        int gx = o[0];
        int labelY = o[1] - LABEL_H;
        int btnY = labelY + (LABEL_H - LAYER_BTN) / 2;
        int pasteX = gx + layerBlockW - LAYER_BTN;
        int copyX = pasteX - LAYER_BTN - 2;
        return new int[]{copyX, btnY, pasteX, btnY};
    }

    protected void copyLayer(int layer) {
        copiedSizeX = grid.sizeX;
        copiedSizeZ = grid.sizeZ;
        copiedLayer = new Block[copiedSizeX][copiedSizeZ];
        for (int x = 0; x < copiedSizeX; x++) {
            for (int z = 0; z < copiedSizeZ; z++) {
                copiedLayer[x][z] = grid.get(x, layer, z);
            }
        }
    }

    protected void pasteLayer(int layer) {
        if (copiedLayer == null) {
            return;
        }
        int maxX = Math.min(copiedSizeX, grid.sizeX);
        int maxZ = Math.min(copiedSizeZ, grid.sizeZ);
        for (int x = 0; x < maxX; x++) {
            for (int z = 0; z < maxZ; z++) {
                grid.set(x, layer, z, copiedLayer[x][z]);
            }
        }
        simulator.markDirty();
        saveToCache();
    }

    protected void buildPalette() {
        palette.clear();
        addPaletteBlock("fission_reactor_solid_fuel_cell");
        addPaletteBlock("fission_reactor_irradiation_chamber");
        addPaletteBlock("fission_reactor_pile-driver_irradiation_chamber");
        for (HeatSinkEntry hs : ModEntries.HEAT_SINKS.values()) {
            if (hs.isEnabled() && !hs.name.equals("empty")) {
                palette.add(entryFor(hs.block().get()));
            }
        }
        for (Block b : DesignBlocks.moderators()) {
            palette.add(entryFor(b));
        }
        if (!palette.isEmpty()) {
            selectedPaletteIndex = 0;
        }
    }

    protected void addPaletteBlock(String key) {
        Block b = DesignBlocks.block(key);
        if (b != null) {
            palette.add(entryFor(b));
        }
    }

    protected PaletteEntry entryFor(Block block) {
        ItemStack stack = new ItemStack(block);
        List<Component> tip = new ArrayList<>();
        tip.add(stack.getHoverName());
        if (block instanceof HeatSinkBlock hs) {
            tip.add(TextUtils.applyFormat(
                    __("tooltip.nuclearcraft.heat_sink.heat", TextUtils.numberFormat(hs.getDef().heat)),
                    ChatFormatting.GOLD));
            if (hs.getDef().rules.length > 0) {
                tip.add(TextUtils.applyFormat(hs.getDef().getPlacementRule(), ChatFormatting.AQUA));
            }
        }
        return new PaletteEntry(block, stack, tip);
    }

    protected Block selectedBlock() {
        if (selectedPaletteIndex < 0 || selectedPaletteIndex >= palette.size()) {
            return null;
        }
        return palette.get(selectedPaletteIndex).block;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        layout();
        simulator.setFuel(fuelDropdown.getSelectedFuelKey(), fuelDropdown.getSelectedVariant());
        simulator.simulateIfDirty();
        g.centeredText(font, title, width / 2, topBarY + 2, 0xFFFFFFFF);
        drawButton(g, newBtnX, topBarY, __("screen.nuclearcraft.designer.new"), mouseX, mouseY);
        drawButton(g, saveBtnX, topBarY, __("screen.nuclearcraft.designer.save"), mouseX, mouseY);
        drawButton(g, loadBtnX, topBarY, __("screen.nuclearcraft.designer.load"), mouseX, mouseY);
        if (HubConfig.isEnabled()) {
            drawButton(g, hubBtnX, topBarY, __("screen.nuclearcraft.designer.hub"), mouseX, mouseY);
            drawButton(g, uploadBtnX, topBarY, uploading ? Component.literal("...") : __("screen.nuclearcraft.designer.upload"), mouseX, mouseY);
        }
        if (canExportToMultitool()) {
            drawIconButton(g, mbtoolBtnX, topBarY, MbtoolHelper.toolIcon(), mouseX, mouseY);
        }

        drawLayers(g, mouseX, mouseY);
        drawPalette(g, mouseX, mouseY);
        drawStats(g);

        fuelDropdown.draw(g, mouseX, mouseY, partial);
        fuelDropdown.drawOverlay(g, mouseX, mouseY, partial);

        if (newMode) {
            g.nextStratum();
            drawNewModal(g, mouseX, mouseY);
        } else {
            drawTooltips(g, mouseX, mouseY);
        }
    }

    protected void drawLayers(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        for (int layer = 0; layer < grid.sizeY; layer++) {
            int[] o = layerGridOrigin(layer);
            if (o == null) {
                continue;
            }
            int gx = o[0];
            int gy = o[1];
            g.text(font, __("screen.nuclearcraft.designer.layer", layer + 1), gx, gy - LABEL_H + 2, 0xCCE0E0E0);
            int[] br = layerButtonRects(layer);
            if (br != null) {
                drawSmallButton(g, br[0], br[1], "C", mouseX, mouseY);
                drawSmallButton(g, br[2], br[3], "P", mouseX, mouseY);
            }
            DesignGridRenderer.drawLayer(g, grid, layer, gx, gy, cell);
        }
        int[] hc = cellAt(mouseX, mouseY);
        if (hc != null) {
            int[] o = layerGridOrigin(hc[0]);
            if (o != null) {
                int px = o[0] + hc[1] * cell;
                int py = o[1] + hc[2] * cell;
                g.fill(px, py, px + cell - 1, py + cell - 1, 0x40FFFFFF);
            }
        }
    }

    protected void drawPalette(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int areaW = palCols * PAL_SLOT;
        int areaH = palVisibleRows * PAL_SLOT;
        g.fill(palX - 1, palY - 1, palX + areaW + 1, palY + areaH + 1, 0xFF3A3A3A);
        for (int i = 0; i < palVisibleRows * palCols; i++) {
            int idx = paletteScroll * palCols + i;
            if (idx >= palette.size()) {
                break;
            }
            int col = i % palCols;
            int row = i / palCols;
            int px = palX + col * PAL_SLOT;
            int py = palY + row * PAL_SLOT;
            g.fill(px, py, px + PAL_SLOT - 1, py + PAL_SLOT - 1, 0xFF101010);
            g.item(palette.get(idx).stack, px + 1, py + 1);
            if (idx == selectedPaletteIndex) {
                drawOutline(g, px, py, PAL_SLOT - 1, PAL_SLOT - 1, 0xFFFFD030);
            }
        }
    }

    protected void drawStats(GuiGraphicsExtractor g) {
        int y = statsY;
        int color = 0xFFC0C0C0;
        g.text(font, __("screen.nuclearcraft.designer.heat", fmt(simulator.heatPerTick)), statsX, y, color);
        g.text(font, __("screen.nuclearcraft.designer.cooling", fmt(simulator.coolingPerTick)), statsX, y += 11, color);
        g.text(font, __("screen.nuclearcraft.designer.net_heat", fmt(simulator.netHeat)), statsX, y += 11, color);
        g.text(font, __("screen.nuclearcraft.designer.energy", fmt(simulator.energyPerTick)), statsX, y += 11, color);
        g.text(font, __("screen.nuclearcraft.designer.steam", simulator.steamPerTick), statsX, y += 11, color);
        g.text(font, __("screen.nuclearcraft.designer.irradiation", simulator.irradiation), statsX, y += 11, color);
        String meltdown = Double.isInfinite(simulator.meltdownTimeSeconds)
                ? "∞" : __("screen.nuclearcraft.designer.seconds", fmt(simulator.meltdownTimeSeconds)).getString();
        g.text(font, __("screen.nuclearcraft.designer.meltdown", meltdown), statsX, y += 11, color);
    }

    protected void drawTooltips(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (canExportToMultitool() && hit(mbtoolBtnX, topBarY, BTN_H, BTN_H, mouseX, mouseY)) {
            g.setTooltipForNextFrame(font, __("screen.nuclearcraft.designer.load_multitool"), mouseX, mouseY);
            return;
        }
        for (int layer = 0; layer < grid.sizeY; layer++) {
            int[] br = layerButtonRects(layer);
            if (br == null) {
                continue;
            }
            if (hit(br[0], br[1], LAYER_BTN, LAYER_BTN, mouseX, mouseY)) {
                g.setTooltipForNextFrame(font, __("screen.nuclearcraft.designer.copy_layer"), mouseX, mouseY);
                return;
            }
            if (hit(br[2], br[3], LAYER_BTN, LAYER_BTN, mouseX, mouseY)) {
                g.setTooltipForNextFrame(font, __("screen.nuclearcraft.designer.paste_layer"), mouseX, mouseY);
                return;
            }
        }
        int areaW = palCols * PAL_SLOT;
        int areaH = palVisibleRows * PAL_SLOT;
        if (mouseX >= palX && mouseX < palX + areaW && mouseY >= palY && mouseY < palY + areaH) {
            int col = (mouseX - palX) / PAL_SLOT;
            int row = (mouseY - palY) / PAL_SLOT;
            int idx = paletteScroll * palCols + row * palCols + col;
            if (col < palCols && idx >= 0 && idx < palette.size()) {
                g.setComponentTooltipForNextFrame(font, palette.get(idx).tooltip, mouseX, mouseY);
            }
        }
    }

    protected void drawNewModal(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int mw = 180, mh = 120;
        int mx = (width - mw) / 2, my = (height - mh) / 2;
        g.fill(0, 0, width, height, 0xA0000000);
        g.fill(mx, my, mx + mw, mh + my, 0xFF202020);
        drawOutline(g, mx, my, mw, mh, 0xFF5A5A5A);
        g.centeredText(font, __("screen.nuclearcraft.designer.new_design"), mx + mw / 2, my + 8, 0xFFFFFFFF);
        drawStepper(g, "X", pendingX, mx + 20, my + 30);
        drawStepper(g, "Y", pendingY, mx + 20, my + 52);
        drawStepper(g, "Z", pendingZ, mx + 20, my + 74);
        drawButton(g, mx + 20, my + mh - 24, __("screen.nuclearcraft.designer.create"), mouseX, mouseY);
        drawButton(g, mx + mw - 20 - BTN_W, my + mh - 24, __("screen.nuclearcraft.designer.cancel"), mouseX, mouseY);
    }

    protected void drawStepper(GuiGraphicsExtractor g, String label, int value, int x, int y) {
        g.text(font, label + ":", x, y + 4, 0xFFFFFFFF);
        g.fill(x + 20, y, x + 34, y + 14, 0xFF404040);
        g.centeredText(font, "-", x + 27, y + 3, 0xFFFFFFFF);
        g.centeredText(font, String.valueOf(value), x + 55, y + 3, 0xFFFFFFFF);
        g.fill(x + 76, y, x + 90, y + 14, 0xFF404040);
        g.centeredText(font, "+", x + 83, y + 3, 0xFFFFFFFF);
    }

    protected void drawButton(GuiGraphicsExtractor g, int x, int y, Component text, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + BTN_W && mouseY >= y && mouseY < y + BTN_H;
        g.fill(x, y, x + BTN_W, y + BTN_H, hover ? 0xFF505050 : 0xFF303030);
        drawOutline(g, x, y, BTN_W, BTN_H, 0xFF5A5A5A);
        float scale = Math.min(1f, (BTN_W - 4f) / Math.max(1, font.width(text)));
        g.pose().pushMatrix();
        g.pose().translate(x + BTN_W / 2f, y + BTN_H / 2f);
        g.pose().scale(scale, scale);
        g.centeredText(font, text, 0, -4, 0xFFFFFFFF);
        g.pose().popMatrix();
    }

    protected void drawIconButton(GuiGraphicsExtractor g, int x, int y, ItemStack icon, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + BTN_H && mouseY >= y && mouseY < y + BTN_H;
        g.fill(x, y, x + BTN_H, y + BTN_H, hover ? 0xFF505050 : 0xFF303030);
        drawOutline(g, x, y, BTN_H, BTN_H, 0xFF5A5A5A);
        g.item(icon, x, y);
    }

    protected void drawSmallButton(GuiGraphicsExtractor g, int x, int y, String text, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + LAYER_BTN && mouseY >= y && mouseY < y + LAYER_BTN;
        g.fill(x, y, x + LAYER_BTN, y + LAYER_BTN, hover ? 0xFF505050 : 0xFF303030);
        drawOutline(g, x, y, LAYER_BTN, LAYER_BTN, 0xFF5A5A5A);
        g.centeredText(font, text, x + LAYER_BTN / 2, y + (LAYER_BTN - 8) / 2, 0xFFFFFFFF);
    }

    protected void drawOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    protected String fmt(double v) {
        return String.format("%.1f", v);
    }

    protected int[] cellAt(double mouseX, double mouseY) {
        int cols = grid.sizeX;
        int rows = grid.sizeZ;
        int w = cell * cols;
        int h = cell * rows;
        for (int layer = 0; layer < grid.sizeY; layer++) {
            int[] o = layerGridOrigin(layer);
            if (o == null) {
                continue;
            }
            int gx = o[0];
            int gy = o[1];
            if (mouseX < gx || mouseX >= gx + w || mouseY < gy || mouseY >= gy + h) {
                continue;
            }
            int cx = (int) ((mouseX - gx) / cell);
            int cz = (int) ((mouseY - gy) / cell);
            if (cx >= 0 && cx < cols && cz >= 0 && cz < rows) {
                return new int[]{layer, cx, cz};
            }
        }
        return null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        int button = event.button();
        if (newMode) {
            handleNewModalClick(mx, my);
            return true;
        }
        boolean anyOpen = fuelDropdown.isOpen();
        if (fuelDropdown.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (anyOpen) {
            return true;
        }
        if (hit(newBtnX, topBarY, BTN_W, BTN_H, mx, my)) {
            pendingX = clampSize(grid.sizeX);
            pendingY = clampSize(grid.sizeY);
            pendingZ = clampSize(grid.sizeZ);
            newMode = true;
            return true;
        }
        if (hit(saveBtnX, topBarY, BTN_W, BTN_H, mx, my)) {
            onSave();
            return true;
        }
        if (hit(loadBtnX, topBarY, BTN_W, BTN_H, mx, my)) {
            onLoad();
            return true;
        }
        if (HubConfig.isEnabled() && hit(hubBtnX, topBarY, BTN_W, BTN_H, mx, my)) {
            onOpenHub();
            return true;
        }
        if (HubConfig.isEnabled() && hit(uploadBtnX, topBarY, BTN_W, BTN_H, mx, my)) {
            onUploadClick();
            return true;
        }
        if (canExportToMultitool() && hit(mbtoolBtnX, topBarY, BTN_H, BTN_H, mx, my)) {
            onLoadIntoMultitool();
            return true;
        }
        int areaW = palCols * PAL_SLOT;
        int areaH = palVisibleRows * PAL_SLOT;
        if (mx >= palX && mx < palX + areaW && my >= palY && my < palY + areaH) {
            int col = (int) ((mx - palX) / PAL_SLOT);
            int row = (int) ((my - palY) / PAL_SLOT);
            int idx = paletteScroll * palCols + row * palCols + col;
            if (col < palCols && idx >= 0 && idx < palette.size()) {
                selectedPaletteIndex = idx;
            }
            return true;
        }
        for (int layer = 0; layer < grid.sizeY; layer++) {
            int[] br = layerButtonRects(layer);
            if (br == null) {
                continue;
            }
            if (hit(br[0], br[1], LAYER_BTN, LAYER_BTN, mx, my)) {
                copyLayer(layer);
                return true;
            }
            if (hit(br[2], br[3], LAYER_BTN, LAYER_BTN, mx, my)) {
                pasteLayer(layer);
                return true;
            }
        }
        int[] c = cellAt(mx, my);
        if (c != null) {
            if (button == 1 || event.hasShiftDown()) {
                grid.clear(c[1], c[0], c[2]);
            } else {
                grid.set(c[1], c[0], c[2], selectedBlock());
            }
            simulator.markDirty();
            saveToCache();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!newMode && !fuelDropdown.isOpen()) {
            int[] c = cellAt(event.x(), event.y());
            if (c != null) {
                if (event.button() == 1 || event.hasShiftDown()) {
                    grid.clear(c[1], c[0], c[2]);
                } else {
                    grid.set(c[1], c[0], c[2], selectedBlock());
                }
                simulator.markDirty();
                saveToCache();
                return true;
            }
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (fuelDropdown.mouseScrolled(mx, my, scrollX, scrollY)) {
            return true;
        }
        int areaW = palCols * PAL_SLOT;
        int areaH = palVisibleRows * PAL_SLOT;
        if (mx >= palX && mx < palX + areaW && my >= palY && my < palY + areaH) {
            int maxRows = (palette.size() + palCols - 1) / palCols;
            int maxScroll = Math.max(0, maxRows - palVisibleRows);
            paletteScroll = Math.max(0, Math.min(maxScroll, paletteScroll - (int) Math.signum(scrollY)));
            return true;
        }
        if (mx >= layerAreaX && mx < rightX - MARGIN && my >= layerAreaY) {
            int totalRows = (grid.sizeY + layerColsFit - 1) / layerColsFit;
            int maxScroll = Math.max(0, totalRows - layerRowsVisible);
            layerScroll = Math.max(0, Math.min(maxScroll, layerScroll - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (fuelDropdown != null && fuelDropdown.isFieldFocused() && fuelDropdown.keyPressed(event)) {
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (fuelDropdown != null && fuelDropdown.isFieldFocused() && fuelDropdown.charTyped(event)) {
            return true;
        }
        return super.charTyped(event);
    }

    protected void handleNewModalClick(double mx, double my) {
        int mw = 180, mh = 120;
        int mx0 = (width - mw) / 2, my0 = (height - mh) / 2;
        int x = mx0 + 20;
        int[] rowY = {my0 + 30, my0 + 52, my0 + 74};
        for (int i = 0; i < 3; i++) {
            int y = rowY[i];
            if (hit(x + 20, y, 14, 14, mx, my)) {
                adjustPending(i, -1);
                return;
            }
            if (hit(x + 76, y, 14, 14, mx, my)) {
                adjustPending(i, 1);
                return;
            }
        }
        if (hit(mx0 + 20, my0 + mh - 24, BTN_W, BTN_H, mx, my)) {
            grid.resize(clampSize(pendingX), clampSize(pendingY), clampSize(pendingZ));
            simulator.markDirty();
            layerScroll = 0;
            newMode = false;
            saveToCache();
            return;
        }
        if (hit(mx0 + mw - 20 - BTN_W, my0 + mh - 24, BTN_W, BTN_H, mx, my)) {
            newMode = false;
        }
    }

    protected void adjustPending(int axis, int delta) {
        switch (axis) {
            case 0 -> pendingX = clampSize(pendingX + delta);
            case 1 -> pendingY = clampSize(pendingY + delta);
            case 2 -> pendingZ = clampSize(pendingZ + delta);
        }
    }

    protected int maxDesignSize() {
        return Math.max(1, Multiblocks.fissionMaxSize - 2);
    }

    protected int clampSize(int v) {
        return Math.max(1, Math.min(maxDesignSize(), v));
    }

    protected boolean hit(int x, int y, int w, int h, double mx, double my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    protected void onSave() {
        simulator.simulateIfDirty();
        CompoundTag tag = grid.toTag();
        tag.putDouble(FissionReactorPlanItem.NET_HEAT_KEY, simulator.netHeat);
        tag.putInt(FissionReactorPlanItem.FE_GEN_KEY, (int) simulator.energyPerTick);
        String key = fuelDropdown.getSelectedFuelKey();
        ClientPacketDistributor.sendToServer(new PacketSaveFissionDesign(
                tag, key == null ? "" : key, fuelDropdown.getSelectedVariant()));
    }

    protected void onLoad() {
        int slot = getMinecraft().player.getInventory().getSelectedSlot();
        ClientPacketDistributor.sendToServer(new PacketLoadFissionDesign(slot));
    }

    private boolean canExportToMultitool() {
        ClientPacketListener connection = getMinecraft().getConnection();
        return ModUtil.isMbtoolLoaded() && connection != null
                && connection.hasChannel(PacketLoadDesignIntoMultitool.TYPE);
    }

    protected void onLoadIntoMultitool() {
        HashMap<BlockPos, Block> planMap = FissionShellBuilder.shiftToInterior(new HashMap<>(grid.cells));
        Vec3i size = FissionShellBuilder.getSize(planMap);
        FissionShellBuilder.fillShellBlocks(planMap, size);
        CompoundTag structureNbt = FissionShellBuilder.toStructureNbt(planMap);
        ClientPacketDistributor.sendToServer(new PacketLoadDesignIntoMultitool(structureNbt));
    }

    protected void withHubAck(Runnable action) {
        if (FirstUseNotice.isAcknowledged()) {
            action.run();
            return;
        }
        Minecraft.getInstance().gui.setScreen(HubConfirmDialog.confirm(this,
                __("screen.nuclearcraft.hub.network_notice"),
                __("screen.nuclearcraft.hub.network_notice.body"),
                () -> {
                    FirstUseNotice.acknowledge();
                    action.run();
                }));
    }

    protected void onOpenHub() {
        withHubAck(() -> Minecraft.getInstance().gui.setScreen(new DesignsHubScreen(this)));
    }

    protected void onUploadClick() {
        if (uploading) {
            return;
        }
        Component error = validateDesignForUpload();
        if (error != null) {
            Minecraft.getInstance().gui.setScreen(HubConfirmDialog.result(this,
                    __("screen.nuclearcraft.hub.title"), error));
            return;
        }
        withHubAck(() -> Minecraft.getInstance().gui.setScreen(HubConfirmDialog.confirmWithName(this,
                __("screen.nuclearcraft.hub.upload_title"),
                __("screen.nuclearcraft.hub.upload_confirm"),
                defaultUploadName(),
                this::doUpload)));
    }

    protected Component validateDesignForUpload() {
        if (grid.cells.isEmpty()) {
            return __("screen.nuclearcraft.hub.empty_design");
        }
        if (grid.sizeX < 5 || grid.sizeY < 5 || grid.sizeZ < 5) {
            return __("screen.nuclearcraft.hub.minimum_size");
        }
        simulator.simulateIfDirty();
        if (!simulator.invalidCells.isEmpty()) {
            return __("screen.nuclearcraft.hub.invalid_design");
        }
        return null;
    }

    protected String defaultUploadName() {
        String fuelLabel = fuelDropdown != null ? fuelDropdown.getSelectedLabel() : "";
        return "[" + grid.sizeX + "x" + grid.sizeZ + "x" + grid.sizeY + "] " + fuelLabel + " - ";
    }

    protected void doUpload(String name) {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        uploading = true;
        simulator.simulateIfDirty();

        CreateDesignRequestDto dto = new CreateDesignRequestDto();
        dto.name = name;
        dto.author = player.getGameProfile().name();
        dto.playerUuid = player.getGameProfile().id().toString();
        dto.version = HubConfig.modVersion();
        dto.channel = HubConfig.CHANNEL;
        String fuelKey = fuelDropdown.getSelectedFuelKey();
        String variant = fuelDropdown.getSelectedVariant();
        dto.fuel = (fuelKey == null ? "" : fuelKey) + "|" + (variant == null ? "" : variant);
        dto.design = grid.toTag().toString();
        dto.cellCount = grid.cells.size();

        HubApiClient.getChallenge().thenComposeAsync(challengeResult -> {
            if (!(challengeResult instanceof HubResult.Success<ChallengeDto> success)) {
                return CompletableFuture.completedFuture(FissionDesignerScreen.<CreateDesignResponseDto>toFailure(challengeResult));
            }
            ChallengeDto challenge = success.value();
            String nonce = PowSolver.solve(challenge.challenge, challenge.difficulty);
            dto.challengeId = challenge.challengeId;
            dto.nonce = nonce;
            return HubApiClient.createDesign(dto);
        }, HubExecutor.get()).thenAccept(result -> Minecraft.getInstance().execute(() -> onUploadResult(result)));
    }

    @SuppressWarnings("unchecked")
    private static <T> HubResult<T> toFailure(HubResult<?> other) {
        return (HubResult<T>) other;
    }

    protected void onUploadResult(HubResult<CreateDesignResponseDto> result) {
        uploading = false;
        Component message;
        if (result instanceof HubResult.Success<CreateDesignResponseDto>) {
            message = __("screen.nuclearcraft.hub.upload_success");
        } else if (result instanceof HubResult.RateLimited<CreateDesignResponseDto> r) {
            message = __("screen.nuclearcraft.hub.upload_rate_limited", Math.max(1, r.retryAfterSeconds() / 60));
        } else if (result instanceof HubResult.Conflict<CreateDesignResponseDto>) {
            message = __("screen.nuclearcraft.hub.upload_conflict");
        } else if (result instanceof HubResult.ValidationError<CreateDesignResponseDto> v) {
            message = __("screen.nuclearcraft.hub.upload_rejected", v.code());
        } else if (result instanceof HubResult.NetworkError<CreateDesignResponseDto>) {
            message = __("screen.nuclearcraft.hub.network_error");
        } else {
            message = __("screen.nuclearcraft.hub.upload_failed");
        }
        Minecraft.getInstance().gui.setScreen(HubConfirmDialog.result(this,
                __("screen.nuclearcraft.hub.title"), message));
    }

    public void applyLoadedDesign(DesignGrid loaded, String fuelKey, String variant) {
        this.grid = loaded;
        this.simulator = new DesignSimulator(grid);
        this.layerScroll = 0;
        if (fuelKey != null && !fuelKey.isEmpty() && fuelDropdown != null) {
            fuelDropdown.setSelectedFuel(fuelKey, variant);
        }
        saveToCache();
    }

    @Override
    public void removed() {
        saveToCache();
        super.removed();
    }

    protected void restoreFromCache() {
        CompoundTag cached = ClientFissionDesignCache.get(designerPos);
        if (cached == null || cached.isEmpty()) {
            return;
        }
        this.grid = DesignGrid.fromTag(cached);
        this.simulator = new DesignSimulator(grid);
        this.layerScroll = 0;
        if (cached.contains(FissionReactorPlanItem.FUEL_KEY) && fuelDropdown != null) {
            fuelDropdown.setSelectedFuel(cached.getStringOr(FissionReactorPlanItem.FUEL_KEY, ""),
                    cached.getStringOr(FissionReactorPlanItem.VARIANT_KEY, ""));
        }
    }

    protected void saveToCache() {
        if (designerPos == null) {
            return;
        }
        CompoundTag tag = grid.toTag();
        String key = fuelDropdown != null ? fuelDropdown.getSelectedFuelKey() : null;
        if (key != null && !key.isEmpty()) {
            tag.putString(FissionReactorPlanItem.FUEL_KEY, key);
            tag.putString(FissionReactorPlanItem.VARIANT_KEY, fuelDropdown.getSelectedVariant());
        }
        ClientFissionDesignCache.put(designerPos, tag);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
    }

    protected record PaletteEntry(Block block, ItemStack stack, List<Component> tooltip) {
    }
}
