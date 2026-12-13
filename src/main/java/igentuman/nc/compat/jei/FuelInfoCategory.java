package igentuman.nc.compat.jei;

import igentuman.nc.util.TextUtils;
import igentuman.nc.NuclearCraft;
import igentuman.nc.setup.ModEntries;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;

import static igentuman.nc.util.TextUtils.__;

public class FuelInfoCategory implements IRecipeCategory<FuelInfoRecipe> {

    public static final RecipeType<FuelInfoRecipe> TYPE =
            RecipeType.create(NuclearCraft.MODID, "fuel_info", FuelInfoRecipe.class);

    private static final int WIDTH = 176;
    private static final int ROW_HEIGHT = 26;
    private static final int HEADER = 12;
    private static final int MAX_ROWS = 5;

    private final IDrawable icon;
    private final IDrawable slot;

    public FuelInfoCategory(IGuiHelper guiHelper) {
        this.icon = guiHelper.createDrawableItemStack(firstFuelStack());
        this.slot = guiHelper.getSlotDrawable();
    }

    @Override
    public RecipeType<FuelInfoRecipe> getRecipeType() { return TYPE; }

    @Override
    public Component getTitle() {
        return __("jei.category." + NuclearCraft.MODID + ".fuel_info");
    }

    @Override
    public int getWidth() { return WIDTH; }

    @Override
    public int getHeight() { return HEADER + MAX_ROWS * ROW_HEIGHT + 10; }

    @Override
    public @Nullable IDrawable getIcon() { return icon; }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, FuelInfoRecipe recipe, IFocusGroup focuses) {
        builder.addInvisibleIngredients(RecipeIngredientRole.CATALYST)
                .addItemStack(recipe.getBaseItem());

        int y = HEADER;
        for (FuelInfoRecipe.Variant v : recipe.getVariants()) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, 2, y)
                    .addItemStack(v.item);
            y += ROW_HEIGHT;
        }
    }

    @Override
    public void draw(FuelInfoRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics graphics, double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        graphics.drawString(font, __("jei.nuclearcraft.fuel_info.title", recipe.getName().toUpperCase()), 2, 1, 0xFF404040, false);

        int y = HEADER;
        int textX = 24;
        for (FuelInfoRecipe.Variant v : recipe.getVariants()) {
            slot.draw(graphics, 1, y - 1);
            graphics.drawString(font, __(v.labelKey).getString(), textX, y + 3, 0xFF202020, false);
            graphics.pose().pushPose();
            graphics.pose().scale(0.7F, 0.7F, 1F);
            int sx = (int) ((textX - 20) / 0.7F);
            int sy = (int) ((y + 10) / 0.7F);
            String stats;
            if (v.triso) {
                stats = __("jei.nuclearcraft.fuel_info.row_triso",
                        v.def.criticality,
                        formatHeat(v.def.heat),
                        v.def.depletion
                ).getString();
            } else {
                stats = __("jei.nuclearcraft.fuel_info.row",
                        TextUtils.formatEnergyRate(v.def.forgeEnergy),
                        formatHeat(v.def.heat),
                        v.def.depletion
                ).getString();
            }
            graphics.drawString(font, stats, sx, sy + 10, Color.darkGray.getRGB(), false);
            graphics.pose().popPose();
            y += ROW_HEIGHT;
        }
    }

    private static ItemStack firstFuelStack() {
        return ModEntries.FISSION_FUEL.values().stream().findFirst()
                .map(e -> new ItemStack(e.fuelItems().get("").get()))
                .orElse(ItemStack.EMPTY);
    }

    private static String formatHeat(double heat) {
        if (heat >= 1000) return String.format("%.1fk", heat / 1000);
        return String.format("%.0f", heat);
    }
}
