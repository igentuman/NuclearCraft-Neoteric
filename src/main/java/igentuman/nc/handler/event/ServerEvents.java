package igentuman.nc.handler.event;

import igentuman.nc.compat.curios.CuriosHelper;
import igentuman.nc.config.Common;
import igentuman.nc.handler.command.DetonateCommand;
import igentuman.nc.handler.storage.ContainerSyncDispatcher;
import igentuman.nc.item.ContainerBlockItem;
import igentuman.nc.item.HEVItem;
import igentuman.nc.item.MultitoolItem;
import igentuman.nc.item.ResoniteCrystalItem;
import igentuman.nc.particle.ParticleTransfer;
import igentuman.nc.setup.ModEntries;
import igentuman.nc.util.ModUtil;
import igentuman.nc.world.anomaly.AnomalySpawnManager;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.item.ItemStackResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.HashMap;
import java.util.Map;

import static igentuman.nc.NuclearCraft.TICK_COUNTER;

/** Server event subscriber: advances the global tick counter, runs multitool BombTask ticks,
 *  registers /nc_detonate, and routes magnet-mode item pickups. */
public class ServerEvents {

    @SubscribeEvent
    public void onLootTableLoad(LootTableLoadEvent event) {
        if (!event.getName().getNamespace().equals("minecraft")
                || !event.getName().getPath().startsWith("chests/")) return;

        event.getTable().addPool(LootPool.lootPool()
                .name("nuclearcraft_resonite_shard")
                .setRolls(ConstantValue.exactly(1))
                .add(LootItem.lootTableItem(ModEntries.get("resonite_shard").item().get())
                        .apply(SetItemCountFunction.setCount(UniformGenerator.between(0, 1))))
                .build());
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        TICK_COUNTER++;
        MultitoolItem.tickTasks();
        ParticleTransfer.resetTick();
    }

    @SubscribeEvent
    public void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            AnomalySpawnManager.tick(serverLevel);
            tickCrystalBuffs(serverLevel);
        }
    }

    private static final int BUFF_REFILL_MARGIN_TICKS = 40;
    private static final Map<Integer, Map<Holder<MobEffect>, Integer>> CRYSTAL_BUFF_CACHE = new HashMap<>();

    private static void tickCrystalBuffs(ServerLevel level) {
        int refresh = Common.ANOMALY_CONFIG.BUFF_REFRESH_TICKS.get();
        if (refresh <= 0) return;
        int duration = Common.ANOMALY_CONFIG.BUFF_DURATION_TICKS.get();
        for (ServerPlayer player : level.players()) {
            Map<Holder<MobEffect>, Integer> strongest;
            if ((level.getGameTime() + player.getId()) % refresh == 0) {
                strongest = new HashMap<>();
                for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
                    accumulateCrystal(strongest, stack);
                }
                if (ModUtil.isCuriosLoaded()) {
                    CuriosHelper.accumulateCurios(strongest, player);
                }
                CRYSTAL_BUFF_CACHE.put(player.getId(), strongest);
            } else {
                strongest = CRYSTAL_BUFF_CACHE.get(player.getId());
            }
            if (strongest == null) continue;
            for (Map.Entry<Holder<MobEffect>, Integer> entry : strongest.entrySet()) {
                Holder<MobEffect> effect = entry.getKey();
                int amplifier = entry.getValue();
                MobEffectInstance current = player.getEffect(effect);
                if (current == null || current.getAmplifier() < amplifier || current.getDuration() <= BUFF_REFILL_MARGIN_TICKS) {
                    player.addEffect(new MobEffectInstance(effect, duration, amplifier, true, false, true));
                }
            }
        }
    }

    public static void accumulateCrystal(Map<Holder<MobEffect>, Integer> strongest, ItemStack stack) {
        if (!(stack.getItem() instanceof ResoniteCrystalItem) || !ResoniteCrystalItem.isAnalyzed(stack)) return;
        Holder<MobEffect> effect = ResoniteCrystalItem.getEffect(stack);
        if (effect == null) return;
        strongest.merge(effect, ResoniteCrystalItem.getShardRarity(stack).amplifier, Math::max);
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        DetonateCommand.register(event.getDispatcher());
    }

    @SubscribeEvent
    public void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!event.getSlot().isArmor()) return;
        if (event.getFrom().getItem() instanceof HEVItem || event.getTo().getItem() instanceof HEVItem) {
            HEVItem.syncArmorAttributes(player);
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            ContainerSyncDispatcher.unsubscribeAll(serverPlayer);
            CRYSTAL_BUFF_CACHE.remove(serverPlayer.getId());
        }
    }

    @SubscribeEvent
    public void onItemPickup(ItemEntityPickupEvent.Pre event) {
        Player player = event.getPlayer();
        if (player.level().isClientSide()) return;
        ItemStack picked = event.getItemEntity().getItem();
        if (picked.isEmpty() || picked.getItem() instanceof ContainerBlockItem) return;

        var source = new ItemStackResourceHandler() {
            private ItemStack contents = picked.copy();
            @Override protected ItemStack getStack() { return contents; }
            @Override protected void setStack(ItemStack stack) { contents = stack; }
            // Pickup events require retaining the original entity stack object.
            @Override protected void onRootCommit(ItemStack original) { picked.setCount(contents.getCount()); }
        };
        try (var transaction = Transaction.openRoot()) {
            for (int i = 0; i < player.getInventory().getContainerSize() && source.getAmountAsInt(0) > 0; i++) {
                ItemStack containerStack = player.getInventory().getItem(i);
                if (!(containerStack.getItem() instanceof ContainerBlockItem containerItem)) continue;
                if (!containerItem.isMagnetEnabled(containerStack)) continue;

                containerItem.assignUuid(containerStack);
                var inventory = ItemAccess.forPlayerSlot(player, i).getCapability(Capabilities.Item.ITEM);
                if (inventory == null) continue;
                ResourceHandlerUtil.move(source, inventory, resource -> true, source.getAmountAsInt(0), transaction);
            }
            transaction.commit();
        }
    }
}
