package com.appliedmoremachines;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;

public final class QuestDetectorMenu extends AbstractContainerMenu {
    private final QuestDetectorBlockEntity machine;
    private final DataSlot flags = DataSlot.standalone();

    public QuestDetectorMenu(int id, Inventory inventory) { this(id, inventory, null); }
    public QuestDetectorMenu(int id, Inventory inventory, QuestDetectorBlockEntity machine) {
        super(ModMenus.AE_QUESTS_DETECTOR.get(), id);
        this.machine = machine;
        updateFlags();
        addDataSlot(flags);
    }
    private void updateFlags() {
        if (machine != null) flags.set((machine.autoClaim() ? 1 : 0) | (machine.autoSubmit() ? 2 : 0) | (machine.storeInME() ? 4 : 0));
    }
    public boolean enabled(int setting) { return (flags.get() & (1 << setting)) != 0; }
    @Override public void broadcastChanges() { updateFlags(); super.broadcastChanges(); }
    @Override public boolean clickMenuButton(Player player, int button) {
        if (machine == null || player.containerMenu != this || !stillValid(player) || button < 0 || button > 2) return false;
        machine.toggleSetting(button);
        broadcastChanges();
        return true;
    }
    @Override public boolean stillValid(Player player) { return machine == null ? player.level().isClientSide : machine.canConfigure(player); }
    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
