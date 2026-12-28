package igentuman.nc.compat.jei;

import igentuman.nc.multiblock.MultiblockEntry;
import igentuman.nc.util.MultiblockStructure;
import mezz.jei.api.runtime.IIngredientManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

import static igentuman.nc.NuclearCraft.rl;

/** JEI recipe holding a multiblock's example structure and its searchable components. */
public class MultiblockStructureRecipe {
    private final Identifier id;
    private final CompoundTag structureNbt;
    private final String name;
    private final MultiblockStructure structure;
    public int currentLayer = 0;
    private final Ingredient ingredients;
    private final ItemStack controller;
    private IIngredientManager ingredientManager;

    public MultiblockStructureRecipe(MultiblockEntry entry, MultiblockStructure structure) {
        this.id = rl(entry.name());
        this.structureNbt = structure.getStructureNbt();
        this.name = entry.name();
        this.structure = new MultiblockStructure(structureNbt);
        this.currentLayer = structure.getMaxY();
        this.controller = new ItemStack(entry.controllerEntry().item().get());
        this.ingredients = Ingredient.of(structure.getBlocks().values().stream()
                .map(state -> state.getBlock().asItem())
                .filter(item -> item != Items.AIR)
                .distinct());
    }

    public ItemStack getController() {
        return controller;
    }

    public Identifier getId() {
        return id;
    }
    
    public CompoundTag getStructureNbt() {
        return structureNbt;
    }
    
    public String getName() {
        return name;
    }

    public MultiblockStructure getStructure() {
        return structure;
    }

    public void slice() {
        if(structure.getMaxY() < currentLayer) {
            currentLayer = structure.getMaxY();
        }
        currentLayer--;
        if (currentLayer < structure.getMinY()) {
            currentLayer = structure.getMaxY();
        }
    }

    public Ingredient getIngredients() {
        return ingredients;
    }

    public IIngredientManager getIngredientManager() {
        return ingredientManager;
    }
}