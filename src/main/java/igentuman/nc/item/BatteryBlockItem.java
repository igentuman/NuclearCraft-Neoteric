package igentuman.nc.item;

import igentuman.nc.util.TextUtils;
import igentuman.nc.handler.energy.ElectricalAccess;
import igentuman.nc.block.storage.AbstractStorageBlock;
import igentuman.nc.content.storage.StorageDefs;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import java.util.List;

import static igentuman.nc.util.TextUtils.__;
import static igentuman.nc.util.TextUtils.formatEnergy;

public class BatteryBlockItem extends BlockItem {

    public BatteryBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (getBlock() instanceof AbstractStorageBlock block) {
            var policy = ElectricalAccess.display();
            if (TextUtils.showsEu(policy)) tooltip.add(TextUtils.electricalTier(policy.tier("battery", block.storageName())));
            int capacity = StorageDefs.batteryStorage(block.storageName());
            tooltip.add(__("tooltip.nuclearcraft.energy_capacity",
                    formatEnergy(capacity)).withStyle(ChatFormatting.BLUE));
        }
        tooltip.add(__("tooltip.nuclearcraft.use_wrench").withStyle(ChatFormatting.YELLOW));
    }
}
