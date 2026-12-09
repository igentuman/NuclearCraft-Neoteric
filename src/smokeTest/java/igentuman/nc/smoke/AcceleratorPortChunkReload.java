package igentuman.nc.smoke;

import com.mojang.logging.LogUtils;
import igentuman.nc.block.accelerator.entity.LinearAcceleratorControllerBE;
import igentuman.nc.block.accelerator.entity.AcceleratorPortBE;
import igentuman.nc.multiblock.ValidationResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

import static igentuman.nc.multiblock.accelerator.AcceleratorRegistration.ACCELERATOR_BLOCKS;
import static igentuman.nc.setup.registration.NCBlocks.NC_ELECTROMAGNETS;

@Mod.EventBusSubscriber(modid = "nuclearcraft")
public final class AcceleratorPortChunkReload {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final BlockPos ORIGIN = new BlockPos(512, 70, 526);
    private static final int LENGTH = 241;
    private static final int PHASE_TIMEOUT_TICKS = 600;
    private static final int RELOAD_CYCLES = 2;
    private static final int STABILITY_TICKS = 40;
    private static final int LOAD_SAMPLE_DELAY = 13;
    private static final BlockPos CONTROLLER_POS = ORIGIN.offset(2, 1, 0);
    private static final BlockPos PORT_POS = ORIGIN.offset(2, 1, LENGTH - 1);
    private static final BlockPos REMOTE_CASING = ORIGIN.offset(1, 1, LENGTH - 1);
    private static final BlockPos LOAD_POS = ORIGIN.offset(96, 20, -16);
    private static final ChunkPos CONTROLLER_CHUNK = new ChunkPos(CONTROLLER_POS);
    private static final ChunkPos PORT_CHUNK = new ChunkPos(PORT_POS);
    private static final ChunkPos LOAD_CHUNK = new ChunkPos(LOAD_POS);
    private static final TicketType<ChunkPos> FIXTURE_TICKET =
            TicketType.create("nuclearcraft_smoke_fixture", Comparator.comparingLong(ChunkPos::toLong));

    private static AcceleratorPortChunkReload test;

    private final ServerLevel level;
    private final Path result;
    private final LoadMode loadMode;
    private LinearAcceleratorControllerBE controller;
    private AcceleratorPortBE previousPort;
    private AcceleratorPortBE reloadedPort;
    private BlockState remoteCasingState;
    private TpsTestLoad load;
    private int calibratedBlocks;
    private int loadStartedAt;
    private int reloads;
    private String automaticFailure;
    private long controllerTicks;
    private int phaseStarted;
    private int stableSince;
    private Phase phase = Phase.FORM;

    private enum Phase {
        FORM, CALIBRATE_LOAD, UNLOAD, CONTROLLER_TICK, RELOAD, REATTACH, STABLE, CASING_ERROR, CASING_REPAIR,
        UNLOAD_AGAIN, STAY_UNLOADED, ANALYZE
    }

    private enum LoadMode {
        NORMAL, SUSTAINED, ON_RELOAD
    }

    private AcceleratorPortChunkReload(ServerLevel level, Path result, LoadMode loadMode) {
        this.level = level;
        this.result = result;
        this.loadMode = loadMode;
        this.phaseStarted = level.getServer().getTickCount();
    }

    @SubscribeEvent
    public static void start(ServerStartedEvent event) {
        String result = System.getProperty("nuclearcraft.smoke.chunkReload");
        if (result == null) {
            return;
        }
        var mode = switch (System.getProperty("nuclearcraft.smoke.acceleratorLoad", "sustained")) {
            case "normal" -> LoadMode.NORMAL;
            case "sustained" -> LoadMode.SUSTAINED;
            case "on-reload" -> LoadMode.ON_RELOAD;
            default -> throw new IllegalArgumentException("Unknown accelerator reload load mode");
        };
        test = new AcceleratorPortChunkReload(event.getServer().overworld(), Path.of(result), mode);
        try {
            test.buildAccelerator();
        } catch (RuntimeException | AssertionError failure) {
            finish(event.getServer(), "Setup failed: " + failure);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (test == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        try {
            test.advance(event.getServer());
        } catch (RuntimeException | AssertionError failure) {
            finish(event.getServer(), (test.automaticFailure != null ? test.automaticFailure + "\n" : "") + failure
                    + " | " + test.diagnostic(event.getServer().getTickCount()));
        }
    }

    private void buildAccelerator() {
        level.setChunkForced(CONTROLLER_CHUNK.x, CONTROLLER_CHUNK.z - 1, true);
        for (int z = CONTROLLER_CHUNK.z; z <= PORT_CHUNK.z; z++) {
            addTicket(new ChunkPos(PORT_CHUNK.x, z));
        }
        var casing = ACCELERATOR_BLOCKS.get("accelerator_casing").get().defaultBlockState();
        for (BlockPos pos : BlockPos.betweenClosed(ORIGIN, ORIGIN.offset(4, 4, LENGTH - 1))) {
            int x = pos.getX() - ORIGIN.getX();
            int y = pos.getY() - ORIGIN.getY();
            int z = pos.getZ() - ORIGIN.getZ();
            if (x == 0 || x == 4 || y == 0 || y == 4 || z == 0 || z == LENGTH - 1) {
                level.setBlockAndUpdate(pos, casing);
            }
        }
        var beam = ACCELERATOR_BLOCKS.get("particle_beam").get().defaultBlockState();
        for (int z = 1; z < LENGTH - 1; z++) {
            level.setBlockAndUpdate(ORIGIN.offset(2, 2, z), beam);
        }
        var magnet = NC_ELECTROMAGNETS.get("basic_electromagnet").get().defaultBlockState();
        level.setBlockAndUpdate(ORIGIN.offset(2, 1, 1), magnet);
        level.setBlockAndUpdate(ORIGIN.offset(2, 3, 1), magnet);
        var beamPort = ACCELERATOR_BLOCKS.get("accelerator_beam_port").get().defaultBlockState();
        level.setBlockAndUpdate(ORIGIN.offset(2, 2, 0),
                beamPort.setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(ORIGIN.offset(2, 2, LENGTH - 1),
                beamPort.setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(PORT_POS, ACCELERATOR_BLOCKS.get("accelerator_port").get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(CONTROLLER_POS, ACCELERATOR_BLOCKS.get("linear_accelerator_controller").get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        controller = (LinearAcceleratorControllerBE) level.getBlockEntity(CONTROLLER_POS);
        previousPort = portInLoadedChunk();
        remoteCasingState = level.getBlockState(REMOTE_CASING);
        require(controller != null && previousPort != null, "Fixture is missing its controller or port");
        LOGGER.info("Accelerator reload {}: controller={} ({}), port={} ({}), casing={} ({})",
                loadMode, CONTROLLER_POS, SectionPos.of(CONTROLLER_POS), PORT_POS, SectionPos.of(PORT_POS),
                REMOTE_CASING, SectionPos.of(REMOTE_CASING));
    }

    private void advance(MinecraftServer server) {
        int now = server.getTickCount();
        if (now - phaseStarted > PHASE_TIMEOUT_TICKS) {
            if (phase == Phase.REATTACH || phase == Phase.STABLE || phase == Phase.CASING_REPAIR) {
                automaticFailure = "Timed out | " + diagnostic(now);
                LOGGER.error(automaticFailure);
                controller.runAnalyze();
                moveTo(Phase.ANALYZE, now);
                return;
            }
            throw new AssertionError("Timed out");
        }
        require(level.getExistingBlockEntity(CONTROLLER_POS) == controller, "The original controller unloaded");
        switch (phase) {
            case FORM -> {
                if (isValidWithPort(previousPort) && sample().isNormal()) {
                    require(MultiblockPortCheck.canReceiveEnergy(controller, previousPort), "Initial port could not transfer energy");
                    if (loadMode == LoadMode.NORMAL) {
                        releaseFixture(now);
                    } else {
                        level.setChunkForced(LOAD_CHUNK.x, LOAD_CHUNK.z, true);
                        load = new TpsTestLoad(level, LOAD_POS);
                        moveTo(Phase.CALIBRATE_LOAD, now);
                    }
                }
            }
            case CALIBRATE_LOAD -> {
                if (load.calibrate()) {
                    if (loadMode == LoadMode.ON_RELOAD) {
                        calibratedBlocks = load.sample().blocks();
                        load.remove();
                        load = null;
                    }
                    releaseFixture(now);
                }
            }
            case UNLOAD -> {
                processPortUnload(previousPort);
                if (!portChunkLoaded() && previousPort.isRemoved()) {
                    controllerTicks = controller.multiblockTicksCounter;
                    moveTo(Phase.CONTROLLER_TICK, now);
                }
            }
            case CONTROLLER_TICK -> {
                require(!portChunkLoaded(), "Port chunk reloaded before the test requested it");
                if (controller.multiblockTicksCounter > controllerTicks
                        && (loadMode != LoadMode.ON_RELOAD || load != null || sample().isNormal())) {
                    addTicket(PORT_CHUNK);
                    if (loadMode == LoadMode.ON_RELOAD && load == null) {
                        load = new TpsTestLoad(level, LOAD_POS, calibratedBlocks);
                        loadStartedAt = now;
                    }
                    moveTo(Phase.RELOAD, now);
                }
            }
            case RELOAD -> {
                var replacement = portInLoadedChunk();
                if (replacement != null && replacement != previousPort) {
                    reloadedPort = replacement;
                    moveTo(Phase.REATTACH, now);
                }
            }
            case REATTACH -> {
                if (isValidWithPort(reloadedPort) && (loadStartedAt == 0 || now - loadStartedAt >= LOAD_SAMPLE_DELAY)) {
                    if (load != null) {
                        requireExpectedLoad();
                    }
                    require(MultiblockPortCheck.canReceiveEnergy(controller, reloadedPort),
                            "Replacement port could not transfer energy");
                    reloads++;
                    stableSince = now;
                    moveTo(Phase.STABLE, now);
                }
            }
            case STABLE -> {
                if (!isValidWithPort(reloadedPort)) {
                    stableSince = now;
                } else if (now - stableSince >= STABILITY_TICKS) {
                    if (reloads < RELOAD_CYCLES) {
                        previousPort = reloadedPort;
                        removeTicket(PORT_CHUNK);
                        moveTo(Phase.UNLOAD, now);
                    } else {
                        level.setBlockAndUpdate(REMOTE_CASING, Blocks.AIR.defaultBlockState());
                        moveTo(Phase.CASING_ERROR, now);
                    }
                }
            }
            case CASING_ERROR -> {
                var accelerator = controller.getMultiblock();
                if (!accelerator.isFormed() && accelerator.validationResult == ValidationResult.WRONG_OUTER
                        && REMOTE_CASING.equals(accelerator.errorBlockPos)
                        && controller.validationResult == ValidationResult.WRONG_OUTER
                        && REMOTE_CASING.equals(controller.errorBlockPos)) {
                    level.setBlockAndUpdate(REMOTE_CASING, remoteCasingState);
                    moveTo(Phase.CASING_REPAIR, now);
                }
            }
            case CASING_REPAIR -> {
                if (isValidWithPort(reloadedPort)) {
                    removeTicket(PORT_CHUNK);
                    moveTo(Phase.UNLOAD_AGAIN, now);
                }
            }
            case UNLOAD_AGAIN -> {
                processPortUnload(reloadedPort);
                if (!portChunkLoaded() && reloadedPort.isRemoved()) {
                    moveTo(Phase.STAY_UNLOADED, now);
                }
            }
            case STAY_UNLOADED -> {
                require(!portChunkLoaded(), "Port chunk reloaded after the test removed its ticket");
                if (now - phaseStarted >= STABILITY_TICKS) {
                    requireExpectedLoad();
                    if (load != null) {
                        load.remove();
                        level.setChunkForced(LOAD_CHUNK.x, LOAD_CHUNK.z, false);
                    }
                    finish(server, "PASS");
                }
            }
            case ANALYZE -> {
                if (isValidWithPort(reloadedPort)) {
                    finish(server, automaticFailure + "\nAnalyze restored attachment at tick " + now);
                }
            }
        }
    }

    private void releaseFixture(int now) {
        for (int z = CONTROLLER_CHUNK.z; z <= PORT_CHUNK.z; z++) {
            removeTicket(new ChunkPos(PORT_CHUNK.x, z));
        }
        moveTo(Phase.UNLOAD, now);
    }

    private boolean isValidWithPort(AcceleratorPortBE port) {
        var accelerator = controller.getMultiblock();
        return accelerator.validationResult == ValidationResult.VALID
                && controller.validationResult == ValidationResult.VALID
                && MultiblockPortCheck.isAttached(controller, port);
    }

    private TpsTestLoad.TickSample sample() {
        return load == null ? TpsTestLoad.sample(level, 0) : load.sample();
    }

    private void requireExpectedLoad() {
        var sample = sample();
        require(loadMode == LoadMode.NORMAL ? sample.isNormal() : sample.isSlow(),
                "Unexpected tick time under " + loadMode + ": " + sample);
    }

    private String diagnostic(int now) {
        var accelerator = controller.getMultiblock();
        return loadMode + " " + phase + " at tick " + now + " (phase ticks=" + (now - phaseStarted)
                + ", completed reloads=" + reloads + "), controller chunk=" + CONTROLLER_CHUNK
                + ", port chunk=" + PORT_CHUNK + ", port chunk loaded=" + portChunkLoaded()
                + ", previous port removed=" + previousPort.isRemoved()
                + ", controller ticks=" + controller.multiblockTicksCounter
                + ", formed=" + accelerator.isFormed() + ", validation=" + accelerator.validationResult + " at "
                + accelerator.errorBlockPos + ", controller validation=" + controller.validationResult + " at "
                + controller.errorBlockPos + ", " + sample();
    }

    private boolean portChunkLoaded() {
        return level.getChunkSource().getChunkNow(PORT_CHUNK.x, PORT_CHUNK.z) != null;
    }

    private void processPortUnload(AcceleratorPortBE port) {
        if (load != null && !portChunkLoaded() && !port.isRemoved()) {
            ChunkReloadChecks.processPendingUnloads(level);
        }
    }

    private AcceleratorPortBE portInLoadedChunk() {
        var chunk = level.getChunkSource().getChunkNow(PORT_CHUNK.x, PORT_CHUNK.z);
        return chunk != null && chunk.getBlockEntity(PORT_POS) instanceof AcceleratorPortBE port ? port : null;
    }

    private void addTicket(ChunkPos chunk) {
        level.getChunkSource().addRegionTicket(FIXTURE_TICKET, chunk, 0, chunk);
    }

    private void removeTicket(ChunkPos chunk) {
        level.getChunkSource().removeRegionTicket(FIXTURE_TICKET, chunk, 0, chunk);
    }

    private void moveTo(Phase next, int now) {
        LOGGER.info("Accelerator reload {}: {} -> {} at tick {} ({} ticks), {}",
                loadMode, phase, next, now, now - phaseStarted, sample());
        phase = next;
        phaseStarted = now;
    }

    private static void require(boolean condition, String reason) {
        if (!condition) {
            throw new AssertionError(reason);
        }
    }

    private static void finish(MinecraftServer server, String outcome) {
        LOGGER.info("Accelerator port chunk reload: {}", outcome);
        try {
            Files.writeString(test.result, outcome + System.lineSeparator());
        } catch (IOException failure) {
            LOGGER.error("Could not write smoke test result", failure);
        } finally {
            test = null;
            server.halt(false);
        }
    }
}
