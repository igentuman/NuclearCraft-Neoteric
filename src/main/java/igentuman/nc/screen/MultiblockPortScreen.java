package igentuman.nc.screen;

import igentuman.nc.container.MultiblockPortContainer;
import igentuman.nc.handler.sided.FluidCapabilityHandler;
import igentuman.nc.screen.element.EnergyTierDropdown;
import igentuman.nc.screen.element.FluidSlotWidget;
import igentuman.nc.screen.element.RedstoneModeButton;
import igentuman.nc.screen.element.SlotWidget;
import igentuman.nc.util.GuiFluidRenderer;
import igentuman.nc.util.SlotDef;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

import static igentuman.nc.NuclearCraft.rl;

/** GUI screen for a multiblock I/O port: renders the controller's slots and tanks plus a redstone-mode button. */
public class MultiblockPortScreen extends AbstractContainerScreen<MultiblockPortContainer> {

    private static final ResourceLocation TEXTURE = rl("textures/gui/processor.png");
    private final List<FluidSlotWidget> tankWidgets = new ArrayList<>();
    protected RedstoneModeButton redstoneButton;

    private EnergyTierDropdown tierDropdown;

    public MultiblockPortScreen(MultiblockPortContainer menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        imageWidth = 180;
        imageHeight = 180;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;

        tankWidgets.clear();
        SlotWidget.RELATIVE_X = leftPos;
        SlotWidget.RELATIVE_Y = topPos;
        for (SlotDef slot : menu.getLayout().items().slots) {
            SlotWidget widget = new SlotWidget(slot.x, slot.y, 18, 18, Component.empty());
            if (slot.output) widget.output();
            addRenderableWidget(widget);
        }
        for (SlotDef slot : menu.getLayout().tanks().slots) {
            FluidSlotWidget widget = new FluidSlotWidget(slot.x, slot.y, menu, tankWidgets.size());
            if (slot.output) widget.output();
            tankWidgets.add(widget);
            addRenderableWidget(widget);
        }

        if (menu.getRedstoneModes().length > 0) {
            redstoneButton = new RedstoneModeButton(leftPos + imageWidth - 24, topPos + 6, menu);
            addRenderableWidget(redstoneButton);
        }
        tierDropdown = addRenderableWidget(new EnergyTierDropdown(
                leftPos + (imageWidth - EnergyTierDropdown.WIDTH) / 2, topPos + 71, menu.getPort(), menu.containerId));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return tierDropdown.clickOverlay(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        super.renderLabels(guiGraphics, mouseX, mouseY);
        renderFluidTanks(guiGraphics, mouseX, mouseY, false);
    }

    private void renderFluidTanks(GuiGraphics guiGraphics, int mouseX, int mouseY, boolean tooltip) {
        var controller = menu.getController();
        if (tankWidgets.isEmpty() || controller == null || !controller.hasFluidTanks()) return;
        FluidCapabilityHandler tanks = controller.contentHandler.getFluidHandler();
        for (int tank = 0; tank < tankWidgets.size() && tank < tanks.getTanks(); tank++) {
            FluidSlotWidget widget = tankWidgets.get(tank);
            if (tooltip) {
                GuiFluidRenderer.renderFluidTooltip(guiGraphics, mouseX, mouseY, widget.X(), widget.Y(), 16, 16,
                        tanks.getFluidInTank(tank), tanks.getTankCapacity(tank));
            } else {
                GuiFluidRenderer.renderFluidTank(guiGraphics, widget.x, widget.y, 16, 16,
                        tanks.getFluidInTank(tank), tanks.getTankCapacity(tank));
            }
        }
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;
        guiGraphics.blit(TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        if (tierDropdown.isOpen()) return;
        renderTooltip(guiGraphics, mouseX, mouseY);
        renderFluidTanks(guiGraphics, mouseX, mouseY, true);
    }
}
