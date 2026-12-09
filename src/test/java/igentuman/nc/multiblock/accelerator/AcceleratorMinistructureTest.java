package igentuman.nc.multiblock.accelerator;

import com.electronwill.nightconfig.core.CommentedConfig;
import igentuman.api.nc.multiblock.MultiblockController;
import igentuman.nc.block.ElectromagnetBlock;
import igentuman.nc.block.RFAmplifierBlock;
import igentuman.nc.block.entity.MultiblockControllerBE;
import igentuman.nc.content.Electromagnets;
import igentuman.nc.handler.config.CommonConfig;
import igentuman.nc.multiblock.ValidationResult;
import igentuman.nc.util.BlockPosInstance;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.network.NetworkHooks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AcceleratorMinistructureTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        try (MockedStatic<NetworkHooks> networkHooks = mockStatic(NetworkHooks.class)) {
            Bootstrap.bootStrap();
        }
        CommonConfig.spec.setConfig(CommentedConfig.inMemory());
    }

    @Test
    void rfRingGeneratesHeatOnceWhileRetainingBlockPowerAndVoltage() {
        TestAccelerator accelerator = new TestAccelerator();
        RFAmplifierBlock amplifier = amplifier(200);
        when(amplifier.getPower()).thenReturn(50);
        when(amplifier.getAmplification()).thenReturn(1000);
        accelerator.fill(1, amplifier, 0, 1, 2, 3, 4, 5, 6, 7);

        assertTrue(accelerator.indexSlice(1));
        assertEquals(200, accelerator.getHeatRate());
        assertEquals(400, accelerator.energyRequired);
        assertEquals(1000, accelerator.acceleratingVoltage);
        assertEquals(8, accelerator.getAmplifiers().size());
    }

    @Test
    void dipolesGenerateHeatOnceInBothOrientations() {
        for (int first : new int[]{0, 2}) {
            TestAccelerator accelerator = new TestAccelerator();
            accelerator.fill(1, magnet(200), first, first + 1);

            assertTrue(accelerator.indexSlice(1));
            assertEquals(200, accelerator.getHeatRate());
            assertEquals(1, accelerator.dipolesCount);
            assertEquals(2, accelerator.getElectromagnets().size());
        }
    }

    @Test
    void quadrupoleGeneratesHeatOnce() {
        TestAccelerator accelerator = new TestAccelerator();
        accelerator.fill(1, magnet(200), 0, 1, 2, 3);

        assertTrue(accelerator.indexSlice(1));
        assertEquals(200, accelerator.getHeatRate());
        assertEquals(1, accelerator.quadrupolesCount);
        assertEquals(4, accelerator.getElectromagnets().size());
    }

    @Test
    void rfRingRejectsMixedTiers() {
        TestAccelerator accelerator = new TestAccelerator();
        accelerator.fill(1, amplifier(200), 0, 1, 2, 3, 4, 5, 6);
        accelerator.fill(1, amplifier(400), 7);

        assertFalse(accelerator.indexSlice(1));
        assertEquals(ValidationResult.WRONG_INNER, accelerator.validationResult);
        assertEquals(accelerator.position(1, 7), accelerator.errorBlockPos);
    }

    @Test
    void dipolesRejectMixedTiersInBothOrientations() {
        for (int first : new int[]{0, 2}) {
            TestAccelerator accelerator = new TestAccelerator();
            accelerator.fill(1, magnet(200), first);
            accelerator.fill(1, magnet(400), first + 1);

            assertFalse(accelerator.indexSlice(1));
            assertEquals(ValidationResult.WRONG_INNER, accelerator.validationResult);
            assertEquals(accelerator.position(1, first + 1), accelerator.errorBlockPos);
        }
    }

    @Test
    void quadrupoleRejectsDifferentTiersBetweenMatchingPairs() {
        TestAccelerator accelerator = new TestAccelerator();
        accelerator.fill(1, magnet(200), 0, 1);
        accelerator.fill(1, magnet(400), 2, 3);

        assertFalse(accelerator.indexSlice(1));
        assertEquals(ValidationResult.WRONG_INNER, accelerator.validationResult);
        assertEquals(accelerator.position(1, 2), accelerator.errorBlockPos);
    }

    @Test
    void separateMinistructuresCanUseDifferentTiersAndAddTheirHeat() {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            TestAccelerator accelerator = new TestAccelerator(direction);
            accelerator.fill(1, amplifier(200), 0, 1, 2, 3, 4, 5, 6, 7);
            accelerator.fill(2, amplifier(400), 0, 1, 2, 3, 4, 5, 6, 7);
            accelerator.fill(3, magnet(300), 0, 1);
            accelerator.fill(4, magnet(600), 0, 1, 2, 3);

            for (int slice = 1; slice <= 4; slice++) {
                assertTrue(accelerator.indexSlice(slice));
            }
            assertEquals(1500, accelerator.getHeatRate());
        }
    }

    @Test
    void magnetVariantsOfTheSameTierCanBeCombined() {
        TestAccelerator accelerator = new TestAccelerator();
        ElectromagnetBlock magnet = magnet(200);
        ElectromagnetBlock variant = magnet(200);
        Electromagnets.MagnetPrefab tier = magnet.prefab();
        when(variant.prefab()).thenReturn(tier);
        accelerator.fill(1, magnet, 0, 1);
        accelerator.fill(1, variant, 2, 3);

        assertTrue(accelerator.indexSlice(1));
        assertEquals(200, accelerator.getHeatRate());
    }

    @Test
    void incompleteRfRingIsRejected() {
        TestAccelerator accelerator = new TestAccelerator();
        accelerator.fill(1, amplifier(200), 1, 2, 3, 4, 5, 6, 7);

        assertFalse(accelerator.indexSlice(1));
        assertEquals(ValidationResult.WRONG_INNER, accelerator.validationResult);
        assertEquals(0, accelerator.getHeatRate());
    }

    private static RFAmplifierBlock amplifier(int heat) {
        RFAmplifierBlock block = mock(RFAmplifierBlock.class);
        when(block.getHeatRate()).thenReturn(heat);
        return block;
    }

    private static ElectromagnetBlock magnet(int heat) {
        ElectromagnetBlock block = mock(ElectromagnetBlock.class);
        when(block.prefab()).thenReturn(mock(Electromagnets.MagnetPrefab.class));
        when(block.getHeatRate()).thenReturn(heat);
        return block;
    }

    private static MultiblockController testController() {
        MultiblockController controller = mock(MultiblockController.class);
        MultiblockControllerBE controllerBE = mock(MultiblockControllerBE.class);
        when(controllerBE.getBlockPos()).thenReturn(BlockPos.ZERO);
        when(controller.controllerBE()).thenReturn(controllerBE);
        return controller;
    }

    private static class TestAccelerator extends AbstractAcceleratorMultiblock {
        private final Map<BlockPos, BlockState> states = new HashMap<>();
        private final BlockState emptyState = mock(BlockState.class);

        TestAccelerator() {
            this(Direction.SOUTH);
        }

        TestAccelerator(Direction direction) {
            super(new HashSet<>(), new HashSet<>(), testController());
            initialPos = new BlockPosInstance(BlockPos.ZERO);
            multiblockDirection = direction;
        }

        void fill(int slice, Block block, int... indices) {
            BlockState state = mock(BlockState.class);
            when(state.getBlock()).thenReturn(block);
            for (int index : indices) {
                states.put(position(slice, index), state);
            }
        }

        BlockPos position(int slice, int index) {
            return new BlockPos(getSidePos(xCoords[index]).above(yCoords[index]).relative(multiblockDirection, slice));
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return states.getOrDefault(pos, emptyState);
        }

        @Override
        public boolean isValidForInner(BlockState state) {
            return true;
        }
    }
}
