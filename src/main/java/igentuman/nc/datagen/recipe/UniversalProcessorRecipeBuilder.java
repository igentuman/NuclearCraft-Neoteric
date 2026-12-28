package igentuman.nc.datagen.recipe;

import igentuman.nc.api.recipe.FluidOutput;
import igentuman.nc.api.recipe.ItemOutput;
import igentuman.nc.recipe.UniversalProcessorRecipe;
import net.minecraft.advancements.triggers.Criterion;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeBuilder;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.conditions.NotCondition;
import net.neoforged.neoforge.common.conditions.TagEmptyCondition;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static igentuman.nc.datagen.recipe.ModRecipeProvider.fluidTag;
import static igentuman.nc.datagen.recipe.ModRecipeProvider.materialTag;

/** Fluent builder that assembles and serializes universal processor recipes with item/fluid I/O. */
public class UniversalProcessorRecipeBuilder implements RecipeBuilder {

    private final String processorName;
    private final List<SizedIngredient> itemInputs = new ArrayList<>();
    private final List<SizedFluidIngredient> fluidInputs = new ArrayList<>();
    private final List<ItemOutput> itemOutputs = new ArrayList<>();
    private final List<FluidOutput> fluidOutputs = new ArrayList<>();
    private int processTime = 200;
    private int energyPerTick = 20;

    private UniversalProcessorRecipeBuilder(String processorName) {
        this.processorName = processorName;
    }

    public static UniversalProcessorRecipeBuilder processor(String name) {
        return new UniversalProcessorRecipeBuilder(name);
    }

    public static UniversalProcessorRecipeBuilder controller(String name) {
        return new UniversalProcessorRecipeBuilder(name);
    }

    // --- Item inputs ---

    public UniversalProcessorRecipeBuilder itemInput(ItemLike item) {
        return itemInput(item, 1);
    }

    public UniversalProcessorRecipeBuilder itemInput(ItemLike item, int count) {
        TagKey<Item> tag = materialTag(item);
        itemInputs.add(new SizedIngredient(tag == null ? Ingredient.of(item) : RecipeGen.ingredient(tag), count));
        return this;
    }

    public UniversalProcessorRecipeBuilder itemInput(TagKey<Item> tag) {
        return itemInput(tag, 1);
    }

    public UniversalProcessorRecipeBuilder itemInput(TagKey<Item> tag, int count) {
        itemInputs.add(new SizedIngredient(RecipeGen.ingredient(tag), count));
        return this;
    }

    // --- Fluid inputs ---

    public UniversalProcessorRecipeBuilder fluidInput(Fluid fluid, int amount) {
        TagKey<Fluid> tag = fluidTag(fluid);
        if (tag != null) return fluidInput(tag, amount);
        fluidInputs.add(SizedFluidIngredient.of(fluid, amount));
        return this;
    }

    public UniversalProcessorRecipeBuilder fluidInput(FluidStack fluidStack) {
        return fluidInput(fluidStack.getFluid(), fluidStack.getAmount());
    }

    public UniversalProcessorRecipeBuilder fluidInput(TagKey<Fluid> tag, int amount) {
        fluidInputs.add(RecipeGen.fluidIngredient(tag, amount));
        return this;
    }

    public UniversalProcessorRecipeBuilder fluidInput(String fluid, int amount) {
        TagKey<Fluid> tag = TagKey.create(Registries.FLUID, Identifier.fromNamespaceAndPath("c", fluid));
        fluidInputs.add(RecipeGen.fluidIngredient(tag, amount));
        return this;
    }

    // --- Item outputs ---

    public UniversalProcessorRecipeBuilder itemOutput(ItemLike item) {
        return itemOutput(item, 1);
    }

    public UniversalProcessorRecipeBuilder itemOutput(ItemLike item, int count) {
        TagKey<Item> tag = materialTag(item);
        itemOutputs.add(tag == null ? ItemOutput.of(item, count) : ItemOutput.of(tag, count));
        return this;
    }

    public UniversalProcessorRecipeBuilder itemOutput(TagKey<Item> tag, int count) {
        itemOutputs.add(ItemOutput.of(tag, count));
        return this;
    }

    // --- Fluid outputs ---

    public UniversalProcessorRecipeBuilder fluidOutput(Fluid fluid, int amount) {
        TagKey<Fluid> tag = fluidTag(fluid);
        fluidOutputs.add(tag == null ? FluidOutput.of(fluid, amount) : FluidOutput.of(tag, amount));
        return this;
    }

    public UniversalProcessorRecipeBuilder fluidOutput(FluidStack fluidStack) {
        return fluidOutput(fluidStack.getFluid(), fluidStack.getAmount());
    }

    public UniversalProcessorRecipeBuilder fluidOutput(TagKey<Fluid> tag, int amount) {
        fluidOutputs.add(FluidOutput.of(tag, amount));
        return this;
    }

    // --- Parameters ---

    public UniversalProcessorRecipeBuilder processTime(int ticks) {
        this.processTime = ticks;
        return this;
    }

    public UniversalProcessorRecipeBuilder energyPerTick(int energy) {
        this.energyPerTick = energy;
        return this;
    }

    // --- RecipeBuilder overrides ---

    @Override
    public RecipeBuilder unlockedBy(String name, Criterion<?> criterion) {
        // Processor recipes don't use advancement unlocking
        return this;
    }

    @Override
    public RecipeBuilder group(@Nullable String groupName) {
        return this;
    }

    /** Processor recipes are always saved under an explicit {@code <processor>/<name>} id. */
    @Override
    public ResourceKey<Recipe<?>> defaultId() {
        throw new UnsupportedOperationException("Processor recipes need an explicit id");
    }

    @Override
    public void save(RecipeOutput recipeOutput, ResourceKey<Recipe<?>> id) {
        UniversalProcessorRecipe recipe = new UniversalProcessorRecipe(
                processorName,
                List.copyOf(itemInputs),
                List.copyOf(fluidInputs),
                List.copyOf(itemOutputs),
                List.copyOf(fluidOutputs),
                processTime,
                energyPerTick
        );
        // Item tag outputs get a load-time tag-empty guard so the recipe drops if the tag is empty.
        // Fluid tag outputs keep the runtime isComplete() gate (unchanged output; the generic
        // 26.1 TagEmptyCondition could guard them too).
        List<ICondition> conditions = new ArrayList<>();
        for (ItemOutput output : itemOutputs) {
            if (output.isTag()) {
                conditions.add(new NotCondition(new TagEmptyCondition<>(output.tag())));
            }
        }
        recipeOutput.accept(id, recipe, null, conditions.toArray(new ICondition[0]));
    }

    /**
     * Convenience method: saves the recipe with an auto-generated ID based on processor name and a suffix.
     */
    @Override
    public void save(RecipeOutput recipeOutput, String recipeName) {
        save(recipeOutput, RecipeGen.key(processorName + "/" + recipeName));
    }
}
