package igentuman.nc.screen.element;

import igentuman.nc.handler.energy.ElectricalAccess;
import igentuman.nc.handler.energy.ElectricalPolicy.Tier;
import igentuman.nc.util.TextUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

public class EnergyTierDropdown extends AbstractWidget {
    public static final int WIDTH = 30;
    private static final int ROW = 14;
    private static final int MAX_ROWS = 5;
    private final Supplier<Tier> selectedTier;
    private final IntConsumer onSelect;
    private final List<Tier> choices;
    private final int rows;
    private boolean open;
    private int first;

    public EnergyTierDropdown(int x, int y, BlockEntity block, int containerId) {
        this(x, y, ElectricalAccess.tierChoices(ElectricalAccess.display(), block),
                () -> ElectricalAccess.tier(ElectricalAccess.display(), block),
                index -> Minecraft.getInstance().gameMode.handleInventoryButtonClick(containerId, index));
    }

    EnergyTierDropdown(int x, int y, List<Tier> choices, Supplier<Tier> selectedTier, IntConsumer onSelect) {
        super(x, y, WIDTH, ROW, Component.empty());
        this.choices = choices;
        this.selectedTier = selectedTier;
        this.onSelect = onSelect;
        rows = Math.min(MAX_ROWS, choices.size());
        visible = !choices.isEmpty();
        active = choices.size() > 1;
    }

    public boolean isOpen() {
        return open;
    }

    private int hoveredRow(double x, double y) {
        int top = getY() - rows * ROW;
        if (!open || x < getX() || x >= getRight() || y < top || y >= getY()) return -1;
        return first + (int) ((y - top) / ROW);
    }

    @Override
    public boolean isMouseOver(double x, double y) {
        return super.isMouseOver(x, y) || hoveredRow(x, y) >= 0;
    }

    @Override
    public void onClick(double x, double y, int button) {
        int selected = choices.indexOf(selectedTier.get());
        first = Math.clamp(selected, 0, choices.size() - rows);
        open = true;
    }

    // The expanded list can cover tank widgets and item slots. Handle it before the menu.
    public boolean clickOverlay(double x, double y, int button) {
        if (!open) return false;
        int index = hoveredRow(x, y);
        open = false;
        if (index >= 0 && button == 0) onSelect.accept(index);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!open) return false;
        first = Math.clamp(first - (int) Math.signum(vertical), 0, choices.size() - rows);
        return true;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        var font = Minecraft.getInstance().font;
        Tier current = selectedTier.get();
        int x = getX(), y = getY();
        if (active) {
            graphics.fill(x, y, getRight(), getBottom(), 0xFF101010);
            graphics.renderOutline(x, y, width, height, isHovered ? 0xFFFFFFFF : 0xFF5A5A5A);
            graphics.drawString(font, open ? "^" : "v", getRight() - 9, y + 3, 0xFFB0B0B0, false);
        }
        graphics.drawString(font, font.plainSubstrByWidth(current.label(), width - 15),
                x + 4, y + 3, 0xFFFFFF, true);
        int hovered = hoveredRow(mouseX, mouseY);
        if (open) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 400);
            int top = y - rows * ROW;
            graphics.fill(x, top, getRight(), y, 0xFF101010);
            for (int i = 0; i < rows; i++) {
                int rowY = top + i * ROW;
                Tier tier = choices.get(first + i);
                if (hovered == first + i) graphics.fill(x, rowY, getRight(), rowY + ROW, 0x605555FF);
                graphics.drawString(font, font.plainSubstrByWidth(tier.label(), width - 9),
                        x + 4, rowY + 3, tier.equals(current) ? 0x55FFFF : 0xFFFFFF, false);
            }
            if (rows < choices.size()) {
                int thumb = Math.max(2, rows * rows * ROW / choices.size());
                int start = top + first * (rows * ROW - thumb) / (choices.size() - rows);
                graphics.fill(getRight() - 3, start, getRight(), start + thumb, 0xFFBBBBBB);
            }
            if (hovered >= 0) graphics.renderTooltip(font, TextUtils.electricalTier(choices.get(hovered)), mouseX, mouseY);
            graphics.pose().popPose();
        } else if (isHovered) {
            graphics.renderTooltip(font, TextUtils.electricalTier(current), mouseX, mouseY);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, TextUtils.electricalTier(selectedTier.get()));
    }
}
