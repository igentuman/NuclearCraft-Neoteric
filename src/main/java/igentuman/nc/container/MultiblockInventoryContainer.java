package igentuman.nc.container;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

abstract class MultiblockInventoryContainer extends AbstractContainerMenu {
    private static final int HOTBAR_END = 9;
    private static final int PLAYER_INVENTORY_END = 36;

    protected MultiblockInventoryContainer(MenuType<?> menuType, int containerId) {
        super(menuType, containerId);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size() || slots.size() <= PLAYER_INVENTORY_END) {
            return ItemStack.EMPTY;
        }

        Slot source = slots.get(index);
        if (index >= PLAYER_INVENTORY_END) {
            return moveStack(player, source, 0, PLAYER_INVENTORY_END, true);
        }

        Slot input = slots.get(PLAYER_INVENTORY_END);
        if (!input.mayPlace(source.getItem())) {
            return ItemStack.EMPTY;
        }
        return moveStack(player, source, PLAYER_INVENTORY_END, PLAYER_INVENTORY_END + 1, false);
    }

    protected final ItemStack quickMoveWithinPlayerInventory(Player player, int index) {
        if (index < 0 || index >= PLAYER_INVENTORY_END) {
            return ItemStack.EMPTY;
        }
        Slot source = slots.get(index);
        return index < HOTBAR_END
                ? moveStack(player, source, HOTBAR_END, PLAYER_INVENTORY_END, false)
                : moveStack(player, source, 0, HOTBAR_END, false);
    }

    private ItemStack moveStack(Player player, Slot source, int start, int end, boolean reverse) {
        if (!source.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = source.getItem();
        ItemStack original = stack.copy();
        if (!moveItemStackTo(stack, start, end, reverse) || stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            source.set(ItemStack.EMPTY);
        } else {
            source.setChanged();
        }
        source.onTake(player, stack);
        return original;
    }
}
