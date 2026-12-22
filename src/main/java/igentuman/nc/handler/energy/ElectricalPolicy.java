package igentuman.nc.handler.energy;

import java.util.Map;

public record ElectricalPolicy(Mode mode, boolean miAvailable, int fePerEu,
                               Map<String, Tier> tiers, Map<String, Tier> overrides, Map<Tier, Long> limits) {
    public static final int MAX_FE_PER_EU = 1_000;
    public static final ElectricalPolicy FE = new ElectricalPolicy(Mode.FE, false, 10, Map.of(), Map.of(), Map.of());

    public ElectricalPolicy {
        tiers = Map.copyOf(tiers);
        overrides = Map.copyOf(overrides);
        limits = Map.copyOf(limits);
    }

    public enum Mode { FE, EU, BOTH, DISABLED }

    public enum Tier {
        LV("lv", 256), MV("mv", 1_024), HV("hv", 8_192), EV("ev", 65_536),
        SUPERCONDUCTOR("superconductor", 1_024_000_000);

        public final String id;
        public final long defaultLimit;
        private static final Tier[] LADDER = values();

        Tier(String id, long defaultLimit) {
            this.id = id;
            this.defaultLimit = defaultLimit;
        }

        public Tier upgrade(int items) {
            return LADDER[Math.min(LADDER.length - 1, ordinal() + items / 16)];
        }
    }

    public boolean fe() {
        return mode == Mode.FE || mode == Mode.BOTH;
    }

    public boolean eu() {
        return mode == Mode.EU || mode == Mode.BOTH;
    }

    public long limit(Tier tier) {
        return limits.getOrDefault(tier, tier.defaultLimit);
    }

    public Tier tier(String family, String entry) {
        return overrides.getOrDefault(entry, tiers.getOrDefault(family, Tier.LV));
    }
}
