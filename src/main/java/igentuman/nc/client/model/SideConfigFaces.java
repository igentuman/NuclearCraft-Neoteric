package igentuman.nc.client.model;

import igentuman.nc.handler.SidedContentHandler.RelativeDirection;
import igentuman.nc.registration.ModEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static igentuman.nc.NuclearCraft.rl;

public final class SideConfigFaces {

    private static final Identifier DEFAULT_MODEL = rl("side_config/default");
    private static final Map<Identifier, StandaloneModelKey<QuadCollection>> KEYS = new ConcurrentHashMap<>();
    private static volatile java.util.Set<Identifier> registered = java.util.Set.of();

    private SideConfigFaces() {}

    private static StandaloneModelKey<QuadCollection> key(Identifier modelId) {
        return KEYS.computeIfAbsent(modelId, id -> new StandaloneModelKey<>(id::toString));
    }

    public static void registerModels(ModelEvent.RegisterStandalone event) {
        java.util.Set<Identifier> ids = new java.util.HashSet<>();
        ids.add(DEFAULT_MODEL);
        Minecraft.getInstance().getResourceManager()
                .listResources("models/side_config", location -> location.getPath().endsWith(".json"))
                .keySet().forEach(location -> ids.add(
                        location.withPath(path -> path.substring("models/".length(), path.length() - ".json".length()))));
        for (Identifier id : ids) {
            event.register(key(id), SimpleUnbakedStandaloneModel.quadCollection(id));
        }
        registered = java.util.Set.copyOf(ids);
    }

    @Nullable
    public static TextureAtlasSprite getFace(@Nullable ModEntry entry, RelativeDirection relativeDirection) {
        ModelManager models = Minecraft.getInstance().getModelManager();
        Direction face = RelativeDirection.toAbsolute(relativeDirection, Direction.NORTH);
        if (entry != null && entry.block() != null) {
            Identifier override = entry.block().getId().withPrefix("side_config/");
            TextureAtlasSprite sprite = standaloneFace(models, override, face);
            if (sprite != null) return sprite;

            if (!entry.customModel() && entry.block().isBound()) {
                sprite = blockFace(models, entry.block().get().defaultBlockState(), face);
                if (sprite != null) return sprite;
            }
        }

        TextureAtlasSprite fallback = standaloneFace(models, DEFAULT_MODEL, face);
        if (fallback != null) return fallback;
        var missing = models.getBlockStateModelSet().missingModel();
        return missing == null ? null : missing.particleMaterial().sprite();
    }

    @Nullable
    private static TextureAtlasSprite blockFace(ModelManager models, BlockState state, Direction face) {
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        }
        var modelSet = models.getBlockStateModelSet();
        var model = modelSet.get(state);
        if (model == null || model == modelSet.missingModel()) return null;

        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(BlockAndTintGetter.EMPTY, BlockPos.ZERO, state, RandomSource.create(42), parts);
        List<BakedQuad> culled = new ArrayList<>();
        List<BakedQuad> unculled = new ArrayList<>();
        for (BlockStateModelPart part : parts) {
            culled.addAll(part.getQuads(face));
            unculled.addAll(part.getQuads(null));
        }
        return findFace(culled, unculled, face);
    }

    @Nullable
    private static TextureAtlasSprite standaloneFace(ModelManager models, Identifier modelId, Direction face) {
        if (!registered.contains(modelId)) return null;
        QuadCollection model = models.getStandaloneModel(key(modelId));
        return model == null ? null : findFace(model.getQuads(face), model.getQuads(null), face);
    }

    @Nullable
    private static TextureAtlasSprite findFace(List<BakedQuad> culled, List<BakedQuad> unculled, Direction face) {
        List<BakedQuad> quads = new ArrayList<>(culled);
        for (BakedQuad quad : unculled) {
            if (quad.direction() == face) quads.add(quad);
        }
        return quads.size() == 1 ? quads.getFirst().materialInfo().sprite() : null;
    }
}
