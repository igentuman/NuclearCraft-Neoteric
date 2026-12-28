package igentuman.nc.client.multiblock;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import igentuman.nc.NuclearCraft;
import igentuman.nc.block_entity.MultiblockControllerBE;
import igentuman.nc.client.renderer.ModRenderType;
import igentuman.nc.multiblock.MultiblockFailure;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = NuclearCraft.MODID, value = Dist.CLIENT)
public final class MultiblockErrorOverlay {
    private static final Set<MultiblockControllerBE> CONTROLLERS = Collections.newSetFromMap(new WeakHashMap<>());

    public static void track(MultiblockControllerBE controller) {
        CONTROLLERS.add(controller);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || CONTROLLERS.isEmpty()) return;
        Minecraft minecraft = Minecraft.getInstance();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        RenderType type = ModRenderType.MULTIBLOCK_ERROR;
        VertexConsumer lines = null;
        var iterator = CONTROLLERS.iterator();
        while (iterator.hasNext()) {
            MultiblockControllerBE controller = iterator.next();
            MultiblockFailure failure = controller.validationFailure();
            if (controller.isRemoved() || controller.getLevel() != minecraft.level
                    || failure == null || failure.position() == null) {
                iterator.remove();
                continue;
            }
            if (!failure.position().closerToCenterThan(camera, 64)) continue;
            if (lines == null) lines = buffers.getBuffer(type);
            AABB box = new AABB(failure.position()).inflate(0.01).move(-camera.x, -camera.y, -camera.z);
            LevelRenderer.renderLineBox(event.getPoseStack(), lines, box, 1F, 0.1F, 0.1F, 1F);
        }
        if (lines == null) return;
        // The offending block can be inside an opaque casing.
        RenderSystem.disableDepthTest();
        try {
            buffers.endBatch(type);
        } finally {
            RenderSystem.enableDepthTest();
        }
    }
}
