package igentuman.nc.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.Config;
import igentuman.nc.NuclearCraft;
import igentuman.nc.handler.energy.ElectricalPolicy;
import igentuman.nc.handler.energy.ElectricalPolicy.Mode;
import igentuman.nc.handler.energy.ElectricalPolicy.Tier;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ElectricalConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.ConfigValue<String> MODE;
    private static final Map<String, ModConfigSpec.ConfigValue<String>> TIERS = new HashMap<>();
    private static final ModConfigSpec.ConfigValue<Config> ENTRY_TIERS;
    private static final Map<String, String> DEFAULT_ENTRIES = Map.of(
            "californium_rtg", "mv",
            "basic_voltaic_pile", "lv", "advanced_voltaic_pile", "mv",
            "du_voltaic_pile", "hv", "elite_voltaic_pile", "ev",
            "basic_lithium_ion_battery", "hv", "advanced_lithium_ion_battery", "ev",
            "du_lithium_ion_battery", "ev", "elite_lithium_ion_battery", "ev");

    static {
        var builder = new ModConfigSpec.Builder();
        MODE = builder.comment("fe, eu, or fe_eu. Changes take effect on server restart.")
                .define("energy_type", "fe_eu");
        builder.push("eu");
        tier(builder, "pipe", "hv");
        tier(builder, "processor_base", "lv");
        for (String name : List.of("reactor", "turbine", "accelerator", "particle_chamber",
                "heat_exchanger", "kugelblitz", "expl", "charging_station")) {
            tier(builder, name, "ev");
        }
        tier(builder, "battery", "hv");
        tier(builder, "generator", "lv");
        tier(builder, "engineers_crafter", "lv");
        ENTRY_TIERS = builder.comment("Optional per-block overrides keyed by registry ID.")
                .define("entry_tiers", ElectricalConfig::defaultEntries, value -> value instanceof Config);
        SPEC = builder.pop().build();
    }

    private ElectricalConfig() {}

    private static Config defaultEntries() {
        Config config = CommentedConfig.inMemory();
        DEFAULT_ENTRIES.forEach((name, tier) -> config.set(List.of("nuclearcraft:" + name), tier));
        return config;
    }

    private static void tier(ModConfigSpec.Builder builder, String key, String fallback) {
        String comment = switch (key) {
            case "reactor", "turbine", "kugelblitz" -> "Minimum MI cable tier ID for port or fusion core selection.";
            default -> "Registered MI cable tier ID.";
        };
        TIERS.put(key, builder.comment(comment).define(key + "_tier", fallback));
    }

    private static Tier parseTier(Map<String, Tier> available, String key, Object value, Tier fallback) {
        Tier tier = available.get(value);
        if (tier != null) return tier;
        NuclearCraft.LOGGER.warn("Invalid energy.toml {} value '{}'. Available MI tiers: {}", key, value, available.keySet());
        return fallback;
    }

    public static ElectricalPolicy read(boolean mi, int ratio, List<Tier> ladder) {
        Mode configured = switch (MODE.get()) {
            case "fe" -> Mode.FE;
            case "eu" -> Mode.EU;
            case "fe_eu" -> Mode.BOTH;
            default -> {
                NuclearCraft.LOGGER.warn("Invalid energy.toml energy_type '{}'. Expected fe, eu, or fe_eu. Using fe_eu.", MODE.get());
                yield Mode.BOTH;
            }
        };
        Mode mode = !ladder.isEmpty() ? configured : configured == Mode.EU ? Mode.DISABLED : Mode.FE;
        if (mode == Mode.DISABLED) {
            NuclearCraft.LOGGER.warn("NCN energy_type is eu and no MI cable tiers are available. External electrical transfer is disabled.");
        }
        if (ladder.isEmpty()) return new ElectricalPolicy(mode, mi, ratio, Map.of(), Map.of(), ladder);

        Map<String, Tier> available = new HashMap<>();
        for (Tier tier : ladder) available.put(tier.id(), tier);
        Map<String, Tier> tiers = new HashMap<>();
        TIERS.forEach((name, value) -> tiers.put(name, parseTier(available, "eu." + name + "_tier", value.get(),
                available.getOrDefault(value.getDefault(), ladder.getFirst()))));
        Map<String, Tier> entries = new HashMap<>();
        Map<String, Object> overrides = new HashMap<>();
        DEFAULT_ENTRIES.forEach((name, tier) -> overrides.put("nuclearcraft:" + name, tier));
        overrides.putAll(ENTRY_TIERS.get().valueMap());
        overrides.forEach((id, value) -> {
            String name = id.startsWith("nuclearcraft:") ? id.substring("nuclearcraft:".length()) : id;
            Tier tier = parseTier(available, "eu.entry_tiers." + id, value,
                    available.get(DEFAULT_ENTRIES.get(name)));
            if (tier != null) entries.put(name, tier);
        });
        return new ElectricalPolicy(mode, mi, ratio, tiers, entries, ladder);
    }
}
