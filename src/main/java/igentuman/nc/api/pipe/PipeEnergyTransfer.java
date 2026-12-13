package igentuman.nc.api.pipe;

import igentuman.nc.block_entity.pipe.PipeConnectorBE;
import igentuman.nc.handler.energy.ElectricalAccess;
import igentuman.nc.handler.energy.EnergyUnits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.List;

public final class PipeEnergyTransfer {
    private static final Direction[] FACES = Direction.values();

    private PipeEnergyTransfer() {}

    public static boolean hasRoute(PipeConnectorBE requester, Direction side, boolean receive) {
        if (!requester.energyProxyAvailable() || !requester.redstoneAllows() || !(requester.getLevel() instanceof ServerLevel level)) return false;
        PipeNetwork network = requester.getNetwork();
        if (network == null) return false;
        var manager = PipeNetworkManager.get(level.dimension());
        List<Long> candidates = receive ? network.getDestinations(PipeCapabilityType.ENERGY, manager)
                : network.getSources(PipeCapabilityType.ENERGY, manager);
        long requesterOwner = owner(level, requester.getBlockPos().relative(side));
        for (long pos : candidates) {
            var connector = manager.getConnectorBE(pos);
            if (connector == null || !connector.redstoneAllows()) continue;
            for (Direction face : FACES) {
                if (connector == requester && face == side) continue;
                if (usable(connector.energyNeighbor(face, true), receive)
                        && owner(level, connector.getBlockPos().relative(face)) != requesterOwner) return true;
            }
        }
        return false;
    }

    public static long passive(PipeConnectorBE requester, Direction side, boolean receive, boolean eu,
                               long requested, boolean simulate) {
        if (requested <= 0 || !requester.energyProxyAvailable() || !requester.redstoneAllows() || !(requester.getLevel() instanceof ServerLevel level)) return 0;
        var policy = ElectricalAccess.server();
        if (eu ? !policy.eu() : !policy.fe()) return 0;
        var network = requester.getNetwork();
        if (network == null || !network.beginEnergy()) return 0;
        try {
            var manager = PipeNetworkManager.get(level.dimension());
            long tick = level.getGameTime();
            long limit = policy.limit(ElectricalAccess.tier(policy, requester));
            long allowed = eu ? Math.min(requested, network.euBudget.remaining(tick, receive, limit)) : requested;
            List<Long> connectors = receive ? network.getDestinations(PipeCapabilityType.ENERGY, manager)
                    : network.getSources(PipeCapabilityType.ENERGY, manager);
            BlockPos neighbor = side == null ? null : requester.getBlockPos().relative(side);
            long requesterOwner = neighbor == null ? requester.getBlockPos().asLong() : owner(level, neighbor);
            long moved = 0;
            for (long pos : connectors) {
                if (moved >= allowed) break;
                PipeConnectorBE connector = manager.getConnectorBE(pos);
                if (connector == null || !connector.redstoneAllows()) continue;
                for (Direction face : FACES) {
                    if (connector == requester && (side == null || side == face)) continue;
                    IEnergyStorage storage = connector.energyNeighbor(face, eu);
                    if (!usable(storage, receive)) continue;
                    BlockPos endpoint = connector.getBlockPos().relative(face);
                    if (owner(level, endpoint) == requesterOwner
                            || !network.visitedEnergy.add(identity(level, endpoint, receive))) continue;
                    moved += boundedMove(storage, receive, allowed - moved, simulate);
                    if (moved >= allowed) break;
                }
            }
            if (eu && !simulate && moved > 0) network.euBudget.spend(tick, receive, moved);
            return moved;
        } finally {
            network.endEnergy();
        }
    }

    public static long pull(ServerLevel level, PipeConnectorBE source, List<Long> destinations,
                            PipeNetworkManager manager, int feLimit) {
        var policy = ElectricalAccess.server();
        var network = source.getNetwork();
        if (network == null || !network.beginEnergy()) return 0;
        try {
            long tick = level.getGameTime();
            long euLimit = policy.limit(ElectricalAccess.tier(policy, source));
            long feRemaining = feLimit;
            long delivered = 0;
            if (source.pendingEnergy() > 0) {
                boolean eu = source.pendingEu();
                if (eu ? !policy.eu() : !policy.fe()) return 0;
                long ratio = eu ? policy.fePerEu() : 1;
                long deliverable = eu ? network.euBudget.remaining(tick, true, euLimit) : feRemaining;
                long moved = flush(source, destinations, manager, eu, ratio, deliverable);
                if (eu) network.euBudget.spend(tick, true, moved);
                else feRemaining -= moved;
                delivered += moved * ratio;
                if (source.pendingEnergy() >= ratio) return delivered;
            }
            for (Direction srcFace : FACES) {
                var euSource = policy.eu() ? source.energyNeighbor(srcFace, true) : null;
                var feSource = policy.fe() ? source.energyNeighbor(srcFace, false) : null;
                if (!usable(euSource, false) && !usable(feSource, false)) continue;
                BlockPos srcPos = source.getBlockPos().relative(srcFace);
                long sourceId = identity(level, srcPos, false);
                if (!network.visitedSources.add(sourceId)) continue;
                long owner = owner(level, srcPos);
                long sourceFeRemaining = -1;
                network.visitedEnergy.clear();
                for (long pos : destinations) {
                    PipeConnectorBE target = manager.getConnectorBE(pos);
                    if (target == null || target == source || !target.redstoneAllows()) continue;
                    for (Direction face : FACES) {
                        BlockPos destPos = target.getBlockPos().relative(face);
                        if (!level.hasChunkAt(destPos) || owner(level, destPos) == owner) continue;
                        var euTarget = usable(euSource, false) ? target.energyNeighbor(face, true) : null;
                        boolean eu = usable(euTarget, true);
                        if (source.pendingEnergy() > 0 && eu != source.pendingEu()) continue;
                        if (!eu && !usable(feSource, false)) continue;
                        var sink = eu ? euTarget : target.energyNeighbor(face, false);
                        if (!usable(sink, true)) continue;
                        if (!eu && sourceFeRemaining < 0) {
                            sourceFeRemaining = boundedMove(feSource, false, feRemaining, true);
                        }
                        long budget = eu ? Math.min(network.euBudget.remaining(tick, false, euLimit),
                                network.euBudget.remaining(tick, true, euLimit)) : Math.min(feRemaining, sourceFeRemaining);
                        if (budget <= 0 || !network.visitedEnergy.add(identity(level, destPos, true))) continue;
                        var from = eu ? euSource : feSource;
                        long rate = eu ? policy.fePerEu() : 1;
                        long available = boundedMove(from, false, Math.min(budget, (Long.MAX_VALUE - source.pendingEnergy()) / rate), true);
                        long accepted = boundedMove(sink, true, available, true);
                        long extracted = boundedMove(from, false, accepted, false);
                        if (extracted == 0) continue;
                        source.addPending(extracted * rate, eu);
                        long inserted = boundedMove(sink, true, extracted, false);
                        source.removePending(inserted * rate);
                        if (eu) {
                            network.euBudget.spend(tick, false, extracted);
                            network.euBudget.spend(tick, true, inserted);
                        } else {
                            feRemaining -= extracted;
                            sourceFeRemaining -= extracted;
                        }
                        delivered += inserted * rate;
                        if (inserted < extracted) return delivered;
                        if (!eu && feRemaining == 0 && !policy.eu()) return delivered;
                        break;
                    }
                }
            }
            return delivered;
        } finally {
            network.endEnergy();
        }
    }

    private static long flush(PipeConnectorBE source, List<Long> destinations, PipeNetworkManager manager,
                              boolean eu, long ratio, long limit) {
        long left = Math.min(limit, source.pendingEnergy() / ratio);
        long total = 0;
        for (long pos : destinations) {
            if (left <= 0) break;
            PipeConnectorBE target = manager.getConnectorBE(pos);
            if (target == null || target == source || !target.redstoneAllows()) continue;
            for (Direction face : FACES) {
                var sink = target.energyNeighbor(face, eu);
                if (!usable(sink, true)) continue;
                long inserted = boundedMove(sink, true, left, false);
                source.removePending(inserted * ratio);
                total += inserted;
                left -= inserted;
                if (left == 0) break;
            }
        }
        return total;
    }

    public static boolean usable(IEnergyStorage storage, boolean receive) {
        return storage != null && (receive ? storage.canReceive() : storage.canExtract());
    }

    private static long boundedMove(IEnergyStorage storage, boolean receive, long request, boolean simulate) {
        return Math.clamp(EnergyUnits.move(storage, receive, request, simulate), 0, request);
    }

    private static long owner(ServerLevel level, BlockPos pos) {
        BlockEntity block = level.getBlockEntity(pos);
        return block == null ? pos.asLong() : ElectricalAccess.owner(block).getBlockPos().asLong();
    }

    private static long identity(ServerLevel level, BlockPos pos, boolean receive) {
        BlockEntity block = level.getBlockEntity(pos);
        if (!receive && ElectricalAccess.outputPort(block)) return pos.asLong();
        return block == null ? pos.asLong() : ElectricalAccess.owner(block).getBlockPos().asLong();
    }
}
