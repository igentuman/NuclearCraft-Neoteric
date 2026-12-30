package igentuman.nc.screen;

import igentuman.nc.util.TextUtils;
import igentuman.nc.block_entity.fusion.FusionReactorControllerBE;
import igentuman.nc.container.FusionReactorContainer;
import igentuman.nc.container.MultiblockControllerContainer;
import igentuman.nc.screen.element.EnergyTierDropdown;
import igentuman.nc.screen.element.CoolantBar;
import igentuman.nc.screen.element.FluidTankBar;
import igentuman.nc.screen.element.FusionAmplifierSlider;
import igentuman.nc.screen.element.TemperatureBar;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

import static igentuman.nc.NuclearCraft.rl;
import static igentuman.nc.util.TextUtils.__;
import static igentuman.nc.util.TextUtils.scaledFormat;

/** Fusion reactor core screen with coolant/temperature/fuel/product bars, an amplifier slider and status readouts. */
public class FusionReactorScreen extends MultiblockControllerScreen {

    private static final ResourceLocation TEXTURE = rl("textures/gui/fusion_reactor.png");
    private static final int PANEL_TEXT = 0xFFFFFF;

    private static final int BAR_WIDTH = 8;
    private static final int BAR_HEIGHT = 70;
    private static final int BAR_HALF_HEIGHT = 35;
    private static final int BAR_TOP = 10;
    private static final int OUTPUT_LEFT = 191;
    private static final int OUTPUT_TOP = 55;

    private FusionAmplifierSlider amplifierSlider;

    private EnergyTierDropdown tierDropdown;

    public FusionReactorScreen(MultiblockControllerContainer menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        imageWidth = 214;
        imageHeight = 186;
        inventoryLabelY = 96;
    }

    @Override
    protected void init() {
        super.init();
        amplifierSlider = new FusionAmplifierSlider(leftPos + 77, topPos + 42, 100, 10,
                menu.getPosition(), () -> be() != null ? be().amplificationAdjustment : 50);
        addRenderableWidget(amplifierSlider);
        progressBar.visible = false;
        infoCheckbox.setX(leftPos+6);
        infoCheckbox.setY(topPos + 112);

        tierDropdown = addWidget(new EnergyTierDropdown(
                leftPos + 32 - EnergyTierDropdown.WIDTH / 2, topPos + BAR_TOP + BAR_HEIGHT + 1, be(), menu.containerId));
        addFluidBars();
    }

    /** Coolant + temperature next to the energy bar, fuel inputs beside them, products on the right. */
    private void addFluidBars() {
        FusionReactorContainer c = fusionMenu();
        int w = BAR_WIDTH;
        int top = topPos + BAR_TOP;
        addFluidTankInteraction(18, BAR_TOP, w / 2, BAR_HEIGHT, FusionReactorContainer.TANK_COOLANT);
        addFluidTankInteraction(18 + w / 2, BAR_TOP, w - w / 2, BAR_HEIGHT, FusionReactorContainer.TANK_HOT_COOLANT);

        // Full-height bars next to the energy bar (energy sits at leftPos + 8).
        addRenderableWidget(new CoolantBar(leftPos + 18, top, w, BAR_HEIGHT,
                () -> c.fluid(FusionReactorContainer.TANK_COOLANT),
                () -> c.fluid(FusionReactorContainer.TANK_HOT_COOLANT),
                () -> c.capacity(FusionReactorContainer.TANK_COOLANT)));
        addRenderableWidget(new TemperatureBar(leftPos + 28, top, w, BAR_HEIGHT,
                c::plasmaTemperature, c::maxPlasmaTemperature));

        // Input fuel bars: same width, half height.
        addRenderableWidget(new FluidTankBar(leftPos + 38, top, w, BAR_HEIGHT,
                () -> c.fluid(FusionReactorContainer.TANK_FUEL_A),
                () -> c.capacity(FusionReactorContainer.TANK_FUEL_A)).interactive(menu, FusionReactorContainer.TANK_FUEL_A));
        addRenderableWidget(new FluidTankBar(leftPos + 48, top, w, BAR_HEIGHT,
                () -> c.fluid(FusionReactorContainer.TANK_FUEL_B),
                () -> c.capacity(FusionReactorContainer.TANK_FUEL_B)).interactive(menu, FusionReactorContainer.TANK_FUEL_B));

        // Output product bars on the right: same width, half height.
        int outY = topPos + BAR_TOP;
        for (int i = 0; i < FusionReactorContainer.PRODUCT_COUNT; i++) {
            int tank = FusionReactorContainer.TANK_PRODUCT_FIRST + i;
            int left = i * 10;
            if(i > 1) {
                left -= 20;
                outY =  topPos + BAR_HALF_HEIGHT + 12;
            }
            addRenderableWidget(new FluidTankBar(leftPos + OUTPUT_LEFT + left, outY, w, BAR_HALF_HEIGHT,
                    () -> c.fluid(tank),
                    () -> c.capacity(tank)).interactive(menu, tank));
        }
    }

    @Override
    public List<Component> infoCheckboxTooltip() {
        List<Component> tooltip = super.infoCheckboxTooltip();
        if (!menu.isFormed() || !(be() instanceof FusionReactorControllerBE be)) return tooltip;

        if (be.magnetsPower > 0) {
            tooltip.add(__("tooltip.nuclearcraft.electromagnet.magnetic_field", scaledFormat(be.magneticFieldStrength)).withStyle(ChatFormatting.BLUE));
            tooltip.add(__("tooltip.nuclearcraft.electromagnet.power", TextUtils.formatEnergyRate(be.magnetsPower)).withStyle(ChatFormatting.AQUA));
            tooltip.add(__("tooltip.nuclearcraft.electromagnet.max_temp", scaledFormat(be.maxMagnetsTemp)).withStyle(ChatFormatting.GOLD));
        } else {
            tooltip.add(__("tooltip.nuclearcraft.electromagnet.not_found").withStyle(ChatFormatting.RED));
        }

        tooltip.add(Component.literal("----------------------"));

        if (be.amplifierCount > 0) {
            tooltip.add(__("tooltip.nuclearcraft.rf_amplifier.voltage", scaledFormat(be.rfVoltage)).withStyle(ChatFormatting.BLUE));
            tooltip.add(__("tooltip.nuclearcraft.rf_amplifier.power", TextUtils.formatEnergyRate(be.rfAmplifiersPower)).withStyle(ChatFormatting.AQUA));
            tooltip.add(__("tooltip.nuclearcraft.rf_amplifier.max_temp", scaledFormat(be.minRFAmplifiersTemp)).withStyle(ChatFormatting.GOLD));
        } else {
            tooltip.add(__("tooltip.nuclearcraft.rf_amplifier.not_found").withStyle(ChatFormatting.RED));
        }
        return tooltip;
    }

    private FusionReactorContainer fusionMenu() {
        return (FusionReactorContainer) menu;
    }

    private FusionReactorControllerBE be() {
        return menu.getBlockEntity() instanceof FusionReactorControllerBE be ? be : null;
    }

    private static final float PANEL_SCALE = 0.75f;

    private void drawScaled(GuiGraphics guiGraphics, Component text, int cx, int y) {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().scale(PANEL_SCALE, PANEL_SCALE, 1f);
        drawCenteredString(guiGraphics, this.font, text, Math.round(cx / PANEL_SCALE), Math.round(y / PANEL_SCALE), PANEL_TEXT);
        guiGraphics.pose().popPose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // The expanded selector covers the gauges, which render their own hover tooltips.
        boolean overList = tierDropdown.isOpen() && tierDropdown.isMouseOver(mouseX, mouseY);
        super.render(graphics, overList ? -1 : mouseX, overList ? -1 : mouseY, partialTick);
        tierDropdown.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return tierDropdown.clickOverlay(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int cx = imageWidth / 2 + 20;
        drawScaled(guiGraphics, __("screen.nuclearcraft.fusion_reactor"), cx, this.titleLabelY);
        guiGraphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 4210752, false);

        if (!(be() instanceof FusionReactorControllerBE be)) return;

        drawScaled(guiGraphics, __("screen.nuclearcraft.fusion.rf_amplifiers", be.rfAmplificationRatio), cx, 20);
        drawScaled(guiGraphics, __("screen.nuclearcraft.fusion.rf_adjustment", be.amplificationAdjustment), cx, 30);
        if (be.functionalBlocksCharge < 100) {
            drawScaled(guiGraphics, __("screen.nuclearcraft.fusion.charging", be.functionalBlocksCharge), cx, 56);
        }
        if (be.running) {
            drawScaled(guiGraphics, __("screen.nuclearcraft.fusion.efficiency", (int) (be.efficiency * 100)), cx, 66);
            drawScaled(guiGraphics, __("screen.nuclearcraft.fusion.output", TextUtils.formatEnergyRate(be.energyPerTick)), cx, 76);
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (amplifierSlider != null && amplifierSlider.isSliderDragging()) {
            return amplifierSlider.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;
        guiGraphics.blit(TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight);
    }
}
