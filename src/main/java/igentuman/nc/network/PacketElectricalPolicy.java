package igentuman.nc.network;

import igentuman.nc.NuclearCraft;
import igentuman.nc.handler.energy.ElectricalAccess;
import igentuman.nc.handler.energy.ElectricalPolicy;
import igentuman.nc.handler.energy.ElectricalPolicy.Tier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Map;

public record PacketElectricalPolicy(ElectricalPolicy policy) implements CustomPacketPayload {
    public static final Type<PacketElectricalPolicy> TYPE = new Type<>(NuclearCraft.rl("electrical_policy"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PacketElectricalPolicy> STREAM_CODEC =
            StreamCodec.of(PacketElectricalPolicy::encode, PacketElectricalPolicy::decode);

    static final StreamCodec<FriendlyByteBuf, Tier> TIER_CODEC = StreamCodec.of((buf, tier) -> {
        buf.writeUtf(tier.id());
        buf.writeUtf(tier.label());
        buf.writeVarLong(tier.limit());
    }, buf -> new Tier(buf.readUtf(), buf.readUtf(), buf.readVarLong()));

    private static void encode(RegistryFriendlyByteBuf buf, PacketElectricalPolicy packet) {
        var policy = packet.policy;
        buf.writeEnum(policy.mode());
        buf.writeBoolean(policy.miAvailable());
        buf.writeVarInt(policy.fePerEu());
        buf.writeCollection(policy.ladder(), TIER_CODEC);
        writeTiers(buf, policy.ladder(), policy.tiers());
        writeTiers(buf, policy.ladder(), policy.overrides());
    }

    private static PacketElectricalPolicy decode(RegistryFriendlyByteBuf buf) {
        var mode = buf.readEnum(ElectricalPolicy.Mode.class);
        boolean available = buf.readBoolean();
        int ratio = Math.clamp(buf.readVarInt(), 1, ElectricalPolicy.MAX_FE_PER_EU);
        var ladder = buf.readList(TIER_CODEC);
        return new PacketElectricalPolicy(new ElectricalPolicy(mode, available, ratio,
                readTiers(buf, ladder), readTiers(buf, ladder), ladder));
    }

    private static void writeTiers(FriendlyByteBuf buf, List<Tier> ladder, Map<String, Tier> tiers) {
        buf.writeMap(tiers, FriendlyByteBuf::writeUtf, (out, tier) -> out.writeVarInt(ladder.indexOf(tier)));
    }

    private static Map<String, Tier> readTiers(FriendlyByteBuf buf, List<Tier> ladder) {
        return buf.readMap(FriendlyByteBuf::readUtf, in -> ladder.get(in.readVarInt()));
    }

    @Override public Type<PacketElectricalPolicy> type() { return TYPE; }

    public static void handle(PacketElectricalPolicy packet, IPayloadContext context) {
        context.enqueueWork(() -> ElectricalAccess.display(packet.policy));
    }
}
