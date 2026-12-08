package com.appliedmoremachines.inscriber;

import appeng.api.upgrades.IUpgradeInventory;
import com.appliedmoremachines.production.MultiplicationUpgrade;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/** Native upgrades retain their slots; multiplication belongs exclusively to the extra slot. */
public record InscriberUpgradeInventory(IUpgradeInventory delegate, net.minecraft.world.level.block.entity.BlockEntity owner) implements IUpgradeInventory {
    private static final java.util.Map<ItemLike, java.util.List<net.minecraft.world.item.Item>> REGISTERED = new java.util.HashMap<>();
    private static boolean multiplication(ItemLike item) { return MultiplicationUpgrade.isCard(new ItemStack(item)); }
    public boolean hasAllowedCard() {
        java.util.List<net.minecraft.world.item.Item> cards;
        synchronized (REGISTERED) {
            cards = REGISTERED.computeIfAbsent(delegate.getUpgradableItem(), machine -> net.minecraft.core.registries.BuiltInRegistries.ITEM.stream()
                    .filter(item -> !multiplication(item) && delegate.getMaxInstalled(item) > 0).toList());
        }
        return cards.stream().anyMatch(item -> com.appliedmoremachines.production.MachineUpgradeRules.allowed(
                owner.getLevel(), com.appliedmoremachines.production.MachineUpgradeRules.machine(owner),
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item)));
    }
    @Override public ItemLike getUpgradableItem() { return delegate.getUpgradableItem(); }
    @Override public int size() { return delegate.size(); }
    @Override public int getSlotLimit(int slot) { return delegate.getSlotLimit(slot); }
    @Override public ItemStack getStackInSlot(int slot) { return delegate.getStackInSlot(slot); }
    @Override public void setItemDirect(int slot, ItemStack stack) { delegate.setItemDirect(slot, stack); }
    private boolean allowed(ItemStack stack) {
        return !MultiplicationUpgrade.isCard(stack) && com.appliedmoremachines.production.MachineUpgradeRules.allowed(owner, stack);
    }
    @Override public boolean isItemValid(int slot, ItemStack stack) { return allowed(stack) && delegate.isItemValid(slot, stack); }
    @Override public int getInstalledUpgrades(ItemLike item) { return allowed(new ItemStack(item)) ? delegate.getInstalledUpgrades(item) : 0; }
    @Override public int getMaxInstalled(ItemLike item) { return allowed(new ItemStack(item)) ? delegate.getMaxInstalled(item) : 0; }
    @Override public void readFromNBT(CompoundTag tag, String name, HolderLookup.Provider lookup) { delegate.readFromNBT(tag, name, lookup); }
    @Override public void writeToNBT(CompoundTag tag, String name, HolderLookup.Provider lookup) { delegate.writeToNBT(tag, name, lookup); }
    @Override public void sendChangeNotification(int slot) { delegate.sendChangeNotification(slot); }
}
