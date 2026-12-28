package igentuman.nc.datagen.tag;

import igentuman.nc.item.PaxelItem;
import igentuman.nc.item.QNPItem;
import igentuman.nc.multiblock.fission.FissionTags;
import igentuman.nc.registration.*;
import igentuman.nc.setup.ModEntries;
import igentuman.nc.setup.NCJukeboxSongs;
import igentuman.nc.util.WrenchUtil;
import igentuman.nc.setup.entries.Particles;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.BlockTagCopyingItemTagProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.Tags;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import static igentuman.nc.NuclearCraft.MODID;
import static igentuman.nc.NuclearCraft.rl;

/** Generates item tags for tools, armor, materials, isotopes, and fission fuels. */
public class ModItemTagProvider extends BlockTagCopyingItemTagProvider {
    public ModItemTagProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider, CompletableFuture<TagLookup<Block>> blockTags) {
        super(output, lookupProvider, blockTags, MODID);
    }

    @Override
    public void addTags(HolderLookup.Provider provider) {
        copy(FissionTags.CASING, FissionTags.CASING_ITEM);
        copy(FissionTags.MODERATORS, FissionTags.MODERATORS_ITEM);

        for (ModEntry entry : ModEntries.ENTRIES.values()) {
            if (entry.item() != null && (entry.item().get() instanceof PaxelItem || entry.item().get() instanceof QNPItem)) {
                tag(ItemTags.PICKAXES).add(entry.item().getKey());
            }
            if (entry.toolSetEntry() instanceof ToolSetEntry toolSet) {
                tag(ItemTags.SWORDS).add(toolSet.sword().getKey());
                tag(ItemTags.PICKAXES).add(toolSet.pickaxe().getKey());
                tag(ItemTags.AXES).add(toolSet.axe().getKey());
                tag(ItemTags.SHOVELS).add(toolSet.shovel().getKey());
                tag(ItemTags.HOES).add(toolSet.hoe().getKey());
            }
            if (entry.armorSetEntry() instanceof ArmorSetEntry armorSet) {
                tag(ItemTags.HEAD_ARMOR).add(armorSet.helmet().getKey());
                tag(ItemTags.CHEST_ARMOR).add(armorSet.chestplate().getKey());
                tag(ItemTags.LEG_ARMOR).add(armorSet.leggings().getKey());
                tag(ItemTags.FOOT_ARMOR).add(armorSet.boots().getKey());
            }

            MaterialEntry material = entry.materialEntry();
            if (material == null) continue;

            String name = material.name;

            if (material.hasIngot()) {
                tag(Tags.Items.INGOTS).add(material.ingot().getKey());
                tag(materialTag("ingots/" + name)).add(material.ingot().getKey());
            }

            if (material.hasGem()) {
                tag(Tags.Items.GEMS).add(material.gem().getKey());
                tag(materialTag("gems/" + name)).add(material.gem().getKey());
            }

            if (material.hasNugget()) {
                tag(Tags.Items.NUGGETS).add(material.nugget().getKey());
                tag(materialTag("nuggets/" + name)).add(material.nugget().getKey());
            }

            if (material.hasDust()) {
                tag(Tags.Items.DUSTS).add(material.dust().getKey());
                tag(materialTag("dusts/" + name)).add(material.dust().getKey());
            }

            if (material.hasRawOre()) {
                tag(Tags.Items.RAW_MATERIALS).add(material.rawOre().getKey());
                tag(materialTag("raw_materials/" + name)).add(material.rawOre().getKey());
            }

            if (material.hasPlate()) {
                tag(materialTag("plates")).add(material.plate().getKey());
                tag(materialTag("plates/" + name)).add(material.plate().getKey());
            }

            if (material.hasOre()) {
                tag(Tags.Items.ORES).add(material.oreItem().getKey());
                tag(materialTag("ores/" + name)).add(material.oreItem().getKey());
            }

            if (material.hasDeepslateOre()) {
                tag(Tags.Items.ORES).add(material.deepslateOreItem().getKey());
                tag(materialTag("ores/" + name)).add(material.deepslateOreItem().getKey());
            }

            if (material.hasBlock()) {
                tag(Tags.Items.STORAGE_BLOCKS).add(material.storageItem().getKey());
                tag(materialTag("storage_blocks/" + name)).add(material.storageItem().getKey());
            }
        }
        // Recipe inputs name these common tags, but nothing in a core pack fills them. 26.1 resolves
        // recipe tags while loading, so an undefined tag rejects the whole recipe (e.g. the borax ore
        // vein). Declare them empty; other mods' tag files merge into them.
        for (String path : List.of("ores/aluminum", "ores/nickel", "ores/sodium", "gems/ruby")) {
            tag(materialTag(path));
        }
        for (IsotopeEntry isotope : ModEntries.ISOTOPES.values()) {
            TagKey<Item> isoTag = materialTag("isotopes/" + isotope.name);
            isotope.variants().values().forEach(item -> tag(isoTag).add(item.getKey()));
        }
        for (FissionFuelEntry fuel : ModEntries.FISSION_FUEL.values()) {
            TagKey<Item> fuelTag = materialTag("fission_fuel/" + fuel.group + "/" + fuel.name.replace("-", "_"));
            fuel.fuelItems().values().forEach(item -> tag(fuelTag).add(item.getKey()));
            TagKey<Item> depletedFuelTag = materialTag("fission_fuel/depleted_" + fuel.group + "/" + fuel.name.replace("-", "_"));
            fuel.depletedItems().values().forEach(item -> tag(depletedFuelTag).add(item.getKey()));
        }
        TagKey<Item> musicDiscs = ItemTags.create(Identifier.withDefaultNamespace("music_discs"));
        for (String name : NCJukeboxSongs.RECORDS.keySet()) {
            tag(musicDiscs).add(ModEntries.get(name).item().getKey());
        }

        tag(WrenchUtil.WRENCH).add(ModEntries.get("multitool").item().getKey());

        TagKey<Item> ionSources = ItemTags.create(rl("ion_sources"));
        for (String name : Particles.ITEM_SOURCES) {
            ResourceKey<Item> source = ModEntries.get(name).item().getKey();
            tag(ionSources).add(source);
            String legacyName = switch (name) {
                case "source_calcium_48" -> "calcium_48";
                case "source_iridium_192" -> "iridium_192";
                default -> name;
            };
            tag(ItemTags.create(rl("ion_sources/" + legacyName))).add(source);
        }
    }

    private static TagKey<Item> materialTag(String path) {
        return ItemTags.create(Identifier.fromNamespaceAndPath("c", path));
    }
}
