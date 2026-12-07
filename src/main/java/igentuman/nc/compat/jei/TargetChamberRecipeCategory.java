package igentuman.nc.compat.jei;

import igentuman.nc.NuclearCraft;
import igentuman.nc.compat.ParticleCompatUtil;
import igentuman.nc.compat.TargetChamberRecipeLayout;
import igentuman.nc.compat.jei.particle.ParticleType;
import igentuman.nc.api.recipe.FluidOutput;
import igentuman.nc.api.recipe.ItemOutput;
import igentuman.nc.recipe.particle.TargetChamberRecipe;
import igentuman.nc.setup.ModEntries;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.phys.Vec2;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.jetbrains.annotations.Nullable;

import static igentuman.nc.compat.TargetChamberRecipeLayout.*;
import static igentuman.nc.util.TextUtils.__;

public class TargetChamberRecipeCategory implements IRecipeCategory<RecipeHolder<TargetChamberRecipe>> {

    public static final IRecipeHolderType<TargetChamberRecipe> TYPE =
            IRecipeHolderType.create(NuclearCraft.rl("target_chamber"));

    private final IDrawable icon;

    public TargetChamberRecipeCategory(IGuiHelper guiHelper) {
        this.icon = guiHelper.createDrawableItemStack(
                new ItemStack(ModEntries.get("target_chamber_controller").item().get()));
    }

    @Override
    public IRecipeHolderType<TargetChamberRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return __("block." + NuclearCraft.MODID + ".target_chamber_controller");
    }

    @Override
    public @Nullable IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<TargetChamberRecipe> holder, IFocusGroup focuses) {
        TargetChamberRecipe recipe = holder.value();
        int x = INPUT_X;
        for (SizedIngredient si : recipe.itemInputs()) {
            JeiRecipeSlots.addItems(builder.addSlot(RecipeIngredientRole.INPUT, x, ITEM_Y), si);
            x += SLOT_SPACING;
        }
        int fluidX = INPUT_X;
        for (SizedFluidIngredient sfi : recipe.fluidInputs()) {
            var slot = builder.addSlot(RecipeIngredientRole.INPUT, fluidX, FLUID_Y);
            JeiRecipeSlots.addFluids(slot, sfi);
            slot.setFluidRenderer(sfi.amount(), false, 16, 16);
            fluidX += SLOT_SPACING;
        }

        int outX = OUTPUT_X;
        for (ItemOutput out : recipe.itemOutputs()) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, outX, ITEM_Y).addItemStacks(out.members());
            outX += SLOT_SPACING;
        }
        int fluidOutX = OUTPUT_X;
        for (FluidOutput out : recipe.fluidOutputs()) {
            var slot = builder.addSlot(RecipeIngredientRole.OUTPUT, fluidOutX, FLUID_Y);
            var members = out.members();
            int amount = members.isEmpty() ? 0 : members.getFirst().getAmount();
            for (FluidStack fs : members) {
                JeiRecipeSlots.addFluid(slot, fs);
            }
            if (amount > 0) slot.setFluidRenderer(amount, false, 16, 16);
            fluidOutX += SLOT_SPACING;
        }

        builder.addSlot(RecipeIngredientRole.INPUT, (int) BEAM_POSITION.x, (int) BEAM_POSITION.y)
                .addIngredients(ParticleType.PARTICLE, ParticleCompatUtil.stacksOf(recipe.particleInput()));

        for (int i = 0; i < recipe.particleOutputs().size() && i < BYPRODUCT_POSITIONS.size(); i++) {
            var byproduct = recipe.particleOutputs().get(i);
            if (byproduct.isEmpty()) continue;
            Vec2 pos = BYPRODUCT_POSITIONS.get(i);
            builder.addSlot(RecipeIngredientRole.OUTPUT, (int) pos.x, (int) pos.y)
                    .add(ParticleType.PARTICLE, byproduct);
        }
    }

    @Override
    public void draw(RecipeHolder<TargetChamberRecipe> holder, IRecipeSlotsView recipeSlotsView, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
        TargetChamberRecipeLayout.draw(graphics, holder.value());
    }
}
