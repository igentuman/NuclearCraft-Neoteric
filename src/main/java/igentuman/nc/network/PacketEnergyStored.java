package igentuman.nc.network;

import igentuman.nc.NuclearCraft;
import igentuman.nc.handler.energy.ElectricalAccess;
import igentuman.nc.handler.energy.ElectricalPolicy.Tier;
import igentuman.nc.handler.energy.LargeEnergyStorage;
import igentuman.nc.util.TextUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record PacketEnergyStored(long stored, long capacity, Tier tier) implements CustomPacketPayload {
    public static final Type<PacketEnergyStored> TYPE = new Type<>(NuclearCraft.rl("energy_stored"));
    public static final StreamCodec<FriendlyByteBuf, PacketEnergyStored> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> {
                buf.writeVarLong(packet.stored);
                buf.writeVarLong(packet.capacity);
                PacketElectricalPolicy.TIER_CODEC.encode(buf, packet.tier);
            }, buf -> new PacketEnergyStored(buf.readVarLong(), buf.readVarLong(), PacketElectricalPolicy.TIER_CODEC.decode(buf)));

    @Override public Type<PacketEnergyStored> type() { return TYPE; }

    public static void send(ServerPlayer player, BlockEntity block, LargeEnergyStorage storage) {
        PacketDistributor.sendToPlayer(player, new PacketEnergyStored(storage.getEnergyStoredL(),
                storage.getMaxEnergyStoredL(), ElectricalAccess.tier(ElectricalAccess.server(), block)));
    }

    Component message() {
        var message = Component.translatable("tooltip.nuclearcraft.energy_stored",
                TextUtils.formatEnergy(stored), TextUtils.formatEnergy(capacity)).withStyle(ChatFormatting.BLUE);
        if (TextUtils.showsEu(ElectricalAccess.display())) {
            message.append("\n").append(TextUtils.electricalTier(tier));
        }
        return message;
    }

    public static void handle(PacketEnergyStored packet, IPayloadContext context) {
        context.enqueueWork(() -> context.player().displayClientMessage(packet.message(), false));
    }
}
