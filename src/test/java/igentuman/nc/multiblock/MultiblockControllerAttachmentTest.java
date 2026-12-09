package igentuman.nc.multiblock;

import igentuman.api.nc.multiblock.MultiblockController;
import igentuman.nc.block.entity.MultiblockControllerBE;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.network.NetworkHooks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;

class MultiblockControllerAttachmentTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        try (MockedStatic<NetworkHooks> networkHooks = mockStatic(NetworkHooks.class)) {
            Bootstrap.bootStrap();
        }
    }

    @Test
    void validationCannotReplaceAnotherControllersMultiblock() {
        MultiblockControllerBE controller = controller();
        AbstractMultiblock own = multiblock(controller);
        AbstractMultiblock foreign = multiblock(controller());

        own.attachMultiblock(controller);
        foreign.attachMultiblock(controller);

        assertSame(own, controller.getMultiblock());
    }

    @Test
    void uninitializedControllerRejectsForeignMultiblock() {
        MultiblockControllerBE controller = controller();
        AbstractMultiblock foreign = multiblock(controller());

        foreign.attachMultiblock(controller);

        assertNull(controller.getMultiblock());
    }

    @Test
    void controllerCanDetachFromItsOwnMultiblock() {
        MultiblockControllerBE controller = controller();
        AbstractMultiblock own = multiblock(controller);
        own.attachMultiblock(controller);
        assertSame(own, controller.getMultiblock());

        controller.setMultiblock(null);

        assertNull(controller.getMultiblock());
    }

    private static MultiblockControllerBE controller() {
        MultiblockControllerBE controller = mock(MultiblockControllerBE.class);
        doCallRealMethod().when(controller).setMultiblock(any());
        doCallRealMethod().when(controller).getMultiblock();
        return controller;
    }

    private static AbstractMultiblock multiblock(MultiblockControllerBE controllerBE) {
        AbstractMultiblock multiblock = mock(AbstractMultiblock.class);
        MultiblockController controller = mock(MultiblockController.class);
        when(controller.controllerBE()).thenReturn(controllerBE);
        when(multiblock.controller()).thenReturn(controller);
        doCallRealMethod().when(multiblock).attachMultiblock(any(BlockEntity.class));
        return multiblock;
    }
}
