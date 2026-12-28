package igentuman.nc.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.submit.RenderPhaseKeys;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DelayedRenderHandler {

    private static final Minecraft MC = Minecraft.getInstance();

    private static final Map<RenderType, List<LazyRender>> TRANSPARENT_RENDERERS = new HashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.register(DelayedRenderHandler.class);
    }

    public static void addTransparentRenderer(RenderType renderType, LazyRender render) {
        TRANSPARENT_RENDERERS.computeIfAbsent(renderType, r -> new ArrayList<>()).add(render);
    }

    /**
     * Submits geometry that blends over translucent terrain. Vanilla batches a phase by render type
     * without keeping submission order, so geometry that must be layered needs distinct orders.
     * Negative orders draw before the translucent particles, which use order 0.
     */
    public static void submitAfterTerrain(SubmitNodeCollector collector, int order, PoseStack poseStack,
                                          RenderType renderType, SubmitNodeCollector.CustomGeometryRenderer renderer) {
        collector.order(order).submitSpecial(RenderPhaseKeys.AFTER_TERRAIN,
                new CustomFeatureRenderer.Submit(poseStack.last().copy(), renderType, renderer));
    }

    // Fired once entities and block entities have been submitted, so every render of this frame is queued.
    @SubscribeEvent
    public static void onSubmitGeometry(SubmitCustomGeometryEvent event) {
        if (TRANSPARENT_RENDERERS.isEmpty()) return;

        float partialTick = MC.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        int renderTick = Math.floorMod(event.getLevelRenderState().gameTime, Integer.MAX_VALUE);
        Camera camera = MC.gameRenderer.mainCamera();
        Vec3 camPos = event.getLevelRenderState().cameraRenderState.pos;

        // Draw farthest groups first so translucency blends in the right order.
        List<RenderGroup> groups = TRANSPARENT_RENDERERS.entrySet().stream()
                .map(entry -> new RenderGroup(entry.getKey(), entry.getValue(), closestDistanceSqr(entry.getValue(), camPos, partialTick)))
                .sorted(Comparator.comparingDouble(group -> -group.closestSqr))
                .toList();
        TRANSPARENT_RENDERERS.clear();

        for (int i = 0; i < groups.size(); i++) {
            RenderGroup group = groups.get(i);
            submitAfterTerrain(event.getSubmitNodeCollector(), i - groups.size(), event.getPoseStack(), group.renderType,
                    (pose, buffer) -> {
                        PoseStack poseStack = new PoseStack();
                        poseStack.last().set(pose);
                        // Translate by the inverse camera position to get back to world origin (0,0,0).
                        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);
                        for (LazyRender render : group.renders) {
                            render.render(camera, buffer, poseStack, renderTick, partialTick);
                        }
                    });
        }
    }

    private static double closestDistanceSqr(List<LazyRender> renders, Vec3 camPos, float partialTick) {
        double closest = Double.MAX_VALUE;
        for (LazyRender render : renders) {
            Vec3 pos = render.getCenterPos(partialTick);
            if (pos != null) {
                closest = Math.min(closest, camPos.distanceToSqr(pos));
            }
        }
        return closest;
    }

    private record RenderGroup(RenderType renderType, List<LazyRender> renders, double closestSqr) {
    }

    @FunctionalInterface
    public interface LazyRender {

        void render(Camera camera, VertexConsumer buffer, PoseStack poseStack, int renderTick, float partialTick);

        /** Optional world-space center, used to depth-sort groups. */
        @Nullable
        default Vec3 getCenterPos(float partialTick) {
            return null;
        }
    }
}
