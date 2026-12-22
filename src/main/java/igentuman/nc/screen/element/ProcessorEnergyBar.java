package igentuman.nc.screen.element;

import igentuman.nc.handler.energy.ElectricalPolicy;
import igentuman.nc.handler.energy.ElectricalAccess;
import igentuman.nc.api.ILongEnergyStorage;
import igentuman.nc.block_entity.UniversalProcessorBE;
import igentuman.nc.util.TextUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.List;
import java.util.function.Supplier;

import static igentuman.nc.util.TextUtils.__;

/** Vertical bar showing an energy store's fill level with a formatted stored/max tooltip. */
public class ProcessorEnergyBar extends AbstractWidget {

    private static final int COLOR_BORDER = 0xFF555555;
    private static final int COLOR_BG = 0xFF222222;
    private static final int COLOR_FILL = 0xFF00AA00;
    private int width = 12;
    private int height = 70;

    private final UniversalProcessorBE processorBE;

    public ProcessorEnergyBar(int x, int y, UniversalProcessorBE processorBE) {
        this(x, y, 12, 70, processorBE);
    }

    public ProcessorEnergyBar(int x, int y, int w, int h, UniversalProcessorBE processorBE) {
        super(x, y, w, h, Component.empty());
        width = w;
        height = h;
        this.processorBE = processorBE;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        ILongEnergyStorage energy = processorBE.energyStorage;
        if (energy == null) return;

        int x = getX();
        int y = getY();
        int w = width;
        int h = height;

        graphics.fill(x, y, x + w, y + h, COLOR_BORDER);
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, COLOR_BG);

        long stored = energy.getEnergyStoredL();
        long max = energy.getMaxEnergyStoredL();
        if (max > 0 && stored > 0) {
            int fillHeight = (int) ((double) stored / max * (h - 2));
            int fillTop = y + h - 1 - fillHeight;
            int fillBottom = y + h - 1;
            int fillLeft = x + 1;
            int fillRight = x + w - 1;
            for (int row = fillTop; row < fillBottom; row++) {
                float t = (float) (row - fillTop) / Math.max(fillHeight - 1, 1);
                int r = (int) (255 * (1.0f - t));
                int g = 0;
                int b = 0;
                int color = 0xFF000000 | (r << 16) | (g << 8) | b;
                graphics.fill(fillLeft, row, fillRight, row + 1, color);
            }
        }

        if (isHovered) {
            var policy = ElectricalAccess.display();
            var tooltip = new java.util.ArrayList<Component>();
            tooltip.add(Component.literal(TextUtils.formatEnergy(stored) + " / " + TextUtils.formatEnergy(max)));
            tooltip.add(__("tooltip.nuclearcraft.energy_per_tick", TextUtils.formatEnergyRate(processorBE.getEnergyPerTick())));
            tooltip.add(__("tooltip.nuclearcraft.speed_multiplier", processorBE.speedMultiplier));
            if (TextUtils.showsEu(policy)) {
                var tier = ElectricalAccess.tier(policy, processorBE);
                tooltip.addAll(TextUtils.electricalDetails(processorBE, processorBE.energyStorage));
                if (tier != ElectricalPolicy.Tier.SUPERCONDUCTOR) {
                    int upgrades = processorBE.energyUpgradeCount();
                    tooltip.add(__("tooltip.nuclearcraft.eu_upgrade_progress", upgrades, (upgrades / 16 + 1) * 16));
                }
            }
            graphics.renderComponentTooltip(Minecraft.getInstance().font, tooltip, mouseX, mouseY);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
    }
}
