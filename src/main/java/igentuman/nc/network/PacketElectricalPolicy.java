package igentuman.nc.network;

import igentuman.nc.NuclearCraft;
import igentuman.nc.handler.energy.ElectricalAccess;
import igentuman.nc.handler.energy.ElectricalPolicy;
import igentuman.nc.handler.energy.ElectricalPolicy.Tier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

public record PacketElectricalPolicy(ElectricalPolicy policy) implements CustomPacketPayload {
    public static final Type<PacketElectricalPolicy> TYPE = new Type<>(NuclearCraft.rl("electrical_policy"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PacketElectricalPolicy> STREAM_CODEC =
            StreamCodec.of(PacketElectricalPolicy::encode, PacketElectricalPolicy::decode);

    private static void encode(RegistryFriendlyByteBuf buf, PacketElectricalPolicy packet) {
        var policy = packet.policy;
        buf.writeEnum(policy.mode());
        buf.writeBoolean(policy.miAvailable());
        buf.writeVarInt(policy.fePerEu());
        writeTiers(buf, policy.tiers());
        writeTiers(buf, policy.overrides());
        for (Tier tier : Tier.values()) buf.writeVarLong(policy.limit(tier));
    }

    private static PacketElectricalPolicy decode(RegistryFriendlyByteBuf buf) {
        var mode = buf.readEnum(ElectricalPolicy.Mode.class);
        boolean available = buf.readBoolean();
        int ratio = Math.clamp(buf.readVarInt(), 1, ElectricalPolicy.MAX_FE_PER_EU);
        var tiers = readTiers(buf);
        var overrides = readTiers(buf);
        var limits = new EnumMap<Tier, Long>(Tier.class);
        for (Tier tier : Tier.values()) limits.put(tier, buf.readVarLong());
        return new PacketElectricalPolicy(new ElectricalPolicy(mode, available, ratio, tiers, overrides, limits));
    }

    private static void writeTiers(RegistryFriendlyByteBuf buf, Map<String, Tier> tiers) {
        var tag = new CompoundTag();
        tiers.forEach((name, tier) -> tag.putInt(name, tier.ordinal()));
        buf.writeNbt(tag);
    }

    private static Map<String, Tier> readTiers(RegistryFriendlyByteBuf buf) {
        var result = new HashMap<String, Tier>();
        var tag = buf.readNbt();
        if (tag != null) {
            Tier[] tiers = Tier.values();
            for (String key : tag.getAllKeys()) {
                int index = tag.getInt(key);
                if (index >= 0 && index < tiers.length) result.put(key, tiers[index]);
            }
        }
        return result;
    }

    @Override public Type<PacketElectricalPolicy> type() { return TYPE; }

    public static void handle(PacketElectricalPolicy packet, IPayloadContext context) {
        context.enqueueWork(() -> ElectricalAccess.display(packet.policy));
    }
}
