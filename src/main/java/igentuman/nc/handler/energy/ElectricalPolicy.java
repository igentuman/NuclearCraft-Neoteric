package igentuman.nc.handler.energy;

import java.util.List;
import java.util.Map;

public record ElectricalPolicy(Mode mode, boolean miAvailable, int fePerEu,
                               Map<String, Tier> tiers, Map<String, Tier> overrides, List<Tier> ladder) {
    public static final int MAX_FE_PER_EU = 1_000;
    public static final ElectricalPolicy FE = new ElectricalPolicy(Mode.FE, false, 10, Map.of(), Map.of(), List.of());

    public ElectricalPolicy {
        tiers = Map.copyOf(tiers);
        overrides = Map.copyOf(overrides);
        ladder = List.copyOf(ladder);
    }

    public enum Mode { FE, EU, BOTH, DISABLED }

    public record Tier(String id, String label, long limit) {
        private static final Tier NONE = new Tier("", "", 0);
    }

    public boolean fe() {
        return mode == Mode.FE || mode == Mode.BOTH;
    }

    public boolean eu() {
        return mode == Mode.EU || mode == Mode.BOTH;
    }

    public Tier tier(String family, String entry) {
        return overrides.getOrDefault(entry, tiers.getOrDefault(family, ladder.isEmpty() ? Tier.NONE : ladder.getFirst()));
    }

    public Tier processorTier(String entry, int upgrades) {
        Tier base = tier("processor_base", entry);
        if (ladder.isEmpty() || upgrades < 16) return base;
        return ladder.get(Math.min(ladder.size() - 1, ladder.indexOf(base) + upgrades / 16));
    }

    public List<Tier> choices(Tier minimum) {
        int start = ladder.indexOf(minimum);
        return start < 0 ? List.of() : ladder.subList(start, ladder.size());
    }

    public Tier selected(Tier minimum, String savedId) {
        if (savedId == null || minimum.id.equals(savedId)) return minimum;
        int start = ladder.indexOf(minimum);
        if (start < 0) return minimum;
        for (int i = start + 1; i < ladder.size(); i++) {
            Tier tier = ladder.get(i);
            if (tier.id.equals(savedId)) return tier;
        }
        return minimum;
    }
}
