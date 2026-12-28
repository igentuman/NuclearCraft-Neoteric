package igentuman.nc.datagen;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import igentuman.nc.registration.ArmorSetEntry;
import igentuman.nc.registration.FissionFuelEntry;
import igentuman.nc.registration.HeatSinkEntry;
import igentuman.nc.registration.IsotopeEntry;
import igentuman.nc.registration.MaterialEntry;
import igentuman.nc.registration.ToolSetEntry;
import igentuman.nc.setup.ModEntries;
import igentuman.nc.setup.NCJukeboxSongs;
import igentuman.nc.setup.entries.Particles;
import net.minecraft.data.DataGenerator;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.data.LanguageProvider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static igentuman.nc.NuclearCraft.MODID;
import static igentuman.nc.util.TextUtils.convertToName;

/** Generates the en_us language file: display names for blocks, items, fluids, and GUI labels. */
public class ModLanguageProvider  extends LanguageProvider {
    private static final Pattern CONFIG_ACRONYM = Pattern.compile("\\b(Fe|Eu|Lv|Mv|Hv|Ev|Hev|Hud|Url|Id|Ids|Expl|Ie|Rf)\\b");

    public ModLanguageProvider(DataGenerator gen, String locale) {
        super(gen.getPackOutput(), MODID, locale);
    }

    @Override
    protected void addTranslations() {
        labels();
        multiblockValidation();
        configuration();
        energy();
        heatSinks();
        msr();
        pipes();
        sounds();
        ponders();
        fissionDesigner();
        fuelInfo();
        compat();

        for (String particle : Particles.SPECIES) {
            add("nuclearcraft.particle." + particle + ".name", convertToName(particle));
        }
        particleDescriptions();

        add("processor.description.nuclear_furnace","Fast furnace that uses uranium ingots as fuel. Surprisingly safe, by furnace standards.");
        add("processor.description.alloy_smelter","Smelts and alloys items.");
        add("processor.description.centrifuge","Separates fluids into their components.");
        add("processor.description.fuel_reprocessor","Separates depleted fuel into its components.");
        add("processor.description.melter","Melts items into liquids.");
        add("processor.description.ingot_former","Forms solid items from molten liquids.");
        add("processor.description.crystallizer","Grows crystals from solutions.");
        add("processor.description.chemical_reactor","Mixes fluids and gases together.");
        add("processor.description.assembler","Assembles items from prepared components.");
        add("processor.description.decay_hastener","Accelerates the decay of radioactive materials. Half-lives are merely a suggestion.");
        add("processor.description.electrolyzer","Separates fluids and gases into their components.");
        add("processor.description.extractor","Extracts liquids from solid items.");
        add("processor.description.fluid_enricher","Enriches fluids and gases with solid items.");
        add("processor.description.fluid_infuser","Combines fluids with items to produce new items.");
        add("processor.description.irradiator","Transforms items and fluids using radiative flux. Must be placed in the reactor wall.");
        add("processor.description.isotope_separator","Splits items into isotopes.");
        add("processor.description.manufactory","Crushes items into dusts and other materials.");
        add("processor.description.pressurizer","Compresses items under high pressure.");
        add("processor.description.rock_crusher","Produces dusts from rocks.");
        add("processor.description.supercooler","Cools down fluids and gases.");
        add("processor.description.steam_turbine","Generates energy from steam pressure.");
        add("processor.description.gas_scrubber","Cleans contaminants from ventilation. Recommended in the unlikely event of a release.");
        add("processor.description.pump","Pumps fluids and gases from the environment.");
        add("processor.description.analyzer","Analyzes items and environmental samples.");
        add("processor.description.leacher","Leaches underground minerals with acids and pumps the slurry back to the surface.");
        add("processor.description.subatomic_liquifier","Decomposes elements into their subatomic constituents.");
        add("processor.description.creative_particle_source", "Emits a configurable particle beam for creative testing.");

        for (String name : NCJukeboxSongs.RECORDS.keySet()) {
            add("jukebox_song." + MODID + "." + name, convertToName(name));
        }
        for (String name : ModEntries.ENTRIES.keySet()) {
            if(ModEntries.get(name).hasBlock()) {
                add(ModEntries.get(name).block().get(), blockDisplayName(name));
                if(ModEntries.get(name).hasRecipes()) {
                    add("emi.category."+MODID+"."+name, convertToName(name));

                }
                continue;
            }
            if(ModEntries.get(name).hasItem()) {
                add(ModEntries.get(name).item().get(), convertToName(name));
                if (ModEntries.get(name).materialEntry() == null) continue;
            }
            if (ModEntries.get(name).toolSetEntry() instanceof ToolSetEntry toolSet) {
                add(toolSet.sword().get(),   convertToName(toolSet.name + "_sword"));
                add(toolSet.pickaxe().get(), convertToName(toolSet.name + "_pickaxe"));
                add(toolSet.axe().get(),     convertToName(toolSet.name + "_axe"));
                add(toolSet.shovel().get(),  convertToName(toolSet.name + "_shovel"));
                add(toolSet.hoe().get(),     convertToName(toolSet.name + "_hoe"));
                continue;
            }
            if (ModEntries.get(name).armorSetEntry() instanceof ArmorSetEntry armorSet) {
                add(armorSet.helmet().get(),     convertToName(armorSet.name + "_helmet"));
                add(armorSet.chestplate().get(), convertToName(armorSet.name + "_chestplate"));
                add(armorSet.leggings().get(),   convertToName(armorSet.name + "_leggings"));
                add(armorSet.boots().get(),      convertToName(armorSet.name + "_boots"));
                continue;
            }
            if (ModEntries.get(name).materialEntry() instanceof MaterialEntry materialEntry) {
                if (materialEntry.hasOre()) {
                    add(materialEntry.oreBlock().get(), convertToName(materialEntry.name + "_ore"));
                }
                if (materialEntry.hasDeepslateOre()) {
                    add(materialEntry.deepslateOreBlock().get(), convertToName(materialEntry.name + "_deepslate_ore"));
                }
                if (materialEntry.hasBlock()) {
                    add(materialEntry.storageBlock().get(), convertToName(materialEntry.name + "_block"));
                }
                if (materialEntry.hasIngot()) {
                    add(materialEntry.ingot().get(), convertToName(materialEntry.name + "_ingot"));
                }
                if (materialEntry.hasGem()) {
                    add(materialEntry.gem().get(), convertToName(materialEntry.name + "_gem"));
                }
                if (materialEntry.hasRawOre()) {
                    add(materialEntry.rawOre().get(), convertToName("raw_" + materialEntry.name));
                }
                if (materialEntry.hasDust()) {
                    add(materialEntry.dust().get(), convertToName(materialEntry.name + "_dust"));
                }
                if (materialEntry.hasPlate()) {
                    add(materialEntry.plate().get(), convertToName(materialEntry.name + "_plate"));
                }
                if (materialEntry.hasNugget()) {
                    add(materialEntry.nugget().get(), convertToName(materialEntry.name + "_nugget"));
                }
                if (materialEntry.hasFluid()) {
                    var fluid = materialEntry.materialFluid();
                    String fluidName = materialEntry.fluidDefinition.resolveName(materialEntry.name);
                    add(fluid.bucket().get(), convertToName(fluidName + "_bucket"));
                    add("fluid_type.nuclearcraft." + fluidName, convertToName(fluidName));
                }
            }
        }
        for (IsotopeEntry isotope : ModEntries.ISOTOPES.values()) {
            isotope.variants().forEach((suffix, item) ->
                    add(item.get(), convertToName(isotope.itemId + suffix)));
            for (MaterialEntry mat : isotope.fluids()) {
                String fluidName = mat.fluidDefinition.resolveName(mat.name);
                add(mat.bucket().get(), convertToName(fluidName + "_bucket"));
                add("fluid_type.nuclearcraft." + fluidName, convertToName(fluidName));
            }
        }
        for (FissionFuelEntry fuel : ModEntries.FISSION_FUEL.values()) {
            fuel.fuelItems().forEach((variant, item) ->
                    add(item.get(), fuelDisplayName("Fuel", fuel.group, fuel.name, variant)));
            fuel.depletedItems().forEach((variant, item) ->
                    add(item.get(), fuelDisplayName("Depleted", fuel.group, fuel.name, variant)));
            for (MaterialEntry mat : fuel.fluids()) {
                String fluidName = mat.fluidDefinition.resolveName(mat.name);
                add(mat.bucket().get(), convertToName(fluidName + "_bucket"));
                add("fluid_type.nuclearcraft." + fluidName, convertToName(fluidName));
            }
        }
    }

    private void configuration() {
        String prefix = MODID + ".configuration.";
        add(prefix + "title", "%s Configuration");
        Set<String> labels = new HashSet<>();
        Set<String> buttons = new HashSet<>();
        Map<String, String> tooltips = new HashMap<>();
        for (ModConfig.Type type : ModConfig.Type.values()) {
            for (ModConfig config : ModConfigs.getConfigSet(type)) {
                if (!MODID.equals(config.getModId())) continue;

                String filename = config.getFileName();
                String key = prefix + "section." + filename.replaceAll("[^a-zA-Z0-9]+", ".")
                        .replaceFirst("^\\.", "").replaceFirst("\\.$", "").toLowerCase(Locale.ROOT);
                String name = switch (filename) {
                    case MODID + "/worldgen.toml" -> "World Generation";
                    case MODID + "/entries.toml" -> "Content";
                    default -> convertToName(filename.substring(filename.lastIndexOf('/') + 1, filename.length() - 5));
                };
                add(key, name);
                add(key + ".title", name + " Configuration");

                ModConfigSpec spec = (ModConfigSpec) config.getSpec();
                configurationEntries(spec, spec.getSpec(), List.of(), labels, buttons, tooltips);
            }
        }
        labels.forEach(key -> add(prefix + key, configDisplayName(key)));
        buttons.forEach(key -> add(prefix + key + ".button", "Edit"));
        tooltips.forEach((key, tooltip) -> {
            if (!tooltip.isBlank()) add(prefix + key + ".tooltip", tooltip);
        });
    }

    private void configurationEntries(ModConfigSpec spec, UnmodifiableConfig section, List<String> parent,
                                      Set<String> labels, Set<String> buttons, Map<String, String> tooltips) {
        for (var entry : section.entrySet()) {
            String key = entry.getKey();
            labels.add(key);
            String comment;
            if (entry.getRawValue() instanceof UnmodifiableConfig child) {
                List<String> path = new ArrayList<>(parent);
                path.add(key);
                buttons.add(key);
                comment = spec.getLevelComment(path);
                configurationEntries(spec, child, path, labels, buttons, tooltips);
            } else {
                ModConfigSpec.ValueSpec value = entry.getValue();
                if (value instanceof ModConfigSpec.ListValueSpec) buttons.add(key);
                comment = value.getComment();
            }
            String tooltip = comment == null ? "" : comment.replaceAll("(?m)^ (Default|Range): .*\\R?", "").strip();
            // NeoForge shares default keys across sections. Keep the spec comments when descriptions differ.
            tooltips.merge(key, tooltip, (first, second) -> first.equals(second) ? first : "");
        }
    }

    private static String configDisplayName(String key) {
        String name = switch (key) {
            case "allow_to_leach_ie_veins" -> "Leach Immersive Engineering Veins";
            case "boiling_mult" -> "Boiling Multiplier";
            case "general", "common" -> "General";
            case "misc" -> "Miscellaneous";
            default -> blockDisplayName(key);
        };
        return CONFIG_ACRONYM.matcher(name.replace("DUration", "Duration"))
                .replaceAll(match -> match.group().toUpperCase(Locale.ROOT));
    }

    /** Builds a readable fuel name, e.g. {@code "Fuel Uranium HEU-233 OX"}. */
    private static String fuelDisplayName(String typeWord, String group, String name, String variant) {
        StringBuilder sb = new StringBuilder(typeWord).append(' ')
                .append(convertToName(group)).append(' ')
                .append(name.toUpperCase());
        if (!variant.isEmpty()) {
            sb.append(' ').append(variant.substring(1).toUpperCase());
        }
        return sb.toString();
    }

    private static String blockDisplayName(String name) {
        if (name.equals("expl")) return "EXPL";
        if (name.equals("multiblock_builder")) return "Fission Reactor Builder";
        switch (name) {
            case "target_chamber_casing": return "Particle Chamber Casing";
            case "target_chamber_casing_glass": return "Particle Chamber Glass";
            case "target_chamber_port": return "Particle Chamber Port";
            case "target_chamber_beam_port": return "Particle Chamber Beam Port";
        }
        if (name.startsWith("msr_")) {
            return "MSR " + convertToName(name.substring("msr_".length()));
        }
        if (name.endsWith("_rtg")) {
            return convertToName(name.substring(0, name.length() - "_rtg".length())) + " RTG";
        }
        return convertToName(name);
    }

    private void ponders() {
        add("nuclearcraft.ponder.fission_reactor.header", "Fission Reactor");
        add("nuclearcraft.ponder.fission_reactor.text_1", "Walls are mainly made of Fission Reactor Casing or Reactor Glass.");
        add("nuclearcraft.ponder.fission_reactor.text_2", "Place the Fission Reactor Controller anywhere you like to form the structure.");
        add("nuclearcraft.ponder.fission_reactor.text_3", "The Reactor Port is a universal block allowing you to load/unload fuel and liquids, read or send redstone signals, and attach computers.");
        add("nuclearcraft.ponder.fission_reactor.text_4", "Use as many ports as you like.");
        add("nuclearcraft.ponder.fission_reactor.text_5", "Start the reactor with a redstone signal to the controller or port (make sure to select redstone mode in the port GUI).");
        add("nuclearcraft.ponder.fission_reactor.text_6", "There are no strict requirements for how internal reactor blocks must be placed.");
        add("nuclearcraft.ponder.fission_reactor.text_7", "The Fuel Cell block is used for energy and heat generation.");
        add("nuclearcraft.ponder.fission_reactor.text_8", "Place as many fuel cells as you like anywhere inside the reactor.");
        add("nuclearcraft.ponder.fission_reactor.text_9", "The resulting energy and heat generation is multiplied by the number of fuel cells.");
        add("nuclearcraft.ponder.fission_reactor.text_10", "It affects the fuel depletion speed at the same rate.");
        add("nuclearcraft.ponder.fission_reactor.text_11", "Another way to get more energy and heat is to attach moderator blocks to fuel cells.");
        add("nuclearcraft.ponder.fission_reactor.text_12", "Each moderator block face connected to a fuel cell increases power generation by 17 % and the heat rate by 33 %.");
        add("nuclearcraft.ponder.fission_reactor.text_13", "Moderators between two fuel cells give an additional bonus.");
        add("nuclearcraft.ponder.fission_reactor.text_14", "The reactor will melt down without heatsinks. SL-1 was an isolated incident; do not be the second.");
        add("nuclearcraft.ponder.fission_reactor.text_15", "Each heatsink has specific placement rules to be active.");
        add("nuclearcraft.ponder.fission_reactor.text_16", "You are free to design your reactor as you like. Just make sure you place heatsinks according to their placement rules.");
        add("nuclearcraft.ponder.fission_reactor.text_17", "Fission Reactor irradiation feature.");
        add("nuclearcraft.ponder.fission_reactor.text_18", "An irradiation line is a set of three blocks in a row: Fuel Cell -> Moderator -> Irradiation Chamber.");
        add("nuclearcraft.ponder.fission_reactor.text_19", "Up to six irradiation lines for each Irradiation Chamber block.");
        add("nuclearcraft.ponder.fission_reactor.text_20", "Place the Irradiator anywhere in the reactor wall.");
        add("nuclearcraft.ponder.fission_reactor.text_21", "When the reactor is up and running, the Irradiator will use all irradiation lines to produce recipes.");
        add("nuclearcraft.ponder.fission_reactor.text_22", "Swap in a Pile-Driver Irradiation Chamber for 5x irradiation speed.");
        add("nuclearcraft.ponder.fusion_reactor.header", "Fusion Reactor");
        add("nuclearcraft.ponder.fusion_reactor.text_1", "The Fusion Core is the central part of the reactor.");
        add("nuclearcraft.ponder.fusion_reactor.text_2", "It automatically occupies a 3x3x3 volume around it.");
        add("nuclearcraft.ponder.fusion_reactor.text_3", "Add one Fusion Reactor Connector in each horizontal direction.");
        add("nuclearcraft.ponder.fusion_reactor.text_4", "You can have up to 10 connectors in each horizontal direction.");
        add("nuclearcraft.ponder.fusion_reactor.text_5", "Bigger ring - more energy and heat.");
        add("nuclearcraft.ponder.fusion_reactor.text_6", "Finally, build the Ring Chamber with a 3x3 cross-section.");
        add("nuclearcraft.ponder.fusion_reactor.text_7", "The chamber must be hollow to allow plasma to circulate.");
        add("nuclearcraft.ponder.fusion_reactor.text_8", "Fusion reactor functional blocks.");
        add("nuclearcraft.ponder.fusion_reactor.text_9", "Functional blocks must be placed anywhere in the corners of reactor ring.");
        add("nuclearcraft.ponder.fusion_reactor.text_10", "RF Amplifiers are used to heat the plasma. Insufficient amplification may prevent ignition.");
        add("nuclearcraft.ponder.fusion_reactor.text_11", "Electromagnets increase the plasma cross-section and stabilize the reaction.");
        add("nuclearcraft.ponder.fusion_reactor.text_12", "When the reactor is ready, charge it and pump in fuel and coolant.");
        add("nuclearcraft.ponder.fusion_reactor.text_13", "Start the reactor with a redstone signal to the Fusion Core. Signal strength directly affects RF amplification.");
        add("nuclearcraft.ponder.fusion_reactor.text_14", "RF amplification can also be adjusted in the reactor GUI.");
        add("nuclearcraft.ponder.target_chamber.text_1", "Target Chamber size can be from 5x5x5 up to 11x11x11.");
        add("nuclearcraft.ponder.target_chamber.text_2", "The center of the structure must be a Target Chamber Camera.");
        add("nuclearcraft.ponder.target_chamber.text_3", "Beam blocks must connect the camera to the beam ports in all 4 horizontal directions.");
        add("nuclearcraft.ponder.target_chamber.text_4", "Structure needs at least 1 input beam port and 3 output beam ports.");
        add("nuclearcraft.ponder.target_chamber.text_5", "Use a Multitool to change the port mode.");
        add("nuclearcraft.ponder.target_chamber.text_6", "Detectors must be placed around the camera to collect data.");
        add("nuclearcraft.ponder.target_chamber.text_7", "Add Particle Chamber Ports for energy and item/fluid transport.");
        add("nuclearcraft.ponder.target_chamber.text_8", "Place the Target Chamber Controller on the casing.");
        add("nuclearcraft.ponder.target_chamber.text_9", "When the structure is valid, start it with redstone signal to controller block.");
        add("nuclearcraft.ponder.decay_chamber.text_1", "Decay Chamber size can be from 5x5x5 up to 11x11x11.");
        add("nuclearcraft.ponder.decay_chamber.text_2", "The center of the structure must be a Particle Chamber Camera.");
        add("nuclearcraft.ponder.decay_chamber.text_3", "Beam blocks must connect the camera to the beam ports in all 4 horizontal directions.");
        add("nuclearcraft.ponder.decay_chamber.text_4", "One beam port feeds the input beam; the others carry off the lighter particles split out of it.");
        add("nuclearcraft.ponder.decay_chamber.text_5", "Use a Multitool to change the port mode.");
        add("nuclearcraft.ponder.decay_chamber.text_6", "Detectors must be placed around the camera to collect data.");
        add("nuclearcraft.ponder.decay_chamber.text_7", "Add Particle Chamber Ports for energy and item/fluid transport.");
        add("nuclearcraft.ponder.decay_chamber.text_8", "Place the Decay Chamber Controller on the casing.");
        add("nuclearcraft.ponder.decay_chamber.text_9", "When the structure is valid, start it with redstone signal to controller block.");
        add("nuclearcraft.ponder.collision_chamber.text_1", "Collision Chambers are long boxes: 5 to 11 wide and tall, and 13 to 21 deep (17 by default).");
        add("nuclearcraft.ponder.collision_chamber.text_2", "A line of Particle Chamber Cameras runs the full length of the chamber, linked by Particle Beam blocks.");
        add("nuclearcraft.ponder.collision_chamber.text_3", "Both ends of that axis are beam ports in INPUT mode. Two opposing beams enter here and collide.");
        add("nuclearcraft.ponder.collision_chamber.text_4", "Four beam ports in OUTPUT mode sit on the side walls, two per wall. Collision products leave through them.");
        add("nuclearcraft.ponder.collision_chamber.text_5", "Each output port reaches a camera along a straight line of Particle Beam blocks.");
        add("nuclearcraft.ponder.collision_chamber.text_6", "Use a Multitool to switch a port between input and output mode.");
        add("nuclearcraft.ponder.collision_chamber.text_7", "Detectors fill the interior to raise efficiency at the cost of power.");
        add("nuclearcraft.ponder.collision_chamber.text_8", "Place the Collision Chamber Controller on the casing and add Particle Chamber Ports for energy and items.");
        add("nuclearcraft.ponder.collision_chamber.text_9", "Feed the controller a redstone signal to start the collision.");
        add("nuclearcraft.ponder.linear_accelerator.text_1", "One end needs an Ion Source Port or Particle Beam Port (Input).");
        add("nuclearcraft.ponder.linear_accelerator.text_2", "The opposite end needs a Beam Port (Output).");
        add("nuclearcraft.ponder.linear_accelerator.text_3", "RF Amplifiers increase particle energy. Place 8 blocks around a beam block.");
        add("nuclearcraft.ponder.linear_accelerator.text_4", "Electromagnets increase beam focus. Place 4 blocks around a beam block.");
        add("nuclearcraft.ponder.linear_accelerator.text_5", "Accelerator Coolers must be placed inside to regulate temperature.");
        add("nuclearcraft.ponder.linear_accelerator.text_6", "Finalize with Casing, Glass, Ports and a Controller.");
        add("nuclearcraft.ponder.linear_accelerator.text_7", "Connect beamline from beam output port to other structure.");
        add("nuclearcraft.ponder.linear_accelerator.text_8", "Provide redstone signal to controller block. Signal strength affects acceleration energy.");
        add("nuclearcraft.ponder.ring_accelerator.text_1", "Synchrotron casing forms a square torus, 5 blocks wide on each side.");
        add("nuclearcraft.ponder.ring_accelerator.text_2", "A continuous ring of Particle Beam blocks runs through the middle of all four sides.");
        add("nuclearcraft.ponder.ring_accelerator.text_3", "Place a dipole magnet at every corner: electromagnet above and below the beam, yokes around.");
        add("nuclearcraft.ponder.ring_accelerator.text_4", "Inside corners of the ring may host coolers to dump heat.");
        add("nuclearcraft.ponder.ring_accelerator.text_5", "Use Ring Accelerator Ports for energy, fluids and redstone, and Beam Ports for particle input/output. The generic Accelerator Port and Ion Source Port do not fit on a ring.");
        add("nuclearcraft.ponder.ring_accelerator.text_6", "Pipe in an existing beam at 5 MeV or higher, then power the controller. Redstone strength scales output energy.");
        add("nuclearcraft.ponder.beam_diverter.header", "Beam Diverter");
        add("nuclearcraft.ponder.beam_diverter.text_1", "The Beam Diverter is a fixed 5x5x5 cube of Accelerator Casing and Glass.");
        add("nuclearcraft.ponder.beam_diverter.text_2", "An Accelerator Beam Port sits at the center of each of the four walls.");
        add("nuclearcraft.ponder.beam_diverter.text_3", "Inside, a cross of Particle Beam blocks links the four ports through the center.");
        add("nuclearcraft.ponder.beam_diverter.text_4", "A dipole magnet - an electromagnet above and below the center, with yokes filling the rest - bends the beam.");
        add("nuclearcraft.ponder.beam_diverter.text_5", "Set exactly one port to Input and at least one to Output - with the Multitool, redstone, or a computer.");
        add("nuclearcraft.ponder.beam_diverter.text_6", "The diverter reroutes the incoming beam to the active output. A 90 degree turn costs energy that scales with dipole strength; a straight pass-through only loses focus.");
        add("nuclearcraft.ponder.beam_diverter.text_7", "Mount the Beam Diverter Controller in the casing and power it to start routing.");
        add("nuclearcraft.ponder.kugelblitz_chamber.text_1", "Kugelblitz Chamber size is 11x11x11.");
        add("nuclearcraft.ponder.kugelblitz_chamber.text_2", "All 6 walls must be perfectly symmetric.");
        add("nuclearcraft.ponder.kugelblitz_chamber.text_3", "The Kugelblitz Chamber Terminal is the main control block.");
        add("nuclearcraft.ponder.kugelblitz_chamber.text_4", "Chamber Ports are used for energy and item transport. Redstone input/output and computers.");
        add("nuclearcraft.ponder.kugelblitz_chamber.text_5", "Photon Concentrators must be placed at the center of all 6 walls.");
        add("nuclearcraft.ponder.kugelblitz_chamber.text_6", "Quantum Flux Regulators affect the Forge Energy output rate.");
        add("nuclearcraft.ponder.kugelblitz_chamber.text_7", "Event Horizon Stabilizers help maintain black hole stability.");
        add("nuclearcraft.ponder.kugelblitz_chamber.text_8", "Quantum Transformers improve the efficiency of transformation processes.");
        add("nuclearcraft.ponder.kugelblitz_chamber.text_9", "Finally, all 6 Excited Photon Lasers (EXPL) must be burst at the same time.");
        add("nuclearcraft.ponder.kugelblitz_chamber.text_10", "They all need to be fully charged and then activated with redstone or in their GUI.");
        add("nuclearcraft.ponder.kugelblitz_chamber.text_11", "When all 6 lasers burst simultaneously, a black hole forms inside the chamber. Containment is, optimistically, a solved problem.");
        add("nuclearcraft.ponder.turbine.header", "Turbine");
        add("nuclearcraft.ponder.turbine.text_1", "Walls are mainly made of Turbine Casing or Turbine Glass.");
        add("nuclearcraft.ponder.turbine.text_2", "Turbine can have vertical or horizontal orientation.");
        add("nuclearcraft.ponder.turbine.text_3", "Place the Turbine Controller anywhere in the casing to form the structure.");
        add("nuclearcraft.ponder.turbine.text_4", "Turbine Ports allow fluid and energy transfer.");
        add("nuclearcraft.ponder.turbine.text_5", "Bearings are placed at the center of the casing ends.");
        add("nuclearcraft.ponder.turbine.text_6", "The Rotor Shaft connects the two bearings.");
        add("nuclearcraft.ponder.turbine.text_7", "Attach Turbine Blades to the Rotor Shaft.");
        add("nuclearcraft.ponder.turbine.text_8", "Coils must be placed next to a bearing or another active coil.");
        add("nuclearcraft.ponder.turbine.text_9", "When turbine is ready, you can start it with redstone signal to controller.");
        add("nuclearcraft.ponder.heat_exchanger.header", "Heat Exchanger");
        add("nuclearcraft.ponder.heat_exchanger.text_1", "A cuboid shell of Heat Exchanger Casing, from 3x3x3 up to 11x11x11. Non-cube shapes are allowed.");
        add("nuclearcraft.ponder.heat_exchanger.text_2", "Place one Heat Exchanger Controller in the shell. It owns the shared heat buffer.");
        add("nuclearcraft.ponder.heat_exchanger.text_3", "Hot Coolant Ports take hot coolant in, return it cooled, and dump the heat into the buffer. Run a matched pair.");
        add("nuclearcraft.ponder.heat_exchanger.text_4", "Cold Coolant Ports condense spent steam back into water, drawing the stored heat to do it. Two of them as well.");
        add("nuclearcraft.ponder.heat_exchanger.text_5", "Radiators go on the top face and passively vent surplus heat, so the hot side never jams.");
        add("nuclearcraft.ponder.heat_exchanger.text_6", "Fill the interior with Heat Exchanger blocks. More blocks mean faster processing and a bigger heat buffer.");
        add("nuclearcraft.ponder.heat_exchanger.text_7", "Apply a redstone signal: the hot loop banks heat, the cold loop spends it. Both run at once on standby power.");
        add("nuclearcraft.ponder.molten_salt_reactor.header", "Molten Salt Reactor");
        add("nuclearcraft.ponder.molten_salt_reactor.text_1", "A cuboid shell of Reactor Casing edges and Reactor Glass walls, from 5x5x5 up to 26x26x26.");
        add("nuclearcraft.ponder.molten_salt_reactor.text_2", "Place one MSR Controller. It runs the reaction and owns the salt tanks and pebble slots.");
        add("nuclearcraft.ponder.molten_salt_reactor.text_3", "Ports move salt and pebbles in and out: cold salt in, hot salt out, pebbles in, depleted out.");
        add("nuclearcraft.ponder.molten_salt_reactor.text_4", "An Irradiator can sit in the wall and add irradiation to the chamber.");
        add("nuclearcraft.ponder.molten_salt_reactor.text_5", "Fill the entire interior with MSR Fuel Cells. More cells mean more salt volume and a bigger heat budget.");
        add("nuclearcraft.ponder.molten_salt_reactor.text_6", "Pipe cold FLiBe salt in, load TRISO pebbles, apply redstone. The core heats up and turns cold salt into hot salt - send it to a Heat Exchanger.");
    }

    private void energy() {
        add("block.nuclearcraft.uranium_rtg.desc", "Radioisotope thermoelectric generator. Produces a steady %s and emits radiation.");
        add("block.nuclearcraft.americium_rtg.desc", "Radioisotope thermoelectric generator. Produces a steady %s and emits radiation.");
        add("block.nuclearcraft.plutonium_rtg.desc", "Radioisotope thermoelectric generator. Produces a steady %s and emits radiation.");
        add("block.nuclearcraft.californium_rtg.desc", "Radioisotope thermoelectric generator. Produces a steady %s and emits radiation.");
        add("block.nuclearcraft.solar_panel_basic.desc", "Generates %s while exposed to daytime sky.");
        add("block.nuclearcraft.solar_panel_advanced.desc", "Generates %s while exposed to daytime sky.");
        add("block.nuclearcraft.solar_panel_du.desc", "Generates %s while exposed to daytime sky.");
        add("block.nuclearcraft.solar_panel_elite.desc", "Generates %s while exposed to daytime sky.");
        add("block.nuclearcraft.decay_generator.desc", "Generates energy from adjacent radioactive blocks. Emits radiation and decays those blocks to lead over time.");
        add("tooltip.nuclearcraft.decay_generator_allowed", "Can be used with Decay Generator");
        add("tooltip.nuclearcraft.lightning_rod_charge", "Charges attached NC battery blocks by %s on lightning strike");
        add("block.nuclearcraft.redstone_dimmer.desc", "Outputs a redstone signal from the back. Each pulse on the right side raises it by one, each pulse on the left side lowers it by one.");
        add("entity.minecraft.villager.nuclearcraft.nuclear_scientist", "Nuclear Scientist");
    }

    private void heatSinks() {
        for (HeatSinkEntry entry : ModEntries.HEAT_SINKS.values()) {
            add(entry.block().get(), convertToName(entry.name + "_heat_sink"));
        }
        add("tooltip.nuclearcraft.heat_sink.description", "Cooling for fission reactors");
        add("tooltip.nuclearcraft.cooler.description", "Cooling for accelerators");
        add("tooltip.nuclearcraft.heat_sink.heat", "Cooling: %s H/t");
        add("tooltip.nuclearcraft.heat_sink.active", "Needs coolant fluid supply into reactor to work.");
        add("tooltip.nuclearcraft.cooler.rf_amplifiers", "RF Amplifiers");
        add("tooltip.nuclearcraft.cooler.electromagnets", "Electromagnets");
        add("tooltip.nuclearcraft.turbine_coil.efficiency", "Efficiency: %s%%");
        add("tooltip.nuclearcraft.shift", "Hold Shift for placement rule");
        add("heat_sink.placement.rule", "Must be placed %s");
        add("heat_sink.heat.descr", "Cooling Rate: %s H/t");
        add("jei.category.nuclearcraft.heat_sink_placement", "Heat Sink Placement");
        add("jei.category.nuclearcraft.cooler_placement", "Cooler Placement");
        add("emi.category.nuclearcraft.heat_sink_placement", "Heat Sink Placement");
        add("emi.category.nuclearcraft.cooler_placement", "Cooler Placement");
        add("heat_sink.atleast", "next to at least %s %s");
        add("heat_sink.atleasts", "next to at least %s %s blocks");
        add("heat_sink.between", "between %s %s");
        add("heat_sink.exact", "next to exactly %s %s");
        add("heat_sink.exacts", "next to exactly %s %s blocks");
        add("heat_sink.less_than", "next to less than %s %s");
        add("heat_sink.in_corner", "in the corner of %s %s blocks");
        add("heat_sink.or", "or");
        add("heat_sink.and", "and");
    }

    private void msr() {
        add("multiblock.nuclearcraft.molten_salt_reactor", "Molten Salt Reactor");
        add("sound_event.nuclearcraft.msr_running", "Molten Salt Reactor humming along");
        add("msr.status", "Status: %s");
        add("msr.critical", "CRITICAL");
        add("msr.subcritical", "SUBCRITICAL");
        add("msr.non_functional", "Non-functional");
        add("msr.reactivity", "Reactivity: %s");
        add("msr.temperature", "Temperature: %sK");
        add("msr.depletion", "Depletion: %s%%");
        add("msr.overheat", "Overheat: %ss");
        add("msr.input_rate.tooltip", "Molten salt input rate (buckets/tick). Cold FLiBe drawn into the reactor each tick.");
        add("msr.output_rate.tooltip", "Hot molten salt output rate (buckets/tick). Pumped out each tick — the reactor's only cooling. Run it too low and the core overheats.");
        add("reactor.fuel_cells", "Fuel Cells: %s");
        add("reactor.heating", "Heat Gen: %s H/t");
        add("gui.nc.msr.void_pebbles.tooltip", "Void fuel pebbles");
        add("tooltip.nc.msr_controller.descr", "Runs the Molten Salt Reactor: pumps FLiBe carrier salt past TRISO fuel pebbles, holds the chain reaction, and ships the heat out as hot salt. (No heat sinks, no moderators - just don't let the cooling stop.)");
        add("tooltip.nc.msr_port.descr", "Loads fuel pebbles and pipes molten salt in and out. Cold salt in, hot salt out - and that hot-salt flow is the core's only cooling.");
    }

    private void fissionDesigner() {
        add("screen.nuclearcraft.designer.new", "New");
        add("screen.nuclearcraft.designer.save", "Save");
        add("screen.nuclearcraft.designer.load", "Load");
        add("screen.nuclearcraft.designer.hub", "Hub");
        add("screen.nuclearcraft.designer.upload", "Upload");
        add("screen.nuclearcraft.designer.layer", "Layer %s");
        add("screen.nuclearcraft.designer.layer_of", "Layer %s / %s");
        add("screen.nuclearcraft.designer.heat", "Heat/t: %s");
        add("screen.nuclearcraft.designer.cooling", "Cooling/t: %s");
        add("screen.nuclearcraft.designer.net_heat", "Net heat: %s");
        add("screen.nuclearcraft.designer.energy", "Power: %s");
        add("screen.nuclearcraft.designer.steam", "Steam/t: %s");
        add("screen.nuclearcraft.designer.irradiation", "Irradiation: %s");
        add("screen.nuclearcraft.designer.seconds", "%ss");
        add("screen.nuclearcraft.designer.meltdown", "Meltdown: %s");
        add("screen.nuclearcraft.designer.load_multitool", "Load into multitool");
        add("screen.nuclearcraft.designer.copy_layer", "Copy layer");
        add("screen.nuclearcraft.designer.paste_layer", "Paste layer");
        add("screen.nuclearcraft.designer.new_design", "New Design");
        add("screen.nuclearcraft.designer.create", "Create");
        add("screen.nuclearcraft.designer.cancel", "Cancel");
        add("screen.nuclearcraft.hub.title", "Designs Hub");
        add("screen.nuclearcraft.hub.network_notice", "Designs Hub Network Notice");
        add("screen.nuclearcraft.hub.network_notice.body", "The Designs Hub connects to an external server not run by the mod author. Browsing designs is anonymous. Uploading a design or voting also sends your Minecraft username and player UUID. Shown once. Continue?");
        add("screen.nuclearcraft.hub.upload_title", "Upload to Designs Hub");
        add("screen.nuclearcraft.hub.upload_confirm", "Upload this design to the public Designs Hub?");
        add("screen.nuclearcraft.hub.empty_design", "Design is empty. Add blocks before uploading.");
        add("screen.nuclearcraft.hub.minimum_size", "Design must be at least 5x5x5.");
        add("screen.nuclearcraft.hub.invalid_design", "Design contains invalid block placements.");
        add("screen.nuclearcraft.hub.upload_success", "Design uploaded!");
        add("screen.nuclearcraft.hub.upload_rate_limited", "You can upload again in %s minutes.");
        add("screen.nuclearcraft.hub.upload_conflict", "This exact design was already uploaded.");
        add("screen.nuclearcraft.hub.upload_rejected", "Upload rejected: %s");
        add("screen.nuclearcraft.hub.network_error", "Couldn't reach Designs Hub, try again later.");
        add("screen.nuclearcraft.hub.upload_failed", "Upload failed.");
        add("screen.nuclearcraft.hub.list_network_error", "Couldn't reach Designs Hub: %s");
        add("screen.nuclearcraft.hub.list_failed", "Failed to load designs.");
        add("screen.nuclearcraft.hub.sort", "Sort: %s");
        add("screen.nuclearcraft.hub.sort.votes", "Top Votes");
        add("screen.nuclearcraft.hub.sort.size", "Largest");
        add("screen.nuclearcraft.hub.sort.new", "New");
        add("screen.nuclearcraft.hub.page", "Page %s/%s");
        add("screen.nuclearcraft.hub.loading", "Loading...");
        add("screen.nuclearcraft.hub.no_designs", "No designs match this filter.");
        add("screen.nuclearcraft.hub.author", "by %s");
        add("screen.nuclearcraft.hub.select_fuel", "Select a fuel above to see stats");
        add("screen.nuclearcraft.hub.loading_stats", "Loading stats...");
        add("screen.nuclearcraft.hub.stats", "Power: %s  Steam/t: %s  Net heat: %s");
        add("screen.nuclearcraft.hub.score", "%s / %s  score %s");
        add("screen.nuclearcraft.hub.delete", "Delete");
        add("screen.nuclearcraft.hub.upvote", "Up");
        add("screen.nuclearcraft.hub.downvote", "Dn");
        add("screen.nuclearcraft.hub.own_vote", "You can't vote on your own design.");
        add("screen.nuclearcraft.hub.vote_rate_limited", "Vote rate-limited, retry in %ss.");
        add("screen.nuclearcraft.hub.vote_failed", "Vote failed.");
        add("screen.nuclearcraft.hub.delete_forbidden", "Delete failed: invalid admin secret.");
        add("screen.nuclearcraft.hub.delete_not_found", "Design no longer exists.");
        add("screen.nuclearcraft.hub.delete_failed", "Delete failed.");
        add("screen.nuclearcraft.hub.yes", "Yes");
        add("screen.nuclearcraft.hub.no", "No");
        add("screen.nuclearcraft.hub.ok", "OK");
        add("tooltip.nc.fission_reactor_designer", "Design and simulate fission reactor layouts.");
        add("tooltip.structure.sizes", "Structure sizes: Min %s - Max: %s");
        add("tooltip.nc.fission_reactor_plan.blank", "Empty plan - design one in the Fission Reactor Designer.");
        add("tooltip.nc.fission_reactor_plan.size", "Size: %sx%sx%s");
        add("tooltip.nc.fission_reactor_plan.fuel", "Fuel: %s");
        add("tooltip.nc.fission_reactor_plan.net_heat", "Net Heat: %s H/t");
        add("tooltip.nc.fission_reactor_plan.fe_gen", "Power: %s");
        add("tooltip.nc.fission_reactor_plan.view", "Use (%s) to view the reactor layout.");
        add("screen.nuclearcraft.reactor_plan.read_only", "Read-only layout - Interior: %s x %s x %s");
        add("screen.nuclearcraft.reactor_plan.layers", "Layers %s-%s / %s");
        add("screen.nuclearcraft.reactor_plan.position", "X: %s, Y: %s, Z: %s");
        add("nc.multiblock_builder.description", "Loads a Fission Reactor Plan and builds it, pulling blocks from adjacent containers.");
        add("nc.multiblock_builder.load_plan", "Load Plan");
        add("nc.multiblock_builder.build", "Build");
        add("nc.multiblock_builder.area_blocked", "Area blocked at %s, %s, %s");
        add("nc.multiblock_builder.no_containers", "No adjacent containers with building blocks found");
        add("nc.multiblock_builder.missing_blocks", "Missing %s x%s");
        add("nc.multiblock_builder.build_success", "Structure built successfully");
        add("nc.fission_designer.no_multitool", "You need to have a Multibuilder Tool in your inventory");
    }

    private void pipes() {
        add("block.nuclearcraft.pipe.desc", "Passive network conduit. Connects only to other pipes and connectors.");
        add("block.nuclearcraft.pipe_connector.desc", "Network I/O node. Interfaces the pipe network with adjacent machines. Right-click to configure; sneak-right-click to cycle mode.");
        add("gui.nuclearcraft.pipe.capability.item", "Items");
        add("gui.nuclearcraft.pipe.capability.fluid", "Fluids");
        add("gui.nuclearcraft.pipe.capability.energy", "Energy");
        add("gui.nuclearcraft.pipe.mode.disabled", "Mode: Disabled");
        add("gui.nuclearcraft.pipe.mode.pull", "Mode: Pull");
        add("gui.nuclearcraft.pipe.mode.push", "Mode: Push");
        add("gui.nuclearcraft.pipe.mode.default", "Mode: Default");
        add("gui.nuclearcraft.pipe.redstone.always", "Redstone: Always");
        add("gui.nuclearcraft.pipe.redstone.on_signal", "Redstone: On Signal");
    }

    private void sounds() {
        add("sound_event.nuclearcraft.item.charged", "Item charges");
        add("sound_event.nuclearcraft.laser.shoot", "Laser fires");
        add("sound_event.nuclearcraft.boss_hit", "Boss takes damage");
        add("sound_event.nuclearcraft.boss_idle", "Boss growls");
        add("sound_event.nuclearcraft.boss_angry", "Boss roars");
        add("sound_event.nuclearcraft.boss_action", "Boss attacks");
        add("sound_event.nuclearcraft.feral_ghoul.death", "Feral Ghoul dies");
        add("sound_event.nuclearcraft.feral_ghoul.idle", "Feral Ghoul growls");
        add("sound_event.nuclearcraft.fission_reactor", "Fission reactor hums");
        add("sound_event.nuclearcraft.fusion.charging", "Fusion reactor charges");
        add("sound_event.nuclearcraft.fusion.running", "Fusion reactor runs");
        add("sound_event.nuclearcraft.fusion.ready", "Fusion reactor ready");
        add("sound_event.nuclearcraft.fusion.switch", "Fusion reactor switches mode");
        add("sound_event.nuclearcraft.turbine", "Turbine spins");
        add("sound_event.nuclearcraft.blackhole.spawn", "Black hole forms");
        add("sound_event.nuclearcraft.blackhole.idle", "Black hole hums");
        add("sound_event.nuclearcraft.bomb.blast", "Bomb explodes");
        add("sound_event.nuclearcraft.anomaly.gravitational", "Gravitational Anomaly hums");
        add("sound_event.nuclearcraft.anomaly.electric", "Electric Anomaly crackles");
        add("sound_event.nuclearcraft.anomaly.radioactive", "Radioactive Anomaly hisses");
        add("sound_event.nuclearcraft.anomaly.burning", "Burning Anomaly crackles");
        add("sound_event.nuclearcraft.anomaly.psycho", "Psycho Anomaly shrieks");
        add("sound_event.nuclearcraft.anomaly.teleporting", "Teleporting Anomaly warps");
        add("sound_event.nuclearcraft.item.geiger_1", "Geiger counter clicks");
        add("sound_event.nuclearcraft.item.geiger_2", "Geiger counter clicks");
        add("sound_event.nuclearcraft.item.geiger_3", "Geiger counter clicks");
        add("sound_event.nuclearcraft.item.geiger_4", "Geiger counter clicks");
        add("sound_event.nuclearcraft.item.geiger_5", "Geiger counter clicks");
        add("sound_event.nuclearcraft.item.geiger_6", "Geiger counter clicks");
        add("music.wanderer", "Wanderer plays");
        add("music.end_of_the_world", "End of the World plays");
        add("music.money_for_nothing", "Money for Nothing plays");
        add("music.hyperspace", "Hyperspace plays");
    }

    private void multiblockValidation() {
        String base = "screen.nuclearcraft.multiblock.";
        add(base + "checking", "Checking structure…");
        add(base + "size", "Required size  %s");
        add(base + "size_range", "Allowed sizes  %s to %s");
        add(base + "expected", "Expected %s");
        add(base + "found", "Found %s");
        add(base + "position", "Block at %s");
        add(base + "validation.invalid", "Invalid structure");
        add(base + "validation.unloaded", "Waiting for chunks to load");
        add(base + "validation.dimensions_unresolved", "Cannot find the outer walls. Check for gaps.");
        add(base + "validation.wrong_controller", "Wrong controller for this structure");
        add(base + "validation.extra_controller", "Remove the extra controller");
        add(base + "validation.wrong_outer", "Missing or invalid casing block");
        add(base + "validation.wrong_inner", "Invalid block inside the structure");
        add(base + "discovery.controller_not_on_shell", "Place the controller on an outer wall");
        add(base + "discovery.too_large", "Structure exceeds the maximum size");
        add(base + "discovery.wrong_size", "Wrong structure size. Check the casing for gaps.");
        add(base + "discovery.expected_odd_cube", "Build a cube with odd side lengths");
        add(base + "discovery.expected_collision_box", "The chamber must have a square cross section");
        add(base + "discovery.expected_linear_tube", "Build a straight tube with a square cross section");
        add(base + "discovery.expected_square_ring", "The accelerator ring must be square");
        add(base + "heat_exchanger.wrong_corner", "Use solid casing at the corner");
        add(base + "turbine.bearing_count", "The turbine needs exactly two bearings");
        add(base + "turbine.bearings_not_aligned", "Align both bearings on the same axis");
        add(base + "turbine.wrong_proportions", "Use a square cross section with odd side lengths");
        add(base + "turbine.wrong_bearing_position", "Center the bearings on opposite walls");
        add(base + "turbine.wrong_rotor_line", "Run a straight shaft between the bearings");
        add(base + "turbine.rotor_facing", "Align the shaft with the bearings");
        add(base + "turbine.incomplete_blade_set", "Install rotor blades in sets of four");
        add(base + "fusion.size_unresolved", "Cannot determine the fusion ring size");
        add(base + "fusion.incomplete_connectors", "Extend all four connector arms equally");
        add(base + "fusion.interior_not_empty", "Clear the plasma channel");
        add(base + "fusion.wrong_inner_wall", "Missing or invalid inner wall");
        add(base + "fusion.wrong_outer_wall", "Missing or invalid outer wall");
        add(base + "fusion.wrong_bottom_wall", "Missing or invalid bottom wall");
        add(base + "fusion.wrong_top_wall", "Missing or invalid top wall");
        add(base + "kugelblitz.center_not_found", "Check the six photon concentrators");
        add(base + "kugelblitz.missing_photon_concentrator", "Center a photon concentrator on each face");
        add(base + "kugelblitz.wrong_wall", "Missing or invalid chamber wall");
        add(base + "kugelblitz.asymmetric_walls", "Match the block patterns on all six faces");
        add(base + "kugelblitz.wrong_frame", "Missing or invalid frame block");
        add(base + "kugelblitz.wrong_corner", "Missing or invalid corner block");
        add(base + "kugelblitz.wrong_inner", "Clear the center of the chamber");

        for (String machine : List.of("linear", "ring", "diverter", "target", "decay", "collision")) {
            String prefix = base + machine + ".";
            add(prefix + "controller_count", "Use exactly one controller");
            add(prefix + "controller_position", "Check the controller position and facing");
            add(prefix + "wrong_corner", "Use solid casing at the corner");
            add(prefix + "wrong_shell", "Missing or invalid casing block");
            add(prefix + "wrong_inner", "Invalid block inside the structure");
            add(prefix + "wrong_beam", "Missing or invalid beam block");
            if (!machine.equals("linear")) {
                add(prefix + "unexpected_beam_port", "Beam port in the wrong position");
            }
        }
        for (String machine : List.of("ring", "diverter", "target", "decay")) {
            add(base + machine + ".beam_port_facing", "Face the beam port outwards");
        }
        for (String machine : List.of("diverter", "target", "decay")) {
            add(base + machine + ".beam_port_count", "Install four beam ports");
            add(base + machine + ".missing_beam_port", "Missing beam port");
        }
        for (String machine : List.of("linear", "ring")) {
            String prefix = base + machine + ".";
            add(prefix + "mixed_optics", "Separate magnets and RF amplifiers along the beam");
            add(prefix + "incomplete_rf_slice", "Surround the beam with eight RF amplifiers");
            add(prefix + "mixed_rf_tier", "Use matching RF amplifiers around the beam");
            add(prefix + "mixed_quadrupole_tier", "Use four magnets of the same tier");
            add(prefix + "mixed_dipole_tier", "Use two magnets of the same tier");
            add(prefix + "invalid_magnet_slice", "Place magnets in opposite pairs around the beam");
        }
        add(base + "linear.endpoint_count", "Use two beam ports or one port and one ion source");
        add(base + "linear.wrong_endpoint", "Install a beam port or ion source at the end");
        add(base + "linear.endpoint_facing", "Face the beam endpoint outwards");
        add(base + "linear.unexpected_endpoint", "Move this block to the end of the beam");
        add(base + "ring.not_enough_beam_ports", "Install at least two beam ports");
        add(base + "ring.incomplete_corner_dipole", "Complete the magnet pair at each corner");
        add(base + "ring.wrong_corner_dipole", "Place magnets above and below the corner beam");
        add(base + "ring.wrong_corner_fill", "Invalid block inside the ring corner");
        add(base + "diverter.incomplete_magnet_pair", "Place magnets above and below the center");
        add(base + "diverter.wrong_magnet", "Missing or invalid electromagnet");
        add(base + "diverter.mixed_magnet_tier", "Use two magnets of the same tier");
        for (String machine : List.of("target", "decay")) {
            String prefix = base + machine + ".";
            add(prefix + "wrong_camera", "Place a camera at the center");
            add(prefix + "extra_camera", "Remove the extra camera");
            add(prefix + "camera_count", "Use exactly one camera");
            add(prefix + "no_valid_detectors", "Install at least one valid detector");
        }
        add(base + "collision.missing_input_port", "Missing beam input port");
        add(base + "collision.input_port_facing", "Face the input port outwards");
        add(base + "collision.output_port_facing", "Face the output port outwards");
        add(base + "collision.input_port_count", "Install two beam input ports");
        add(base + "collision.camera_count", "Install at least two cameras along the beam");
        add(base + "collision.output_port_no_camera", "Align the output port with a camera");
        add(base + "collision.wrong_corridor", "Complete the beam path to the output port");
        add(base + "collision.output_port_count", "Install two output ports on each side");
    }

    private void labels() {
        add("jei.tooltip.transfer.no.ingredients", "Missing Ingredients");
        add("nc.label.leacher_wrong_position", "Wrong Position");
        add("nc.label.leacher_no_source", "No Source");
        add("nc.label.leacher_no_acid", "No Acid");
        add("nc.label.leacher_pumps_error", "Pumps Error");
        add("nc.label.leacher_pumps", "Pumps:");
        add("leacher.tooltip.valid_pump", "Valid Pump");
        add("leacher.tooltip.invalid_pump", "Invalid Pump");
        add("tooltip.nc.chunk_position", "Chunk Position: %s");
        add("tooltip.nc.use_in_leacher", "Use in Leacher at this position");
        add("nc.ore_vein.none", "No Vein");
        add("nc.ore_vein.uraninite", "Uraninite Vein");
        add("nc.ore_vein.bornite", "Bornite Vein");
        add("nc.ore_vein.platinum", "Platinum Vein");
        add("nc.ore_vein.cobaltite", "Cobaltite Vein");
        add("nc.ore_vein.spodumene", "Spodumene Vein");
        add("nc.ore_vein.magnesite", "Magnesite Vein");
        add("nc.ore_vein.sphalerite", "Sphalerite Vein");
        add("nc.ore_vein.cassiterite", "Cassiterite Vein");
        add("nc.ore_vein.borax", "Borax Vein");
        add("tooltip.nc.charging_station", "Charges energy items from stored power and fills fluid items with Quantite Energy gas.");
        add("tooltip.nuclearcraft.particle_source.species", "Particle: %s");
        add("tooltip.nuclearcraft.particle_source.remaining", "Charge: %s / %s");
        add("tooltip.nuclearcraft.target_chamber.progress", "Irradiation progress: %s%%");
        add("tooltip.nuclearcraft.decay_chamber.progress", "Reaction buffer: %s%%");
        add("tooltip.nuclearcraft.collision_chamber.progress", "Reaction buffer: %s%%");
        add("gui.nuclearcraft.creative_particle_source.particle", "Particle");
        add("gui.nuclearcraft.creative_particle_source.search", "Search particles...");
        add("gui.nuclearcraft.creative_particle_source.focus", "Focus");
        add("gui.nuclearcraft.creative_particle_source.energy", "Energy");
        add("gui.nuclearcraft.creative_particle_source.apply", "Apply");
        add("gui.nuclearcraft.creative_particle_source.canonical", "Beam energy: %s keV");
        add("gui.nuclearcraft.creative_particle_source.invalid", "Invalid beam settings");
        add("tooltip.nc.q36_mode", "Mode: %s");
        add("tooltip.nc.q36_mode.pulse", "Pulse");
        add("tooltip.nc.q36_mode.beam", "Beam");
        add("tooltip.nc.q36_charge", "Charge: %s / %s QE");
        add("tooltip.nc.q36_cooldown", "Recharging: %s ticks");
        add("tooltip.nc.q36_hint", "Right-click to switch mode. Left-click to fire.");
        add("entity.nuclearcraft.q36_pulse_projectile", "Quantite Pulse");
        add("entity.nuclearcraft.q36_energy_flash", "Energy Flash");
        add("entity.nuclearcraft.feral_ghoul", "Feral Ghoul");
        add("entity.nuclearcraft.feral_ghoul_boss", "Boss of the Wasteland");
        add("entity.nuclearcraft.wasteland_projectile", "Wasteland Debris");
        add("sound_event.nuclearcraft.q36.beam_shot", "Q-36 Quantite Disruptor fires");
        add("sound_event.nuclearcraft.q36.pulse_shot", "Q-36 Quantite Pulse discharge");
        add("itemGroup.nuclearcraft.fission_reactor", "NuclearCraft: Fission Reactor");
        add("itemGroup.nuclearcraft.accelerator", "NuclearCraft: Accelerators");
        add("itemGroup.nuclearcraft.particle_chamber", "NuclearCraft: Particle Chambers");
        add("itemGroup.nuclearcraft.kugelblitz", "NuclearCraft: Kugelblitz Chamber");
        add("block.nuclearcraft.pu_239_bomb.desc", "Warning: arms on redstone signal and detonates after a short fuse. Not safe for dispenser placement.");
        add("screen.nuclearcraft.kugelblitz", "Kugelblitz Chamber");
        add("screen.nuclearcraft.kugelblitz.rate", "Transformation vs Energy Generation: %s%%");
        add("screen.nuclearcraft.kugelblitz.frequency", "Frequency: %s");
        add("screen.nuclearcraft.kugelblitz.mass", "Mass: %s");
        add("screen.nuclearcraft.kugelblitz.evaporation", "Evaporation: %s");
        add("screen.nuclearcraft.kugelblitz.feeding", "Feeding: %s");
        add("screen.nuclearcraft.kugelblitz.energy", "Output: %s");
        add("screen.nuclearcraft.kugelblitz.stability", "Stability: %s");
        add("screen.nuclearcraft.expl.charge", "Charge: %s");
        add("screen.nuclearcraft.expl.target_charge", "Target: %s");
        add("gui.nuclearcraft.button.burst", "Burst");
        add("screen.nuclearcraft.redstone_config_0", "Redstone: Active always");
        add("screen.nuclearcraft.redstone_config_1", "Redstone: Active on signal");
        add("screen.nuclearcraft.show_recipes", "Show Recipes");
        add("screen.nuclearcraft.side_config", "Side Configuration");
        add("screen.nuclearcraft.slot_selection", "Select Slot");
        add("screen.nuclearcraft.multiblock.assembled", "Assembled");
        add("screen.nuclearcraft.multiblock.not_assembled", "Not Assembled");
        add("screen.nuclearcraft.heat", "Heat");
        add("screen.nuclearcraft.heat_rate", "Heat Rate: %s/t");
        add("screen.nuclearcraft.net_heat", "Net Rate: %s/t");
        add("screen.nuclearcraft.cooldown_rate", "Cooling Rate: %s/t");
        add("screen.nuclearcraft.accelerator.temperature", "Temperature: %s K / %s K");
        add("screen.nuclearcraft.accelerator.maximum_temperature", "Max Temperature: %s K");
        add("screen.nuclearcraft.accelerator.current_temperature", "Temperature: %s K");
        add("screen.nuclearcraft.accelerator.magnet_strength", "Magnet Strength: %s T");
        add("screen.nuclearcraft.accelerator.overheated", "Overheated: %s ticks left");
        add("screen.nuclearcraft.accelerator.control_signal", "Control signal: %s/15");
        add("screen.nuclearcraft.accelerator.voltage", "Voltage: %s V");
        add("screen.nuclearcraft.accelerator.beam_length", "Beam length: %s");
        add("screen.nuclearcraft.accelerator.quadrupole_field", "Quadrupole field: %s");
        add("screen.nuclearcraft.accelerator.dipole_field", "Dipole field: %s");
        add("screen.nuclearcraft.accelerator.particle_beam", "Beam: %s @ %s");
        add("screen.nuclearcraft.accelerator.energy_too_low", "Input energy too low");
        add("screen.nuclearcraft.accelerator.energy_too_high", "Input energy too high");
        add("screen.nuclearcraft.accelerator.incompatible_particle", "Incompatible particle");
        add("screen.nuclearcraft.accelerator.max_energy", "Max output energy: %s");
        add("screen.nuclearcraft.fission.energy", "Output");
        add("screen.nuclearcraft.fission.reactivity", "Reactivity");
        add("screen.nuclearcraft.fission.fuel_cells", "Fuel Cells");
        add("screen.nuclearcraft.fission.heat_sinks_count", "Heat Sinks");
        add("screen.nuclearcraft.fission.moderators_count", "Moderators");
        add("screen.nuclearcraft.fission.moderation_level", "Moderation");
        add("screen.nuclearcraft.fission.irradiators_connections", "Irradiator Connections");
        add("screen.nuclearcraft.fission.fe_per_tick", "Output");
        add("screen.nuclearcraft.fission.steam_per_tick", "Steam");
        add("screen.nuclearcraft.fission.mode.energy", "Energy");
        add("screen.nuclearcraft.fission.mode.steam", "Steam");
        add("screen.nuclearcraft.turbine", "Steam Turbine");
        add("screen.nuclearcraft.turbine.output", "Output");
        add("screen.nuclearcraft.turbine.real_flow", "Flow");
        add("screen.nuclearcraft.turbine.max_flow", "Max Flow");
        add("screen.nuclearcraft.turbine.ratio", "Ratio");
        add("screen.nuclearcraft.turbine.efficiency", "Efficiency");
        add("screen.nuclearcraft.turbine.active_coils", "Active Coils");
        add("screen.nuclearcraft.turbine.blades", "Blades");
        add("screen.nuclearcraft.turbine.max_output", "Max Output");
        add("itemGroup.nuclearcraft.heat_exchanger", "NuclearCraft: Heat Exchanger");
        add("itemGroup.nuclearcraft.turbine", "NuclearCraft: Turbine");
        add("multiblock.nuclearcraft.heat_exchanger", "Heat Exchanger");
        add("screen.nuclearcraft.heat_exchanger", "Heat Exchanger");
        add("screen.nuclearcraft.heat_exchanger.blocks", "Heat Exchangers: %s");
        add("screen.nuclearcraft.heat_exchanger.radiators", "Radiators: %s");
        add("screen.nuclearcraft.heat_exchanger.hot_cycle", "Hot Cycle: %s ops/t");
        add("screen.nuclearcraft.heat_exchanger.cold_cycle", "Cold Cycle: %s ops/t");
        add("screen.nuclearcraft.heat_exchanger.radiator_toggle.enable", "Enable radiators");
        add("screen.nuclearcraft.heat_exchanger.radiator_toggle.disable", "Disable radiators");
        add("screen.nuclearcraft.beam_diverter.output", "Output: %s");
        add("screen.nuclearcraft.beam_diverter.output_tooltip", "Click to cycle the selected output channel");
        add("screen.nuclearcraft.beam_diverter.incompatible_turn", "Incompatible turn: neutral/massless particle");
        add("gui.nuclearcraft.heat_exchanger", "Heat Exchanger");
        add("gui.nuclearcraft.heat_exchanger.heat_add", "Heat output: +%s H");
        add("gui.nuclearcraft.heat_exchanger.heat_remove", "Heat draw: -%s H");
        add("gui.nuclearcraft.fusion.energy", "Output: %s");
        add("gui.nuclearcraft.fusion.temperature", "Optimal temperature: %s K");
        add("gui.nuclearcraft.fusion_coolant", "Fusion Reactor: Coolant");
        add("gui.nuclearcraft.fusion_coolant.cooling", "Cooling: %s H/op");
        add("gui.nuclearcraft.kugelblitz.energy", "Energy: %s");
        add("gui.nuclearcraft.ore_veins", "Ore Veins");
        add("gui.nuclearcraft.ore_veins.weight", "Weight: %s");
        add("gui.nuclearcraft.recipe.time", "Process time: %s ticks");
        add("gui.nuclearcraft.turbine.power", "Power modifier: %s");
        add("emi.category.nuclearcraft.multiblock_examples", "Multiblock Examples");
        add("emi.category.nuclearcraft.heat_exchanger", "Heat Exchanger");
        add("emi.category.nuclearcraft.nuclear_blast", "Nuclear Blast");
        add("emi.category.nuclearcraft.fission_fuel", "Fission Reactor: Fuel");
        add("emi.category.nuclearcraft.fission_boiling", "Fission Reactor: Boiling");
        add("emi.category.nuclearcraft.fusion_reactor", "Fusion Reactor");
        add("emi.category.nuclearcraft.fusion_coolant", "Fusion Reactor Coolant");
        add("emi.category.nuclearcraft.kugelblitz_chamber", "Kugelblitz Chamber");
        add("emi.category.nuclearcraft.nc_ore_veins", "Ore Veins");
        add("emi.category.nuclearcraft.turbine", "Steam Turbine");
        add("block.nuclearcraft.heat_exchanger_radiator.desc", "Vents %s H/t from the heat buffer. Passive: cools whenever the multiblock is formed.");
        add("container.nuclearcraft.engineers_encoder", "Pattern Encoder");
        add("tooltip.nuclearcraft.crafting_pattern.blank", "Blank");
        add("block.nuclearcraft.engineers_crafting_table.desc", "AE2-terminal-style auto-crafter that stores container and barrel items, aggregates their contents and runs processing patterns on machines reachable through connected pipe networks.");
        add("screen.nuclearcraft.crafter.search", "Search...");
        add("screen.nuclearcraft.crafter.view", "View: %s");
        add("screen.nuclearcraft.crafter.mode.stored", "Stored");
        add("screen.nuclearcraft.crafter.mode.craftable", "Craftable");
        add("screen.nuclearcraft.crafter.mode.both", "Both");
        add("screen.nuclearcraft.crafter.stored", "In stock: %s");
        add("screen.nuclearcraft.crafter.craftable_tt", "Craftable");
        add("screen.nuclearcraft.crafter.encoder", "Open Pattern Encoder");
        add("screen.nuclearcraft.crafter.encode", "Encode recipe onto a blank pattern");
        add("screen.nuclearcraft.crafter.confirm_title", "Confirm Craft");
        add("screen.nuclearcraft.crafter.confirm", "Confirm");
        add("screen.nuclearcraft.crafter.cancel", "Cancel");
        add("screen.nuclearcraft.crafter.back", "Back");
        add("screen.nuclearcraft.crafter.qty", "QTY: %s");
        add("screen.nuclearcraft.crafter.denied_title", "Crafting Denied");
        add("screen.nuclearcraft.crafter.denied.entry", "%sx %s");
        add("screen.nuclearcraft.crafter.denied.more", "...and %s more");
        add("screen.nuclearcraft.crafter.denied.too_complex", "Bill of materials exceeds planner limits.");
        add("screen.nuclearcraft.crafter.denied.fluid_entry", "%s %s");
        add("screen.nuclearcraft.crafter.mode.crafting_patterns", "Crafting mode: encode 3x3 grid recipes. Click to switch to processing mode.");
        add("screen.nuclearcraft.crafter.mode.processing_patterns", "Processing mode: encode machine recipes (use JEI/EMI + or place inputs). Click to switch to crafting mode.");
        add("screen.nuclearcraft.crafter.processor", "Processor: %s");
        add("screen.nuclearcraft.crafter.no_recipe", "No recipe selected");
        add("tooltip.nuclearcraft.crafting_pattern.crafting", "Crafting pattern");
        add("tooltip.nuclearcraft.crafting_pattern.processing", "Processing pattern: %s");
        add("tooltip.nuclearcraft.crafting_pattern.output", "Output: %s");
        add("message.nuclearcraft.redstone_mode", "Redstone mode: %s");
        add("message.nuclearcraft.redstone_mode.none", "Off");
        add("message.nuclearcraft.redstone_mode.energy", "Energy level");
        add("message.nuclearcraft.redstone_mode.heat", "Heat level");
        add("message.nuclearcraft.redstone_mode.progress", "Fuel progress");
        add("message.nuclearcraft.redstone_mode.items", "Fuel amount");
        add("message.nuclearcraft.redstone_mode.switch", "Activation switch");
        add("message.nuclearcraft.redstone_mode.moderator", "Moderation control");
        add("message.nuclearcraft.beam_port_mode", "Beam port mode: %s");
        add("message.nuclearcraft.beam_port_mode.input", "Input");
        add("message.nuclearcraft.beam_port_mode.output", "Output");
        add("message.nuclearcraft.beam_port_mode.disabled", "Disabled");
        add("gui.nuclearcraft.nuclear_blast", "Nuclear Blast");
        add("gui.nuclearcraft.nuclear_blast.chance", "Chance: %s");
        add("gui.nuclearcraft.fission_fuel", "Fission Reactor: Fuel");
        add("gui.nuclearcraft.fission_boiling", "Fission Reactor: Boiling");
        add("gui.nuclearcraft.fission_boiling.heat", "Heat: %s H");
        add("screen.nuclearcraft.boiling.capacity", "Capacity");
        add("screen.nuclearcraft.boiling.coolant", "Coolant");
        add("screen.nuclearcraft.boiling.hot_coolant", "Hot Coolant");
        add("screen.nuclearcraft.boiling.rate", "Boiling Rate");
        add("screen.nuclearcraft.cooling", "Cooling");

        add("message.nc.multitool.connected_to_tnt", "Linked to TNT at (%1$s, %2$s, %3$s)");
        add("message.nc.multitool.connected_to_bomb", "Linked to bomb at (%1$s, %2$s, %3$s)");
        add("message.nc.multitool.not_your_project", "Not your bomb — placement ownership required.");
        add("message.nc.multitool.armed_confirm", "Armed. Press again within 60 ticks to detonate.");
        add("message.nc.multitool.tnt_detonated", "Triggered TNT at (%1$s, %2$s, %3$s)");
        add("message.nc.multitool.bomb_detonated", "Triggered bomb at (%1$s, %2$s, %3$s)");
        add("tooltip.nc.multitool.desc", "Remote detonator: link a bomb or TNT, then use to fire");
        add("tooltip.nc.multitool.shift.desc", "Sneak to bypass block interactions while linking");
        add("tooltip.nc.multitool.connected_to_bomb", "Linked to bomb: (%1$s, %2$s, %3$s)");
        add("tooltip.nc.multitool.connected_to_tnt", "Linked to TNT: (%1$s, %2$s, %3$s)");
        add("commands.nuclearcraft.no_permission", "Missing required permission for this command.");
        add("commands.nuclearcraft.detonate.none", "No linked multitools to detonate.");
        add("commands.nuclearcraft.detonate.summary", "Detonated %1$s linked target(s).");
        add("screen.nuclearcraft.fission_reactor", "Fission Reactor");
        add("tooltip.nuclearcraft.wait", "Wait: %ss");
        add("tooltip.nuclearcraft.switch_to_boiling", "Switch to Boiling Mode");
        add("tooltip.nuclearcraft.switch_to_energy", "Switch to Energy Mode");
        add("tooltip.fluid.empty", "Empty");
        add("tooltip.fluid.flush", "SHIFT+M1 to flush fluid");
        add("death.attack.acid", "%1$s dissolved in acid");
        add("tooltip.nuclearcraft.fuel.forge_energy", "Power: %s");
        add("tooltip.nuclearcraft.fuel.criticality", "Criticality: %s N/t");
        add("tooltip.nuclearcraft.fuel.heat", "Heat: %s H/t");
        add("tooltip.nuclearcraft.fuel.depletion", "Depletion: %s");
        add("tooltip.nuclearcraft.fuel.efficiency", "Efficiency: %s%%");
        add("tooltip.nuclearcraft.moderator","Fission Reactor moderator. Must be placed adjacent to a fuel cell. \n Each face adjacent to a fuel cell adds +%s%% efficiency and +%s%% heat gen.");

        add("itemGroup.nuclearcraft.fusion_reactor", "NuclearCraft: Fusion Reactor");
        add("screen.nuclearcraft.fusion_reactor", "Fusion Reactor");
        add("screen.nuclearcraft.fusion.charge", "Charge: %s%%");
        add("screen.nuclearcraft.fusion.plasma", "Plasma: %s MK");
        add("screen.nuclearcraft.fusion.heat", "Heat: %s H");
        add("screen.nuclearcraft.fusion.temperature", "Temperature: %s");
        add("screen.nuclearcraft.fusion.efficiency", "Efficiency: %s%%");
        add("screen.nuclearcraft.fusion.output", "Output: %s");
        add("screen.nuclearcraft.fusion.amplification", "Amplification: %s%%");
        add("screen.nuclearcraft.fusion.rf_amplifiers", "RF Amplifiers: %s%%");
        add("screen.nuclearcraft.fusion.rf_adjustment", "RF Adjustment: %s%%");
        add("screen.nuclearcraft.fusion.charging", "Charging: %s%%");
        add("message.nuclearcraft.redstone_mode.efficiency", "Efficiency level");
        add("message.nuclearcraft.redstone_mode.charge", "Charge level");
        add("message.nuclearcraft.redstone_mode.amplification", "RF amplification input");
        add("tooltip.nuclearcraft.fusion.amplification_down", "Decrease amplification");
        add("tooltip.nuclearcraft.fusion.amplification_up", "Increase amplification");
        add("tooltip.nuclearcraft.rf_amplifier.power", "Power: %s");
        add("tooltip.nuclearcraft.rf_amplifier.voltage", "Voltage: %s kV");
        add("tooltip.nuclearcraft.rf_amplifier.efficiency", "Efficiency: %s%%");
        add("tooltip.nuclearcraft.rf_amplifier.heat", "Heat: %s H/t");
        add("tooltip.nuclearcraft.rf_amplifier.max_temp", "Max Temp: %s kK");
        add("tooltip.nuclearcraft.rf_amplifier.not_found", "No RF Amplifiers");
        add("tooltip.nuclearcraft.electromagnet.magnetic_field", "Magnetic Field: %s T");
        add("tooltip.nuclearcraft.electromagnet.efficiency", "Efficiency: %s%%");
        add("tooltip.nuclearcraft.electromagnet.heat", "Heat: %s H/t");
        add("tooltip.nuclearcraft.electromagnet.max_temp", "Max Temp: %s kK");
        add("tooltip.nuclearcraft.electromagnet.power", "Power: %s");
        add("tooltip.nuclearcraft.electromagnet.not_found", "No Electromagnets");

        add("message.nuclearcraft.switch_side.mode", "Side mode: %s");
        add("tooltip.nuclearcraft.use_wrench", "Use a wrench to configure sides");
        add("tooltip.nuclearcraft.content_saved", "Contents are kept when broken");
        add("tooltip.nuclearcraft.magnet.on", "Auto-pickup: ON");
        add("tooltip.nuclearcraft.magnet.off", "Auto-pickup: OFF");
        add("tooltip.nuclearcraft.liquid_capacity", "Capacity: %s");
        add("tooltip.nuclearcraft.liquid_stored", "%s: %s / %s");
        add("tooltip.nuclearcraft.liquid_empty", "Empty (capacity %s)");
        add("tooltip.nuclearcraft.energy_capacity", "Capacity: %s");
        add("tooltip.nuclearcraft.energy_stored", "Energy: %s / %s");

        add("tooltip.nuclearcraft.hev.desc", "Grants extra protection and passive effects while charged");
        add("tooltip.nuclearcraft.hev.qe_charge", "QE Charge: %s / %s");

        add("tooltip.nc.qnp_mode", "Mode: %s");
        add("tooltip.nc.shift_rbm_to_change", "Sneak+Use to change");
        add("tooltip.mode.1", "One Block");
        add("tooltip.mode.3x3", "3x3");
        add("tooltip.mode.3x3x3", "3x3x3");
        add("tooltip.mode.5x5", "5x5");
        add("tooltip.mode.5x5x5", "5x5x5");
        add("tooltip.mode.7x7", "7x7");
        add("tooltip.mode.vein", "Vein");

        add("tooltip.nuclearcraft.energy_per_tick", "Energy per tick: %s");
        add("tooltip.nuclearcraft.pipe_pending_energy", "Energy in transit: %s");
        add("tooltip.nuclearcraft.eu_io", "EU input %s · output %s");
        add("tooltip.nuclearcraft.eu_tier", "%s · EU transfer limit %s");
        add("tooltip.nuclearcraft.eu_upgrade_progress", "Energy upgrades %s/%s for the next tier");
        add("tooltip.nuclearcraft.energy_exported", "Exported last tick: %s");
        add("tooltip.nuclearcraft.energy_generated", "Generated: %s");
        add("tooltip.nuclearcraft.speed_multiplier", "Speed Multiplier: %s");
        add("tooltip.nuclearcraft.upgrade.energy.description", "Reduces speed-upgrade energy costs and expands the processor's energy buffer.");
        add("tooltip.nuclearcraft.upgrade.speed.description", "Increases processing speed.");
        add("tooltip.nuclearcraft.upgrade.stack.description", "Increases speed and processes one parallel recipe per four upgrades.");
        add("tooltip.nuclearcraft.upgrade.quantum.description", "Increases speed and processes one parallel recipe per upgrade.");
        add("tooltip.nuclearcraft.upgrade.energy_capacity", "Energy capacity bonus: +%s%%");
        add("tooltip.nuclearcraft.upgrade.speed_bonus", "Speed multiplier: %sx");
        add("tooltip.nuclearcraft.upgrade.parallel_bonus", "Parallel processing: %sx");

        add("tooltip.nc.resonite_crystal.raw", "Unanalyzed");
        add("tooltip.nc.resonite_crystal.rarity", "Rarity: %s");
        add("tooltip.nc.resonite_crystal.effect", "Effect: %s");
        add("tooltip.nc.resonite_crystal.fe", "Power: %s");
        add("tooltip.nc.resonite_rarity.common", "Common");
        add("tooltip.nc.resonite_rarity.rare", "Rare");
        add("tooltip.nc.resonite_rarity.epic", "Epic");
        add("tooltip.nc.resonite_rarity.legendary", "Legendary");

        add("tooltip.nc.resonite_crystal.patron.noteclip", "Noteclip walked one of these past three checkpoints. The logbook never recorded him leaving.");
        add("tooltip.nc.resonite_crystal.patron.marcin212", "marcin212 swears a shard like this knit his ribs back after the medics had already filed the paperwork.");
        add("tooltip.nc.resonite_crystal.patron.personbelowrocks", "PersonBelowRocks pried a stuck blast door off its rails with one of these in his pocket. The door is still missing.");
        add("tooltip.nc.resonite_crystal.patron.tomdodd4598", "Dr. tomdodd4598 logged this specimen as 'remarkable' in the margins, right where the dosimeter trace flatlines.");
        add("tooltip.nc.resonite_crystal.patron.ethantabler", "ethantabler crossed an anomaly field on a hunch the size of this crystal. Walked out the far side whistling.");
        add("tooltip.nc.resonite_crystal.patron.endleon201", "endleon201 caught a round square in the vest, glanced at this, and marked it down as a good day.");
        add("tooltip.nc.resonite_crystal.patron.sancho_lucky", "sancho.lucky outran the morning blowout with this in hand. Barely. The Zone files 'barely' under 'survived'.");
        add("tooltip.nc.resonite_crystal.patron.cerusvi", "Cerusvi cleared a containment fence the manual flagged as uncrossable. The manual has since been revised.");
        add("tooltip.nc.resonite_crystal.patron.tocix9730", "tocix9730 filed a warranty claim from inside the fireball. Per company policy, it was approved.");

        add("entity.nuclearcraft.gravitational_anomaly", "Gravitational Anomaly");
        add("entity.nuclearcraft.electric_anomaly", "Electric Anomaly");
        add("entity.nuclearcraft.radioactive_anomaly", "Radioactive Anomaly");
        add("entity.nuclearcraft.burning_anomaly", "Burning Anomaly");
        add("entity.nuclearcraft.psycho_anomaly", "Psycho Anomaly");
        add("entity.nuclearcraft.teleporting_anomaly", "Teleporting Anomaly");
    }

    private void particleDescriptions() {
        add("nuclearcraft.particle.up_quark.desc", "The Up Quark is the lightest quark. Up and Down quarks combine to form Protons and Neutrons");
        add("nuclearcraft.particle.antiup_quark.desc", "The Anti-Up Quark is the antimatter partner of the Up Quark.");
        add("nuclearcraft.particle.down_quark.desc", "The Down Quark is the second lightest quark. Up and Down quarks combine to form Protons and Neutrons");
        add("nuclearcraft.particle.antidown_quark.desc", "The Anti-Down Quark is the antimatter partner of the Down Quark.");
        add("nuclearcraft.particle.charm_quark.desc", "The Charm Quark is a heavy version of the Up Quark.");
        add("nuclearcraft.particle.anticharm_quark.desc", "The Anti-Charm Quark is the antimatter partner of the Charm Quark.");
        add("nuclearcraft.particle.strange_quark.desc", "The Strange Quark is a heavy version of the Down Quark.");
        add("nuclearcraft.particle.antistrange_quark.desc", "The Anti-Strange Quark is the antimatter partner of the Strange Quark.");
        add("nuclearcraft.particle.top_quark.desc", "The Top Quark is a very heavy version of the Up Quark.");
        add("nuclearcraft.particle.antitop_quark.desc", "The Anti-Top Quark is the antimatter partner of the Top Quark.");
        add("nuclearcraft.particle.bottom_quark.desc", "The Bottom Quark is a very heavy version of the Down Quark.");
        add("nuclearcraft.particle.antibottom_quark.desc", "The Anti-Bottom Quark is the antimatter partner of the Bottom Quark.");
        add("nuclearcraft.particle.electron.desc", "The Electron is the lightest charged lepton. It is commonly found in orbitals around nuclei, forming atoms.");
        add("nuclearcraft.particle.positron.desc", "The Positron is the antimatter partner of the Electron. When an electron and positron meet they annihilate, converting all their mass into energy in the form of two gamma rays.");
        add("nuclearcraft.particle.electron_neutrino.desc", "The Electron Neutrino is the neutrino partner of the Electron.");
        add("nuclearcraft.particle.electron_antineutrino.desc", "The Electron Antineutrino is the antimatter partner of the Electron Neutrino.");
        add("nuclearcraft.particle.muon.desc", "The Muon is essentially a heavy electron.");
        add("nuclearcraft.particle.antimuon.desc", "The Anti-Muon is the antimatter partner of the Muon.");
        add("nuclearcraft.particle.muon_neutrino.desc", "The Muon Neutrino is the neutrino partner of the Muon.");
        add("nuclearcraft.particle.muon_antineutrino.desc", "The Muon Antineutrino is the antimatter partner of the Muon Neutrino.");
        add("nuclearcraft.particle.tau.desc", "The Tau is essentially a very heavy electron.");
        add("nuclearcraft.particle.antitau.desc", "The Anti-Tau is the antimatter partner of the Tau.");
        add("nuclearcraft.particle.tau_neutrino.desc", "The Tau Neutrino is the neutrino partner of the Tau.");
        add("nuclearcraft.particle.tau_antineutrino.desc", "The Tau Antineutrino is the antimatter partner of the Tau Neutrino.");
        add("nuclearcraft.particle.photon.desc", "Photons are the particles that make up light. They are the carriers of the electromagnetic force. High-energy Photons are called gamma rays.");
        add("nuclearcraft.particle.gluon.desc", "Gluons are the carriers of the strong force. The strong force binds quarks together to create composite particles like protons and neutrons.");
        add("nuclearcraft.particle.w_plus_boson.desc", "The Z and W bosons are the carriers of the weak force. The weak force allows certain particles to decay and is responsible for beta decay.");
        add("nuclearcraft.particle.w_minus_boson.desc", "The Z and W bosons are the carriers of the weak force. The weak force allows certain particles to decay and is responsible for beta decay.");
        add("nuclearcraft.particle.z_boson.desc", "The Z and W bosons are the carriers of the weak force. The weak force allows certain particles to decay and is responsible for beta decay.");
        add("nuclearcraft.particle.higgs_boson.desc", "The Higgs Boson is the boson of the Higgs Field which is responsible for giving particles their mass.");
        add("nuclearcraft.particle.proton.desc", "The Proton is a nucleon. Together with the Neutron, it makes up the nucleus of atoms.");
        add("nuclearcraft.particle.antiproton.desc", "The Anti-Proton is the antimatter partner of the Proton.");
        add("nuclearcraft.particle.neutron.desc", "The Neutron is a nucleon. Together with the Proton, it makes up the nucleus of atoms. Neutrons are used in nuclear fission to split fissile nuclei.");
        add("nuclearcraft.particle.antineutron.desc", "The Anti-Neutron is the antimatter partner of the Neutron.");
        add("nuclearcraft.particle.deuteron.desc", "The Deuteron is the nucleus of a Deuterium Atom.");
        add("nuclearcraft.particle.antideuteron.desc", "The Anti-Deuteron is the antimatter partner of the Deuteron.");
        add("nuclearcraft.particle.alpha.desc", "Alpha Particle is another name for the nucleus of helium 4. It is commonly released in the decay of heavy elements like uranium and plutonium.");
        add("nuclearcraft.particle.antialpha.desc", "The Anti-Alpha Particle is the antimatter partner of the Alpha Particle.");
        add("nuclearcraft.particle.pion_plus.desc", "Pions are responsible for holding nuclei together. Although not colored themselves, they distribute the \"residual\" strong force that keeps nuclei bound.");
        add("nuclearcraft.particle.pion_naught.desc", "Pions are responsible for holding nuclei together. Although not colored themselves, they distribute the \"residual\" strong force that keeps nuclei bound.");
        add("nuclearcraft.particle.pion_minus.desc", "Pions are responsible for holding nuclei together. Although not colored themselves, they distribute the \"residual\" strong force that keeps nuclei bound.");
        add("nuclearcraft.particle.triton.desc", "The Triton is the nucleus of a Tritium Atom.");
        add("nuclearcraft.particle.antitriton.desc", "The Anti-Triton is the antimatter partner of the Triton.");
        add("nuclearcraft.particle.helion.desc", "The Helion is the nucleus of a Helium-3 Atom.");
        add("nuclearcraft.particle.antihelion.desc", "The Anti-Helion is the antimatter partner of the Helion.");
        add("nuclearcraft.particle.boron_ion.desc", "A Boron atom with one electron missing.");
        add("nuclearcraft.particle.calcium_48_ion.desc", "A Calcium-48 atom with one electron missing. A particularly neutron-rich atom, useful for creating superheavy elements.");
        add("nuclearcraft.particle.kaon_plus.desc", "The Kaon + is a meson with strangeness of 1.");
        add("nuclearcraft.particle.kaon_naught.desc", "The Kaon 0 is a meson with strangeness of 1.");
        add("nuclearcraft.particle.antikaon_naught.desc", "The Anti-Kaon 0 is a meson with strangeness of -1.");
        add("nuclearcraft.particle.kaon_minus.desc", "The Kaon - is a meson with strangeness of -1.");
        add("nuclearcraft.particle.eta.desc", "Eta Mesons are flavorless mesons, meaning their flavor numbers like strangeness and isospin are 0.");
        add("nuclearcraft.particle.eta_prime.desc", "Eta Mesons are flavorless mesons, meaning their flavor numbers like strangeness and isospin are 0.");
        add("nuclearcraft.particle.charmed_eta.desc", "Eta Mesons are flavorless mesons, meaning their flavor numbers like strangeness and isospin are 0.");
        add("nuclearcraft.particle.bottom_eta.desc", "Eta Mesons are flavorless mesons, meaning their flavor numbers like strangeness and isospin are 0.");
        add("nuclearcraft.particle.glueball.desc", "Glueballs are particles made entirely out of gluons.");
        add("nuclearcraft.particle.sigma_plus.desc", "Sigma Baryons contain one Strange Quark. They are heavier than Protons and Neutrons.");
        add("nuclearcraft.particle.antisigma_plus.desc", "Anti-Sigma Baryons contain one Anti-Strange Quark. They are heavier than Anti-Protons and Anti-Neutrons.");
        add("nuclearcraft.particle.sigma_minus.desc", "Sigma Baryons contain one Strange Quark. They are heavier than Protons and Neutrons.");
        add("nuclearcraft.particle.antisigma_minus.desc", "Anti-Sigma Baryons contain one Anti-Strange Quark. They are heavier than Anti-Protons and Anti-Neutrons.");
        add("nuclearcraft.particle.delta_plus_plus.desc", "Delta ++ is a baryon containing three Up Quarks. It quickly decays via the strong force.");
        add("nuclearcraft.particle.antidelta_plus_plus.desc", "Anti-Delta ++ is a baryon containing three Anti-Up Quarks. It quickly decays via the strong force.");
        add("nuclearcraft.particle.delta_minus.desc", "Delta - is a baryon containing three Down Quarks. It quickly decays via the strong force.");
        add("nuclearcraft.particle.antidelta_minus.desc", "Anti-Delta - is a baryon containing three Anti-Down Quarks. It quickly decays via the strong force.");
    }

    private void compat() {
        add("tis3d.manual.serial_protocols.nuclearcraft_fission", "NuclearCraft Fission Reactor");
        add("tis3d.manual.serial_protocols.nuclearcraft_fusion", "NuclearCraft Fusion Reactor");
        add("tooltip.nc.bearing.create", "Supports Create kinetic energy.");
    }

    private void fuelInfo() {
        add("jei.category." + MODID + ".fuel_info", "Fuel Variants");
        add("jei.category." + MODID + ".isotope_info", "Isotope Forms");
        add("jei.category." + MODID + ".particle_info", "Particle Info");
        add("jei.category." + MODID + ".particle_source_info", "Particle Sources");
        add("emi.category." + MODID + ".fuel_info", "Fuel Variants");
        add("emi.category." + MODID + ".isotope_info", "Isotope Forms");
        add("emi.category." + MODID + ".particle_info", "Particle Info");
        add("emi.category." + MODID + ".particle_source_info", "Particle Sources");
        add("gui.nuclearcraft.jei.particle.mass", "Mass: %s");
        add("gui.nuclearcraft.jei.particle.charge", "Charge: %s");
        add("gui.nuclearcraft.jei.particle.spin", "Spin: %s");
        add("gui.nuclearcraft.jei.particle.colour", "Feels Strong Force: %s");
        add("gui.nuclearcraft.jei.particle.weak", "Feels Weak Force: %s");
        add("jei.nuclearcraft.particle.energy", "Energy: %s");
        add("label.nuclearcraft.energy", "Energy: %s");
        add("label.nuclearcraft.energy_any", "Energy: Any");
        add("label.nuclearcraft.energy_minimum", "Energy: %s or more");
        add("label.nuclearcraft.energy_range", "Energy: %s - %s");
        add("label.nuclearcraft.cross_section", "Cross-section: %s%%");
        add("emi.category." + MODID + ".target_chamber", "Target Chamber");
        add("emi.category." + MODID + ".decay_chamber", "Decay Chamber");
        add("emi.category." + MODID + ".collision_chamber", "Collision Chamber");
        add("tooltip.nuclearcraft.particlestack.amount", "%s particles");
        add("tooltip.nuclearcraft.particlestack.energy", "Energy: %s");
        add("tooltip.nuclearcraft.particlestack.focus", "Focus: %s");
        add("jei.nuclearcraft.fuel_info.title", "%s - Available Forms");
        add("jei.nuclearcraft.fuel_info.row", "%s | H/t %s | D %ds");
        add("jei.nuclearcraft.fuel_info.row_triso", "Criticality %d | H/t %s | D %ds");
        add("jei.nuclearcraft.isotope_info.title", "%s - Forms");
        add("fuel.variant.default", "Metal");
        add("fuel.variant.oxide", "Oxide");
        add("fuel.variant.nitride", "Nitride");
        add("fuel.variant.zirconium_alloy", "Zr");
        add("fuel.variant.triso", "TRISO");
    }
}
