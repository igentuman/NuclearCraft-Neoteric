package igentuman.nc.handler.energy;

/** Committed amounts for both directions, shared across every view of an endpoint. */
public final class TickEnergyBudget {
    private long tick = Long.MIN_VALUE;
    private long received;
    private long extracted;
    private long previousExtracted;

    public long extractedLastTick(long now) {
        if (tick == now - 1) return extracted;
        return tick == now ? previousExtracted : 0;
    }

    public long remaining(long now, boolean receive, long limit) {
        long spent = tick == now ? receive ? received : extracted : 0;
        return Math.max(0, limit - spent);
    }

    public void spend(long now, boolean receive, long amount) {
        if (tick != now) {
            previousExtracted = tick == now - 1 ? extracted : 0;
            tick = now;
            received = 0;
            extracted = 0;
        }
        if (receive) received += amount;
        else extracted += amount;
    }
}
