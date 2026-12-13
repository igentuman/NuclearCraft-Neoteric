package igentuman.nc.compat.mi;

import net.minecraft.resources.ResourceLocation;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Add-ons can opt their native MI capability providers into NCN's active routing by registry ID. */
public final class NativeEuEndpoints {
    private static final Set<ResourceLocation> BLOCKS = ConcurrentHashMap.newKeySet();
    private static final Set<ResourceLocation> ITEMS = ConcurrentHashMap.newKeySet();

    private NativeEuEndpoints() {}

    public static void registerBlock(ResourceLocation id) { BLOCKS.add(id); }
    public static void registerItem(ResourceLocation id) { ITEMS.add(id); }

    static boolean block(ResourceLocation id) { return builtIn(id) || BLOCKS.contains(id); }
    static boolean item(ResourceLocation id) { return builtIn(id) || ITEMS.contains(id); }

    private static boolean builtIn(ResourceLocation id) {
        return id.getNamespace().equals("nuclearcraft") || id.getNamespace().equals("modern_industrialization");
    }
}
