package igentuman.nc.handler.sided;

import igentuman.nc.block.entity.NuclearCraftBE;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.network.NetworkHooks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static igentuman.nc.handler.sided.SlotModePair.SlotMode.DISABLED;
import static igentuman.nc.handler.sided.SlotModePair.SlotMode.PULL;
import static igentuman.nc.handler.sided.SlotModePair.SlotMode.PUSH;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SidedContentHandlerTest {
    @BeforeAll
    static void bootstrap() {
        try (MockedStatic<CapabilityManager> capabilities = mockStatic(CapabilityManager.class)) {
            capabilities.when(() -> CapabilityManager.get(any()))
                    .thenAnswer(call -> mock(Capability.class));
            assertNotNull(ForgeCapabilities.ITEM_HANDLER);
        }
        SharedConstants.tryDetectVersion();
        try (MockedStatic<NetworkHooks> networkHooks = mockStatic(NetworkHooks.class)) {
            Bootstrap.bootStrap();
        }
    }

    @Test
    void itemPushStillTransfersAfterReloadWithFluidInput() {
        SidedContentHandler original = new SidedContentHandler(0, 1, 1, 0);
        original.itemHandler.toggleMode(0, 0);
        original.itemHandler.setStackInSlot(0, new ItemStack(Items.STONE, 8));
        SidedContentHandler restored = reload(original);

        assertEquals(PUSH, restored.itemHandler.getMode(0, 0));
        assertTrue(restored.hasPush);

        NuclearCraftBE tile = mock(NuclearCraftBE.class);
        Level level = mock(Level.class);
        BlockEntity neighbor = mock(BlockEntity.class);
        ItemStackHandler destination = new ItemStackHandler(1);
        when(tile.getLevel()).thenReturn(level);
        when(tile.getBlockPos()).thenReturn(BlockPos.ZERO);
        when(tile.getBlockState()).thenReturn(Blocks.STONE.defaultBlockState());
        when(level.getExistingBlockEntity(BlockPos.ZERO.north())).thenReturn(neighbor);
        when(level.getBlockEntity(BlockPos.ZERO.north())).thenReturn(neighbor);
        when(neighbor.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.SOUTH))
                .thenReturn(LazyOptional.of(() -> destination));
        when(neighbor.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.SOUTH))
                .thenReturn(LazyOptional.empty());
        restored.setBlockEntity(tile);

        assertTrue(restored.push(Direction.NORTH));
        assertEquals(8, destination.getStackInSlot(0).getCount());
        assertTrue(restored.itemHandler.getStackInSlot(0).isEmpty());
    }

    @Test
    void itemPullSurvivesReloadWithPassiveFluidSlots() {
        SidedContentHandler original = new SidedContentHandler(1, 0, 1, 0);
        original.itemHandler.toggleMode(0, 0);

        SidedContentHandler restored = reload(original);

        assertEquals(PULL, restored.itemHandler.getMode(0, 0));
        assertTrue(restored.hasPull);
        assertFalse(restored.hasPush);
    }

    @Test
    void fluidModeChangesPreserveItemTransfers() {
        SidedContentHandler content = new SidedContentHandler(1, 1, 1, 0);
        content.itemHandler.toggleMode(0, 0);
        content.itemHandler.toggleMode(1, 0);

        for (int i = 0; i < 3; i++) {
            content.fluidHandler.toggleMode(0, 0);
            assertTrue(content.hasPush);
            assertTrue(content.hasPull);
        }
    }

    @Test
    void itemModeChangesPreserveFluidTransfers() {
        SidedContentHandler content = new SidedContentHandler(1, 0, 1, 1);
        content.fluidHandler.toggleMode(0, 0);
        content.fluidHandler.toggleMode(1, 0);

        for (int i = 0; i < 3; i++) {
            content.itemHandler.toggleMode(0, 0);
            assertTrue(content.hasPush);
            assertTrue(content.hasPull);
        }
    }

    @Test
    void globalModesRefreshTransfersAndClearFlagsWhenLastModeIsDisabled() {
        SidedContentHandler content = new SidedContentHandler(1, 1, 1, 1);
        content.itemHandler.setGlobalMode(0, PULL);
        content.itemHandler.setGlobalMode(1, PUSH);
        content.fluidHandler.setGlobalMode(0, PULL);
        content.fluidHandler.setGlobalMode(1, PUSH);
        assertTrue(content.hasPush);
        assertTrue(content.hasPull);

        content.fluidHandler.setGlobalMode(0, DISABLED);
        content.fluidHandler.setGlobalMode(1, DISABLED);
        assertTrue(content.hasPush);
        assertTrue(content.hasPull);

        content.itemHandler.setGlobalMode(0, DISABLED);
        content.itemHandler.setGlobalMode(1, DISABLED);
        assertFalse(content.hasPush);
        assertFalse(content.hasPull);
    }

    @Test
    void singleHandlerTransfersSurviveReload() {
        SidedContentHandler items = new SidedContentHandler(1, 1, 0, 0);
        items.itemHandler.toggleMode(0, 0);
        items.itemHandler.toggleMode(1, 0);
        SidedContentHandler restoredItems = reload(items);
        assertTrue(restoredItems.hasPush);
        assertTrue(restoredItems.hasPull);

        SidedContentHandler fluids = new SidedContentHandler(0, 0, 1, 1);
        fluids.fluidHandler.toggleMode(0, 0);
        fluids.fluidHandler.toggleMode(1, 0);
        SidedContentHandler restoredFluids = reload(fluids);
        assertTrue(restoredFluids.hasPush);
        assertTrue(restoredFluids.hasPull);
    }

    private static SidedContentHandler reload(SidedContentHandler original) {
        SidedContentHandler restored = new SidedContentHandler(original.inputItemSlots, original.outputItemSlots,
                original.inputFluidSlots, original.outputFluidSlots);
        original.saveSideMap();
        restored.deserializeNBT(original.serializeNBT());
        return restored;
    }
}
