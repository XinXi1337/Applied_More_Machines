package com.appliedmoremachines;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

public final class MultiblockDisplayMenu extends AbstractContainerMenu {
    private final MultiblockDisplayBlockEntity display;

    public MultiblockDisplayMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public MultiblockDisplayMenu(int id, Inventory inventory, MultiblockDisplayBlockEntity display) {
        super(ModMenus.AE_MULTIBLOCK_DISPLAY.get(), id);
        this.display = display;
    }

    @Override public boolean stillValid(Player player) {
        return display == null ? player.level().isClientSide
                : !display.isRemoved() && display.getLevel() == player.level()
                        && player.canInteractWithBlock(display.getBlockPos(), 4)
                        && player.level().getBlockEntity(display.getBlockPos()) == display;
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
