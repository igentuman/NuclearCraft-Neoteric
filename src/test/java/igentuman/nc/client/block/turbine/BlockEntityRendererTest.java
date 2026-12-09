package igentuman.nc.client.block.turbine;

import com.mojang.blaze3d.vertex.PoseStack;
import igentuman.nc.block.kugelblitz.entity.BlackHoleBE;
import igentuman.nc.block.turbine.TurbineRotorBlock;
import igentuman.nc.block.turbine.entity.TurbineRotorBE;
import igentuman.nc.client.block.kugelblitz.EXPLRenderer;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.network.NetworkHooks;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static com.mojang.math.Axis.XP;
import static com.mojang.math.Axis.YP;
import static net.minecraft.world.level.block.DirectionalBlock.FACING;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BlockEntityRendererTest {
    private BlockEntityRendererProvider.Context context;
    private BlockRenderDispatcher dispatcher;
    private ModelBlockRenderer models;
    private MultiBufferSource buffer;
    private BakedModel model;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        try (MockedStatic<NetworkHooks> networkHooks = mockStatic(NetworkHooks.class)) {
            Bootstrap.bootStrap();
        }
    }

    @BeforeEach
    void setup() {
        context = mock(BlockEntityRendererProvider.Context.class);
        dispatcher = mock(BlockRenderDispatcher.class);
        models = mock(ModelBlockRenderer.class);
        buffer = mock(MultiBufferSource.class);
        model = mock(BakedModel.class);
        when(context.getBlockRenderDispatcher()).thenReturn(dispatcher);
        when(dispatcher.getModelRenderer()).thenReturn(models);
        when(dispatcher.getBlockModel(any())).thenReturn(model);
    }

    @Test
    void explKeepsBakedOrientationAndCallerPose() {
        for (Direction facing : Direction.values()) {
            setup();
            assertExplPose(facing);
        }
    }

    private void assertExplPose(Direction facing) {
        BlockEntity be = mock(BlockEntity.class);
        BlockState state = mock(BlockState.class);
        when(be.getBlockState()).thenReturn(state);
        when(be.getModelData()).thenReturn(ModelData.EMPTY);
        when(state.getValue(FACING)).thenReturn(facing);
        EXPLRenderer renderer = new EXPLRenderer(context);
        PoseStack pose = new PoseStack();
        pose.translate(17, -8, 3);
        pose.mulPose(YP.rotationDegrees(25));
        Matrix4f original = new Matrix4f(pose.last().pose());
        Matrix3f normal = new Matrix3f(pose.last().normal());
        doAnswer(invocation -> {
            PoseStack.Pose rendered = invocation.getArgument(0);
            Matrix4f local = new Matrix4f(original).invert().mul(rendered.pose());
            Matrix4f baked = bakedRotation(facing);
            Vector3f base = baked.transformPosition(new Vector3f(0.5f, 0, 0.5f));
            Vector3f tip = baked.transformPosition(new Vector3f(0.5f, 2, 0.5f));
            local.transformPosition(base);
            local.transformPosition(tip);
            assertVector(new Vector3f(0.5f - facing.getStepX() * 0.5f,
                    0.5f - facing.getStepY() * 0.5f, 0.5f - facing.getStepZ() * 0.5f), base);
            assertVector(new Vector3f(base).add(facing.getStepX() * 4,
                    facing.getStepY() * 4, facing.getStepZ() * 4), tip);
            return null;
        }).when(models).renderModel(any(), any(), same(state), same(model), anyFloat(), anyFloat(), anyFloat(),
                anyInt(), anyInt(), same(ModelData.EMPTY), isNull());

        renderer.render(be, 0, pose, buffer, 0, 0);

        assertEquals(original, pose.last().pose());
        assertEquals(normal, pose.last().normal());
        assertTrue(pose.clear());
        assertTrue(renderer.shouldRenderOffScreen(be));
        verify(models).renderModel(any(), any(), same(state), same(model), anyFloat(), anyFloat(), anyFloat(),
                anyInt(), anyInt(), same(ModelData.EMPTY), isNull());
    }

    @Test
    void explRestoresPoseWhenModelRenderingFails() {
        BlockEntity be = mock(BlockEntity.class);
        BlockState state = mock(BlockState.class);
        when(be.getBlockState()).thenReturn(state);
        when(be.getModelData()).thenReturn(ModelData.EMPTY);
        when(state.getValue(FACING)).thenReturn(Direction.NORTH);
        doThrow(new IllegalStateException("broken model")).when(models).renderModel(any(), any(), any(), any(),
                anyFloat(), anyFloat(), anyFloat(), anyInt(), anyInt(), any(), any());
        PoseStack pose = new PoseStack();
        Matrix4f original = new Matrix4f(pose.last().pose());

        assertThrows(IllegalStateException.class, () -> new EXPLRenderer(context).render(be, 0, pose, buffer, 0, 0));

        assertEquals(original, pose.last().pose());
        assertTrue(pose.clear());
    }

    @Test
    void turbineBoundsIncludeRotatingBladeTips() {
        for (Direction facing : Direction.values()) {
            assertTurbineBounds(facing);
        }
    }

    private void assertTurbineBounds(Direction facing) {
        TurbineRotorBE rotor = mock(TurbineRotorBE.class);
        BlockState state = mock(BlockState.class);
        when(rotor.getBlockState()).thenReturn(state);
        when(rotor.getBlockPos()).thenReturn(new BlockPos(100, 50, -200));
        when(state.getValue(TurbineRotorBlock.FACING)).thenReturn(facing);
        when(rotor.getRenderBoundingBox()).thenCallRealMethod();
        AABB bounds = rotor.getRenderBoundingBox();
        for (int axis = 0; axis < 3; axis++) {
            if (axis == facing.getAxis().ordinal()) continue;
            Vector3f offset = new Vector3f().setComponent(axis, 31.5f);
            assertTrue(bounds.contains(100.5 + offset.x, 50.5 + offset.y, -199.5 + offset.z));
            assertTrue(bounds.contains(100.5 - offset.x, 50.5 - offset.y, -199.5 - offset.z));
        }
    }

    @Test
    void blackholeBoundsAreFiniteAndCoverBillboardCorners() {
        BlackHoleBE be = mock(BlackHoleBE.class);
        when(be.getBlockPos()).thenReturn(BlockPos.ZERO);
        when(be.getRenderBoundingBox()).thenCallRealMethod();
        AABB bounds = be.getRenderBoundingBox();
        double extent = BlackHoleBE.MAX_RENDER_SCALE * Math.sqrt(2);
        assertTrue(Double.isFinite(bounds.getSize()));
        assertTrue(bounds.contains(0.5 + extent, 0.5, 0.5));
        assertTrue(bounds.contains(0.5 - extent, 0.5, 0.5));
    }

    @Test
    void turbineRestoresCallerPoseForEveryAxisAndFormationState() {
        for (Direction facing : Direction.values()) {
            for (boolean formed : new boolean[]{false, true}) {
                setup();
                TurbineRotorBE rotor = mock(TurbineRotorBE.class);
                BlockState state = mock(BlockState.class);
                BlockState blade = mock(BlockState.class);
                when(rotor.getBlockState()).thenReturn(state);
                when(rotor.getModelData()).thenReturn(ModelData.EMPTY);
                when(state.setValue(TurbineRotorBlock.ACTIVE, true)).thenReturn(state);
                when(state.getValue(FACING)).thenReturn(facing);
                when(blade.setValue(eq(FACING), any())).thenReturn(blade);
                when(rotor.isFormed()).thenReturn(formed);
                when(rotor.getScaling()).thenReturn(0.8f);
                when(rotor.getAttachedBlades()).thenReturn(10);
                PoseStack pose = new PoseStack();
                pose.translate(20, -4, 8);
                pose.mulPose(XP.rotationDegrees(30));
                Matrix4f original = new Matrix4f(pose.last().pose());
                Matrix3f normal = new Matrix3f(pose.last().normal());
                TurbineRotorRenderer renderer = new TurbineRotorRenderer(dispatcher, blade);

                renderer.render(rotor, 0, pose, buffer, 0, 0);

                assertEquals(original, pose.last().pose());
                assertEquals(normal, pose.last().normal());
                assertTrue(pose.clear());
                assertTrue(renderer.shouldRenderOffScreen(rotor));
                verify(models, times(formed ? 2 : 0)).renderModel(any(), any(), same(blade), same(model),
                        anyFloat(), anyFloat(), anyFloat(), anyInt(), anyInt());
            }
        }
    }

    private static Matrix4f bakedRotation(Direction facing) {
        Matrix4f matrix = new Matrix4f().translate(0.5f, 0.5f, 0.5f);
        switch (facing) {
            case DOWN -> matrix.rotate(XP.rotationDegrees(-180));
            case NORTH -> matrix.rotate(XP.rotationDegrees(-90));
            case SOUTH -> matrix.rotate(YP.rotationDegrees(-180)).rotate(XP.rotationDegrees(-90));
            case WEST -> matrix.rotate(YP.rotationDegrees(-270)).rotate(XP.rotationDegrees(-90));
            case EAST -> matrix.rotate(YP.rotationDegrees(-90)).rotate(XP.rotationDegrees(-90));
        }
        return matrix.translate(-0.5f, -0.5f, -0.5f);
    }

    private static void assertVector(Vector3f expected, Vector3f actual) {
        assertTrue(expected.equals(actual, 0.00001f), () -> expected + " != " + actual);
    }
}
