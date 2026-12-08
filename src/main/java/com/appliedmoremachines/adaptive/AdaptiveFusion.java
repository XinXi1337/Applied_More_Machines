package com.appliedmoremachines.adaptive;

import static com.appliedmoremachines.CraftingCoreBlockEntity.*;

import appeng.api.stacks.AEItemKey;
import com.appliedmoremachines.AdaptiveCompactFactoryBlockEntity;
import com.appliedmoremachines.InfusionUpgradeCards;
import com.appliedmoremachines.fusion.CoreInjectors;
import com.appliedmoremachines.fusion.CoreInventory;
import com.appliedmoremachines.fusion.CoreItemHandler;
import com.appliedmoremachines.fusion.CoreProcessor;
import com.appliedmoremachines.fusion.CoreRecipes;
import com.appliedmoremachines.production.MultiplicationUpgrade;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class AdaptiveFusion extends SimpleContainer implements CoreInventory {
    private final AdaptiveCompactFactoryBlockEntity owner;
    private final NonNullList<ItemStack> materials = NonNullList.withSize(CENTER_SLOT + 1, ItemStack.EMPTY);
    private final CoreProcessor processing = new CoreProcessor();
    private final CoreItemHandler automation = new CoreItemHandler(this);
    private boolean result;

    public AdaptiveFusion(AdaptiveCompactFactoryBlockEntity owner) {
        super(INVENTORY_SIZE);
        this.owner = owner;
    }

    private final ContainerData settings = new ContainerData() {
        @Override public int get(int index) {
            return switch (index) {
                case 0, 1 -> owner.getSettings().get(index);
                case 2 -> processing.ticks();
                case 3 -> processing.duration();
                case 4 -> isWorking() ? 1 : 0;
                case 5 -> isResult() ? 1 : 0;
                default -> 0;
            };
        }
        @Override public void set(int index, int value) {
            if (index == 0 || index == 1) owner.getSettings().set(index, value);
        }
        @Override public int getCount() { return 6; }
    };

    public boolean active() { return owner.kind().isFusion(); }
    @Override public Level getLevel() { return owner.getLevel(); }
    @Override public boolean stillValid(Player player) { return active() && owner.stillValid(player); }
    @Override public int parallelLimit() { return active() ? owner.machines() : 0; }
    @Override public boolean isResult() { return result; }
    @Override public boolean isWorking() { return processing.working(); }
    @Override public int unlockedSlots() { return CoreInjectors.unlocked(getItem(INJECTOR_SLOT)); }
    @Override public void restoreResultFlag(boolean value) { result = value; setChanged(); }
    @Override public ContainerData getOutputSettings() { return settings; }
    public CoreItemHandler automation() { return automation; }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        if (!active()) return false;
        if (slot == INJECTOR_SLOT) return !isWorking() && CoreInjectors.tier(stack) >= 0;
        if (slot == CENTER_SLOT) return !result;
        if (slot >= UPGRADE_START) return owner.canPlaceItem(upgradeSlot(slot), stack);
        return slot >= 0 && slot < unlockedSlots();
    }

    @Override public int slotLimit(int slot, ItemStack stack) {
        if (slot == INJECTOR_SLOT) return Math.min(CoreInjectors.MAX_COUNT, stack.getMaxStackSize());
        if (slot >= UPGRADE_START) return 1;
        return CoreInventory.materialLimit(stack, parallelLimit());
    }

    private static int upgradeSlot(int slot) { return AdaptiveCompactFactoryBlockEntity.UPGRADE + slot - UPGRADE_START; }
    @Override public ItemStack getItem(int slot) {
        return slot >= UPGRADE_START ? owner.getItem(upgradeSlot(slot)) : materials.get(slot);
    }
    @Override public void setItem(int slot, ItemStack stack) {
        if (slot >= UPGRADE_START) {
            owner.setItem(upgradeSlot(slot), stack);
            return;
        }
        materials.set(slot, stack);
        if (slot == CENTER_SLOT && stack.isEmpty()) result = false;
        setChanged();
    }
    @Override public ItemStack removeItem(int slot, int amount) {
        if (slot >= UPGRADE_START) return owner.removeItem(upgradeSlot(slot), amount);
        ItemStack taken = getItem(slot).split(amount);
        if (!taken.isEmpty()) setItem(slot, getItem(slot));
        return taken;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { return removeItem(slot, getItem(slot).getCount()); }
    @Override public boolean isEmpty() {
        for (int slot = 0; slot < getContainerSize(); slot++) if (!getItem(slot).isEmpty()) return false;
        return true;
    }
    @Override public void setChanged() { owner.setChanged(); }

    public boolean hasMaterials() { return materials.stream().anyMatch(stack -> !stack.isEmpty()); }
    public void resetWork() { processing.idle(this::setChanged); }

    public void tick() {
        var level = getLevel();
        if (result) { resetWork(); return; }
        int speed = 0, overload = 0;
        for (int slot = UPGRADE_START; slot < INVENTORY_SIZE; slot++) {
            if (InfusionUpgradeCards.isOverload(getItem(slot))) overload++;
            else if (InfusionUpgradeCards.accepts(getItem(slot))) speed++;
        }
        int machines = parallelLimit();
        processing.tickBatch(this, owner, CoreRecipes.get(level),
                (recipe, limit) -> recipe.prepareBatch(level, level.registryAccess(), this, limit, machines),
                CoreInjectors.duration(speed, overload), machines, batch -> {
                    for (int slot = 0; slot < INPUT_COUNT; slot++) setItem(slot, batch.materialsAfter().get(slot));
                    setItem(CENTER_SLOT, batch.centerAfter());
                    var products = new java.util.LinkedHashMap<AEItemKey, Long>();
                    for (var unit : batch.results()) products.merge(AEItemKey.of(unit),
                            MultiplicationUpgrade.amount(owner, unit.getCount(), 1), Math::addExact);
                    owner.multiplicationUpgrade().retain(products);
                }, this::setChanged);
    }

    public CompoundTag save(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        var list = new ListTag();
        for (var stack : materials) list.add(AdaptiveCompactFactoryBlockEntity.saveStack(stack, lookup));
        tag.put("Items", list);
        tag.put("Work", processing.save(lookup));
        tag.putBoolean("Result", result);
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider lookup) {
        var list = tag.getList("Items", Tag.TAG_COMPOUND);
        for (int slot = 0; slot < materials.size(); slot++) materials.set(slot, slot < list.size()
                ? AdaptiveCompactFactoryBlockEntity.loadStack(list.getCompound(slot), lookup) : ItemStack.EMPTY);
        processing.load(tag.getCompound("Work"), lookup);
        result = tag.getBoolean("Result") && !getItem(CENTER_SLOT).isEmpty();
    }
}
