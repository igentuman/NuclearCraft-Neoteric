package igentuman.nc.multiblock;

import igentuman.api.nc.multiblock.MultiblockController;
import igentuman.nc.NuclearCraft;
import igentuman.nc.block.entity.MultiblockControllerBE;
import igentuman.nc.block.fission.entity.FissionPortBE;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.network.NetworkHooks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.MockedStatic;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FissionPortValidationSmokeTest {
    private static final BlockPos CONTROLLER_POS = new BlockPos(2, 64, 14);
    private static final BlockPos PORT_POS = CONTROLLER_POS.south(2);
    private static final ResourceKey<Level> TEST_DIMENSION =
            ResourceKey.create(Registries.DIMENSION, new ResourceLocation("nuclearcraft", "validation_test"));

    private final ServerLevel level = mock(ServerLevel.class);
    private final ServerChunkCache chunks = mock(ServerChunkCache.class);
    private final MinecraftServer server = mock(MinecraftServer.class);
    private MultiblockController controller;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        try (MockedStatic<NetworkHooks> networkHooks = mockStatic(NetworkHooks.class)) {
            Bootstrap.bootStrap();
        }
    }

    @BeforeEach
    void setUp() {
        when(level.getChunkSource()).thenReturn(chunks);
        LevelChunk controllerChunk = mock(LevelChunk.class);
        when(chunks.getChunk(0, 0, true)).thenReturn(controllerChunk);
        when(level.getServer()).thenReturn(server);
        when(server.isSameThread()).thenReturn(true);
        MultiblockControllerBE controllerBE = mock(MultiblockControllerBE.class);
        when(controllerBE.getBlockPos()).thenReturn(CONTROLLER_POS);
        controller = mock(MultiblockController.class);
        when(controller.controllerBE()).thenReturn(controllerBE);
    }

    @AfterEach
    void removeHandler() {
        MultiblockHandler.instances.remove(TEST_DIMENSION);
    }

    @Test
    void missingPortRetriesAndUsesTheReplacementChunk() {
        LevelChunk unloadedChunk = mock(LevelChunk.class);
        LevelChunk loadedChunk = mock(LevelChunk.class);
        FissionPortBE port = mock(FissionPortBE.class);
        when(chunks.getChunk(0, 1, true)).thenReturn(unloadedChunk);

        try (MockedStatic<NuclearCraft> nuclearCraft = mockStatic(NuclearCraft.class)) {
            TestReactor reactor = new TestReactor(controller);
            reactor.tick(level);

            assertFalse(reactor.isFormed());
            assertEquals(ValidationResult.INCOMPLETE, reactor.validationResult);
            assertEquals(PORT_POS, reactor.errorBlockPos);
            assertEquals(0, reactor.connectedPorts);
            assertTrue(reactor.getPorts().isEmpty());

            when(chunks.getChunk(0, 1, true)).thenReturn(loadedChunk);
            when(loadedChunk.getBlockEntity(PORT_POS)).thenReturn(port);
            reactor.tick(level);

            assertTrue(reactor.isFormed());
            assertEquals(1, reactor.connectedPorts);
            var firstPorts = reactor.getPorts();
            assertEquals(Set.of(port), firstPorts);
            verify(port).setMultiblock(reactor);

            FissionPortBE replacement = mock(FissionPortBE.class);
            when(loadedChunk.getBlockEntity(PORT_POS)).thenReturn(replacement);
            reactor.wipeCache();
            reactor.tick(level);

            assertTrue(reactor.isFormed());
            assertEquals(Set.of(replacement), reactor.getPorts());
            assertEquals(Set.of(port), firstPorts);
            verify(replacement).setMultiblock(reactor);
        }
    }

    @Test
    void permanentlyMissingPortStopsRetryingUntilRepaired() {
        LevelChunk chunk = mock(LevelChunk.class);
        when(chunks.getChunk(0, 1, true)).thenReturn(chunk);

        try (MockedStatic<NuclearCraft> nuclearCraft = mockStatic(NuclearCraft.class)) {
            TestReactor reactor = new TestReactor(controller);
            for (int tick = 0; tick < 20; tick++) {
                reactor.tick(level);
            }

            assertFalse(reactor.isFormed());
            assertFalse(reactor.isMarkedForRemoval());
            assertEquals(ValidationResult.INCOMPLETE, reactor.validationResult);
            assertEquals(4, controller.controllerBE().validationsCounter);

            reactor.onBlockChange(PORT_POS);
            reactor.tick(level);
            assertEquals(4, controller.controllerBE().validationsCounter);

            FissionPortBE port = mock(FissionPortBE.class);
            when(chunk.getBlockEntity(PORT_POS)).thenReturn(port);
            reactor.onBlockChange(PORT_POS);
            reactor.tick(level);

            assertTrue(reactor.isFormed());
            assertEquals(5, controller.controllerBE().validationsCounter);
            assertEquals(Set.of(port), reactor.getPorts());
        }
    }

    @Test
    void validationCanRestartAfterChunkAccessThrows() {
        LevelChunk chunk = mock(LevelChunk.class);
        FissionPortBE port = mock(FissionPortBE.class);
        when(chunks.getChunk(0, 1, true)).thenThrow(new IllegalStateException("Chunk access failed"))
                .thenReturn(chunk);
        when(chunk.getBlockEntity(PORT_POS)).thenReturn(port);

        try (MockedStatic<NuclearCraft> nuclearCraft = mockStatic(NuclearCraft.class)) {
            TestReactor reactor = new TestReactor(controller);
            assertThrows(IllegalStateException.class, () -> reactor.tick(level));
            assertFalse(reactor.isValidating());

            when(level.getGameTime()).thenReturn(99L);
            reactor.tick(level);
            assertFalse(reactor.isFormed());

            when(level.getGameTime()).thenReturn(100L);
            reactor.tick(level);

            assertTrue(reactor.isFormed());
            assertEquals(Set.of(port), reactor.getPorts());
        }
    }

    @Test
    void repeatedValidationExceptionDoesNotKeepRetrying() {
        when(chunks.getChunk(0, 1, true)).thenThrow(new IllegalStateException("Chunk access failed"));

        try (MockedStatic<NuclearCraft> nuclearCraft = mockStatic(NuclearCraft.class)) {
            TestReactor reactor = new TestReactor(controller);
            assertThrows(IllegalStateException.class, () -> reactor.tick(level));
            when(level.getGameTime()).thenReturn(100L);
            assertThrows(IllegalStateException.class, () -> reactor.tick(level));

            when(level.getGameTime()).thenReturn(1000L);
            reactor.tick(level);
            verify(chunks, times(2)).getChunk(0, 1, true);
        }
    }

    @Test
    void usedChunkLoadRevalidatesAndAttachesReplacementPort() {
        LevelChunk initialChunk = mock(LevelChunk.class);
        LevelChunk reloadedChunk = mock(LevelChunk.class);
        FissionPortBE initialPort = mock(FissionPortBE.class);
        FissionPortBE replacement = mock(FissionPortBE.class);
        when(chunks.getChunk(0, 1, true)).thenReturn(initialChunk, reloadedChunk);
        when(initialChunk.getBlockEntity(PORT_POS)).thenReturn(initialPort);
        when(reloadedChunk.getBlockEntity(PORT_POS)).thenReturn(replacement);
        when(server.isSameThread()).thenReturn(false);
        when(server.submit(ArgumentMatchers.<Supplier<ChunkAccess>>any())).thenAnswer(invocation ->
                CompletableFuture.completedFuture(invocation.<Supplier<ChunkAccess>>getArgument(0).get()));

        try (MockedStatic<NuclearCraft> nuclearCraft = mockStatic(NuclearCraft.class)) {
            TestReactor reactor = new TestReactor(controller);
            MultiblockHandler handler = MultiblockHandler.get(TEST_DIMENSION);
            handler.addMultiblock(reactor);
            handler.tick(level, reactor);
            assertEquals(Set.of(initialPort), reactor.getPorts());

            handler.onChunkLoaded(ChunkPos.asLong(1, 0));
            handler.tick(level, reactor);
            assertEquals(1, controller.controllerBE().validationsCounter);

            when(initialPort.isRemoved()).thenReturn(true);
            handler.onChunkLoaded(ChunkPos.asLong(0, 1));
            handler.tick(level, reactor);
            handler.tick(level, reactor);
            assertTrue(reactor.isFormed());
            assertEquals(Set.of(replacement), reactor.getPorts());
            assertEquals(2, controller.controllerBE().validationsCounter);
            verify(replacement).setMultiblock(reactor);
            verify(chunks, times(2)).addRegionTicket(any(), eq(new ChunkPos(0, 1)), eq(0), eq(new ChunkPos(0, 1)));
        }
    }

    @Test
    void changesQueuedDuringDispatchSurviveTheDrain() {
        MultiblockHandler handler = MultiblockHandler.get(TEST_DIMENSION);
        try (MockedStatic<NuclearCraft> nuclearCraft = mockStatic(NuclearCraft.class)) {
            TestReactor reactor = spy(new TestReactor(controller));
            handler.addMultiblock(reactor);
            doAnswer(invocation -> {
                handler.trackBlockChange(PORT_POS);
                return null;
            }).when(reactor).onBlockChange(PORT_POS);

            handler.trackBlockChange(PORT_POS);
            handler.trackAllChanges();
            verify(reactor).onBlockChange(PORT_POS);
            assertEquals(Set.of(PORT_POS.asLong()), handler.changedBlocks);

            doCallRealMethod().when(reactor).onBlockChange(PORT_POS);
            handler.trackAllChanges();
            verify(reactor, times(2)).onBlockChange(PORT_POS);
            assertTrue(handler.changedBlocks.isEmpty());
        }
    }

    @Test
    void obsoleteInstanceCannotRemoveOrDisplaceItsReplacement() {
        MultiblockHandler handler = MultiblockHandler.get(TEST_DIMENSION);
        try (MockedStatic<NuclearCraft> nuclearCraft = mockStatic(NuclearCraft.class)) {
            TestReactor obsolete = spy(new TestReactor(controller));
            TestReactor replacement = spy(new TestReactor(controller));
            doNothing().when(obsolete).tick(level);
            handler.addMultiblock(replacement);

            handler.removeMultiblock(obsolete);
            handler.tick(level, obsolete);
            handler.trackBlockChange(PORT_POS);
            handler.trackAllChanges();

            verify(obsolete, never()).tick(level);
            verify(replacement).onBlockChange(PORT_POS);
        }
    }

    private static class TestReactor extends AbstractMultiblock {
        TestReactor(MultiblockController controller) {
            super(new HashSet<>(Set.of(Blocks.STONE, Blocks.IRON_BLOCK)), new HashSet<>(), controller);
            id = "test_fission_reactor";
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            if (PORT_POS.equals(pos)) {
                return Blocks.IRON_BLOCK.defaultBlockState();
            }
            if (Math.abs(pos.getX() - CONTROLLER_POS.getX()) <= 1
                    && Math.abs(pos.getY() - CONTROLLER_POS.getY()) <= 1
                    && pos.getZ() >= CONTROLLER_POS.getZ() && pos.getZ() <= PORT_POS.getZ()
                    && !pos.equals(CONTROLLER_POS.south())) {
                return Blocks.STONE.defaultBlockState();
            }
            return Blocks.AIR.defaultBlockState();
        }

        @Override
        public boolean isPort(BlockState state) {
            return state.is(Blocks.IRON_BLOCK);
        }

        @Override
        protected BlockState getBlockStateFromChunk(BlockPos pos) {
            return getBlockState(pos);
        }

        @Override
        public void cacheBlockStates(AABB excludeArea) {
        }

        @Override
        protected Direction getControllerDirection() {
            return Direction.NORTH;
        }

        @Override
        public void clearStats() {
        }
    }
}
