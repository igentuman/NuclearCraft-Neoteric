package igentuman.nc.compat.ponder;

import net.createmod.ponder.api.client.PonderIndex;

/** Client integration with Ponder. */
public class PonderUtil {

    public static void registerRendererEarly() {
        // NeoForge gathers GUI renderers before Ponder's FMLClientSetupEvent listener runs.
        // Ponder's later registration replaces the same entry in Catnip's renderer map.
        // The 26.1.2 build of Ponder creates its renderer from MultiBufferSource, which 26.2 removed,
        // so this cannot compile against it. Restore with a 26.2 build of Ponder:
        // ModClientHooksHelper.INSTANCE.registerPictureInPictureRenderer(
        //         PonderSceneRenderState.class, PonderSceneRenderer::new);
    }

    public static void initPlugin() {
        PonderIndex.addPlugin(new NCPonderPlugin());
    }
}
