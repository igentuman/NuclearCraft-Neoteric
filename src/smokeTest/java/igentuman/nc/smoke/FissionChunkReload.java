package igentuman.nc.smoke;

import com.mojang.logging.LogUtils;
import igentuman.nc.block.fission.FissionCasingBlock;
import igentuman.nc.block.fission.FissionFuelCellBlock;
import igentuman.nc.block.fission.entity.FissionControllerBE;
import igentuman.nc.multiblock.ValidationResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Mod.EventBusSubscriber(modid = "nuclearcraft")
public final class FissionChunkReload {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation TEMPLATE = new ResourceLocation("nuclearcraft_smoke", "fission_reactor");
    private static final BlockPos LOAD_POS = new BlockPos(512, 140, 896);
    private static final ChunkPos LOAD_CHUNK = new ChunkPos(LOAD_POS);
    private static final TicketType<ChunkPos> RELOAD_TICKET =
            TicketType.create("nuclearcraft_smoke_fission", Comparator.comparingLong(ChunkPos::toLong));
    private static final int PHASE_TIMEOUT = 400;
    private static final int UNLOADED_TICKS = 10;
    private static final int STAGE_TICKS = 5;
    private static final int STABILITY_TICKS = 40;

    private static FissionChunkReload test;

    private final ServerLevel level;
    private final Path result;
    private final List<Reactor> reactors = new ArrayList<>();
    private final List<String> failures = new ArrayList<>();
    private final StructureTemplate template;
    private TpsTestLoad load;
    private boolean slow;
    private boolean unloadStarted;
    private boolean reloadEnabled;
    private int batchStarted;

    private enum Placement {
        SINGLE(0, 0, false), X_EDGE(13, 0, false), Z_EDGE(0, 13, false),
        CORNER(13, 13, false), Y_BOUNDARY(0, 0, true), CORNER_AND_Y(13, 13, true);

        final int x;
        final int z;
        final boolean crossesSection;

        Placement(int x, int z, boolean crossesSection) {
            this.x = x;
            this.z = z;
            this.crossesSection = crossesSection;
        }
    }

    private enum Phase {
        FORM, UNLOAD, STAY_UNLOADED, STAGED_RELOAD, RECOVER, STABLE,
        CASING_ERROR, CASING_REPAIR, INTERIOR_ERROR, INTERIOR_REPAIR, ANALYZE, DONE
    }

    private FissionChunkReload(ServerLevel level, Path result) {
        this.level = level;
        this.result = result;
        this.template = level.getStructureManager().get(TEMPLATE).orElseThrow();
    }

    @SubscribeEvent
    public static void start(ServerStartedEvent event) {
        String result = System.getProperty("nuclearcraft.smoke.fissionReload");
        if (result != null) {
            test = new FissionChunkReload(event.getServer().overworld(), Path.of(result));
            test.buildBatch(false, event.getServer().getTickCount());
        }
    }

    @SubscribeEvent
    public static void chunkUnloaded(ChunkEvent.Unload event) {
        if (test != null && event.getLevel() == test.level) {
            var chunk = event.getChunk();
            var pos = chunk.getPos();
            for (var reactor : test.reactors) {
                if (reactor.originalChunks.get(pos) == chunk) {
                    reactor.unloaded.add(pos);
                }
            }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (test == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        try {
            test.advance(event.getServer().getTickCount());
        } catch (RuntimeException | AssertionError failure) {
            LOGGER.error("Fission chunk reload could not finish", failure);
            test.failures.add(failure.toString());
            test.finish();
        }
    }

    private void buildBatch(boolean slow, int now) {
        this.slow = slow;
        unloadStarted = false;
        reloadEnabled = !slow;
        batchStarted = now;
        reactors.clear();
        for (var placement : Placement.values()) {
            addReactor(placement, false, now);
            if (placement.x != 0 || placement.z != 0) {
                addReactor(placement, true, now);
            }
        }
    }

    private void addReactor(Placement placement, boolean controllerLast, int now) {
        int index = reactors.size();
        var origin = new BlockPos(512 + index % 5 * 96 + placement.x,
                placement.crossesSection ? 77 : 72,
                512 + (slow ? 192 : 0) + index / 5 * 96 + placement.z);
        reactors.add(new Reactor(placement, controllerLast, origin, now));
    }

    private void advance(int now) {
        if (!unloadStarted) {
            boolean formed = reactors.stream().allMatch(reactor -> reactor.isFormed(reactor.original));
            if (now - batchStarted > PHASE_TIMEOUT) {
                throw new AssertionError("Could not establish initial reactor formation and tick load: " + sample()
                        + "\n" + reactors.stream().map(reactor -> reactor.diagnostic(now)).toList());
            }
            if (formed && sample().isNormal()) {
                unloadStarted = true;
                for (var reactor : reactors) {
                    reactor.beginUnload(now);
                }
            }
            return;
        }
        if (!reloadEnabled && reactors.stream().noneMatch(reactor -> reactor.phase == Phase.UNLOAD)) {
            if (load == null) {
                level.setChunkForced(LOAD_CHUNK.x, LOAD_CHUNK.z, true);
                load = new TpsTestLoad(level, LOAD_POS);
            }
            reloadEnabled = load.calibrate();
        }
        for (var reactor : reactors) {
            if (reactor.phase == Phase.DONE) {
                continue;
            }
            try {
                reactor.advance(now);
            } catch (RuntimeException | AssertionError failure) {
                reactor.recordFailure(now, failure.toString());
                reactor.done(now);
            }
        }
        if (reactors.stream().allMatch(reactor -> reactor.phase == Phase.DONE)) {
            var sample = sample();
            if (!(slow ? sample.isSlow() : sample.isNormal())) {
                failures.add("Tick load changed by batch completion (slow=" + slow + "): " + sample);
            }
            if (slow) {
                if (load != null) {
                    load.remove();
                    level.setChunkForced(LOAD_CHUNK.x, LOAD_CHUNK.z, false);
                }
                finish();
            } else {
                buildBatch(true, now);
            }
        }
    }

    private TpsTestLoad.TickSample sample() {
        return load == null ? TpsTestLoad.sample(level, 0) : load.sample();
    }

    private void finish() {
        String outcome = failures.isEmpty() ? "PASS" : String.join(System.lineSeparator(), failures);
        LOGGER.info("Fission chunk reload: {}", outcome);
        try {
            Files.writeString(result, outcome + System.lineSeparator());
        } catch (IOException failure) {
            LOGGER.error("Could not write fission chunk reload result", failure);
        } finally {
            test = null;
            level.getServer().halt(false);
        }
    }

    private final class Reactor {
        final String name;
        final BlockPos controllerPos;
        final BlockPos casingPos;
        final BlockPos interiorPos;
        final BlockState casing;
        final BlockState fuelCell;
        final ChunkPos controllerChunk;
        final List<ChunkPos> order = new ArrayList<>();
        final List<ChunkPos> arrivals = new ArrayList<>();
        final Map<ChunkPos, LevelChunk> originalChunks = new LinkedHashMap<>();
        final Set<ChunkPos> unloaded = new HashSet<>();
        final FissionControllerBE original;
        final boolean checkInterior;
        FissionControllerBE replacement;
        Phase phase = Phase.FORM;
        int phaseStarted;
        int allChunksLoadedAt;
        int nextTicketAt;
        long stoppedTicks;

        Reactor(Placement placement, boolean controllerLast, BlockPos origin, int now) {
            name = placement + (placement.x != 0 || placement.z != 0
                    ? controllerLast ? "/controller-last" : "/controller-first" : "") + (slow ? "/slow" : "/normal");
            phaseStarted = now;
            controllerPos = origin.offset(2, 1, 0);
            casingPos = origin.offset(3, 4, 3);
            interiorPos = origin.offset(3, 3, 3);
            checkInterior = placement == Placement.CORNER_AND_Y;
            controllerChunk = new ChunkPos(controllerPos);
            for (int x = origin.getX() >> 4; x <= (origin.getX() + 4) >> 4; x++) {
                for (int z = origin.getZ() >> 4; z <= (origin.getZ() + 4) >> 4; z++) {
                    var chunk = new ChunkPos(x, z);
                    if (!chunk.equals(controllerChunk)) {
                        order.add(chunk);
                    }
                }
            }
            order.add(controllerLast ? order.size() : 0, controllerChunk);
            level.setChunkForced(controllerChunk.x, controllerChunk.z, true);
            require(template.placeInWorld(level, origin, origin, new StructurePlaceSettings().setIgnoreEntities(true),
                    level.random, 2), "Could not place fission template at " + origin);
            casing = level.getBlockState(casingPos);
            fuelCell = level.getBlockState(origin.offset(2, 3, 3));
            require(casing.getBlock() instanceof FissionCasingBlock && fuelCell.getBlock() instanceof FissionFuelCellBlock,
                    "Unexpected fixture casing or fuel cell");
            level.setBlockAndUpdate(interiorPos, fuelCell);
            original = controllerInLoadedChunk();
            require(original != null, "Missing fission controller at " + controllerPos);
            LOGGER.info("Fission reload {}: controller={} ({}), casing={} ({}), interior={} ({}), planned order={}",
                    name, controllerPos, SectionPos.of(controllerPos), casingPos, SectionPos.of(casingPos),
                    interiorPos, SectionPos.of(interiorPos), order);
        }

        void beginUnload(int now) {
            for (var pos : order) {
                var chunk = loadedChunk(pos);
                require(chunk != null, "Fixture chunk disappeared before unload: " + pos);
                originalChunks.put(pos, chunk);
            }
            level.setChunkForced(controllerChunk.x, controllerChunk.z, false);
            moveTo(Phase.UNLOAD, now);
        }

        void advance(int now) {
            int elapsed = now - phaseStarted;
            if (elapsed > PHASE_TIMEOUT) {
                recordFailure(now, "Timed out");
                if (replacement != null && !replacement.isRemoved()
                        && (phase == Phase.RECOVER || phase == Phase.CASING_REPAIR || phase == Phase.INTERIOR_REPAIR)) {
                    replacement.runAnalyze();
                    moveTo(Phase.ANALYZE, now);
                } else {
                    done(now);
                }
                return;
            }
            switch (phase) {
                case UNLOAD -> {
                    if (unloaded.size() == order.size() && order.stream().allMatch(pos -> loadedChunk(pos) == null)
                            && original.isRemoved()) {
                        stoppedTicks = original.multiblockTicksCounter;
                        LOGGER.info("Fission reload {}: controller stopped at {} multiblock ticks", name, stoppedTicks);
                        moveTo(Phase.STAY_UNLOADED, now);
                    }
                }
                case STAY_UNLOADED -> {
                    require(order.stream().allMatch(pos -> loadedChunk(pos) == null), "Fixture reloaded without a ticket");
                    require(original.multiblockTicksCounter == stoppedTicks, "Removed controller kept ticking");
                    if (reloadEnabled && elapsed >= UNLOADED_TICKS) {
                        requestChunk(order.get(0));
                        moveTo(Phase.STAGED_RELOAD, now);
                    }
                }
                case STAGED_RELOAD -> stageReload(now);
                case RECOVER -> {
                    if (replacement == null) {
                        replacement = controllerInLoadedChunk();
                    }
                    if (replacement != null && isFormed(replacement) && replacement.multiblockTicksCounter > 0) {
                        require(replacement != original && original.isRemoved(), "Original controller was not replaced on reload");
                        LOGGER.info("Fission reload {}: new controller formed {} ticks after all chunks returned",
                                name, now - allChunksLoadedAt);
                        moveTo(Phase.STABLE, now);
                    }
                }
                case STABLE -> {
                    require(isFormed(replacement), "Intact reactor lost formation after reload");
                    if (elapsed >= STABILITY_TICKS) {
                        level.setBlockAndUpdate(casingPos, Blocks.AIR.defaultBlockState());
                        moveTo(Phase.CASING_ERROR, now);
                    }
                }
                case CASING_ERROR -> {
                    if (hasError(ValidationResult.WRONG_OUTER, casingPos)) {
                        level.setBlockAndUpdate(casingPos, casing);
                        moveTo(Phase.CASING_REPAIR, now);
                    }
                }
                case CASING_REPAIR -> {
                    if (isFormed(replacement)) {
                        if (checkInterior) {
                            level.setBlockAndUpdate(interiorPos, Blocks.STONE.defaultBlockState());
                            moveTo(Phase.INTERIOR_ERROR, now);
                        } else {
                            done(now);
                        }
                    }
                }
                case INTERIOR_ERROR -> {
                    if (hasError(ValidationResult.WRONG_INNER, interiorPos)) {
                        level.setBlockAndUpdate(interiorPos, fuelCell);
                        moveTo(Phase.INTERIOR_REPAIR, now);
                    }
                }
                case INTERIOR_REPAIR -> {
                    if (isFormed(replacement)) {
                        done(now);
                    }
                }
                case ANALYZE -> {
                    if (elapsed >= STAGE_TICKS && isFormed(replacement)) {
                        LOGGER.info("Fission reload {} recovered after Analyze at tick {}", name, now);
                        done(now);
                    }
                }
                default -> throw new IllegalStateException("Unexpected phase " + phase);
            }
        }

        void stageReload(int now) {
            int pending = arrivals.size();
            if (pending == order.size()) {
                if (now - phaseStarted >= STAGE_TICKS) {
                    level.setChunkForced(controllerChunk.x, controllerChunk.z, true);
                    moveTo(Phase.RECOVER, now);
                }
                return;
            }
            var expected = order.get(pending);
            for (int i = pending + (nextTicketAt == 0 ? 1 : 0); i < order.size(); i++) {
                require(loadedChunk(order.get(i)) == null, "Chunk " + order.get(i) + " loaded ahead of " + expected);
            }
            if (nextTicketAt != 0) {
                if (now >= nextTicketAt) {
                    requestChunk(expected);
                    nextTicketAt = 0;
                }
                return;
            }
            var chunk = loadedChunk(expected);
            if (chunk != null) {
                require(chunk != originalChunks.get(expected), "Chunk instance survived unload: " + expected);
                arrivals.add(expected);
                LOGGER.info("Fission reload {}: {} returned at tick {} ({}), {}", name, expected, now,
                        expected.equals(controllerChunk) ? "controller" : "remote", sample());
                if (arrivals.size() == order.size()) {
                    allChunksLoadedAt = now;
                } else {
                    nextTicketAt = now + STAGE_TICKS;
                }
                phaseStarted = now;
            }
        }

        void requestChunk(ChunkPos pos) {
            level.getChunkSource().addRegionTicket(RELOAD_TICKET, pos, 0, pos);
        }

        LevelChunk loadedChunk(ChunkPos pos) {
            return level.getChunkSource().getChunkNow(pos.x, pos.z);
        }

        FissionControllerBE controllerInLoadedChunk() {
            var chunk = loadedChunk(controllerChunk);
            return chunk != null && chunk.getBlockEntity(controllerPos) instanceof FissionControllerBE controller
                    ? controller : null;
        }

        boolean isFormed(FissionControllerBE controller) {
            var reactor = controller.getMultiblock();
            return !controller.isRemoved() && !reactor.isMarkedForRemoval() && !reactor.isValidating() && reactor.isFormed()
                    && reactor.validationResult == ValidationResult.VALID && controller.validationResult == ValidationResult.VALID
                    && controller.isCasingValid && controller.isInternalValid;
        }

        boolean hasError(ValidationResult expected, BlockPos pos) {
            var reactor = replacement.getMultiblock();
            return !reactor.isValidating() && !reactor.isFormed()
                    && reactor.validationResult == expected && replacement.validationResult == expected
                    && pos.equals(reactor.errorBlockPos) && pos.equals(replacement.errorBlockPos);
        }

        void moveTo(Phase next, int now) {
            LOGGER.info("Fission reload {}: {} -> {} at tick {} ({} ticks), {}",
                    name, phase, next, now, now - phaseStarted, sample());
            phase = next;
            phaseStarted = now;
        }

        void recordFailure(int now, String reason) {
            String failure = reason + " | " + diagnostic(now);
            LOGGER.error(failure);
            failures.add(failure);
        }

        String diagnostic(int now) {
            var controller = replacement != null ? replacement : original;
            var reactor = controller.getMultiblock();
            return name + " " + phase + " at tick " + now + " (phase ticks=" + (now - phaseStarted)
                    + ", all chunks back at=" + allChunksLoadedAt + "), controller=" + SectionPos.of(controllerPos)
                    + ", casing=" + SectionPos.of(casingPos) + ", interior=" + SectionPos.of(interiorPos)
                    + ", chunks=" + order + ", unloaded=" + unloaded + ", arrivals=" + arrivals
                    + ", loaded=" + order.stream().filter(pos -> loadedChunk(pos) != null).toList()
                    + ", original removed=" + original.isRemoved() + ", original ticks=" + original.multiblockTicksCounter
                    + ", current ticks=" + controller.multiblockTicksCounter + ", formed=" + reactor.isFormed()
                    + ", validating=" + reactor.isValidating() + ", validation=" + reactor.validationResult + " at "
                    + reactor.errorBlockPos + ", controller validation=" + controller.validationResult + " at "
                    + controller.errorBlockPos + ", " + sample();
        }

        void done(int now) {
            level.setChunkForced(controllerChunk.x, controllerChunk.z, false);
            for (var pos : order) {
                level.getChunkSource().removeRegionTicket(RELOAD_TICKET, pos, 0, pos);
            }
            moveTo(Phase.DONE, now);
        }
    }

    private static void require(boolean condition, String reason) {
        if (!condition) {
            throw new AssertionError(reason);
        }
    }
}
