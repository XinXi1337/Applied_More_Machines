package com.appliedmoremachines;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import com.appliedmoremachines.occultism.PentacleRequirements;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.ContainerData;

public final class MysticProjectionMenu extends AbstractContainerMenu {
    public static final int BASE_PARALLEL = 1, BASE_TICKS = 160;
    public static final int MATERIAL_SLOTS = 36, UPGRADE_SLOTS = 4;
    public static final int SLOT_COUNT = MATERIAL_SLOTS + UPGRADE_SLOTS;
    public static final int MATERIAL_X = 8, MATERIAL_Y = 9, UPGRADE_X = 180, UPGRADE_Y = 8;
    public static final int RIGHT_PLAYER_Y = 158, RIGHT_HOTBAR_Y = 216, RIGHT_HEIGHT = 236;
    public static final int TOGGLE_EFFECTS = 0;
    public static final int PROJECT = FactoryControllerMenu.TOGGLE_PROJECTION;
    public static final int PLACE = FactoryControllerMenu.PLACE_STRUCTURE;
    public static final int DISMANTLE = FactoryControllerMenu.DISMANTLE_STRUCTURE;
    private static final int DISPLAY_LIMIT = 36;

    private final boolean projectionSlot;
    private final MultiblockDisplayBlockEntity display;
    private final DataSlot flags = DataSlot.standalone();
    private final DataSlot parallel = DataSlot.standalone();
    private final DataSlot duration = DataSlot.standalone();
    private final DataSlot progress = DataSlot.standalone();
    private final DataSlot dismantle = DataSlot.standalone();
    private final int[] materials = new int[DISPLAY_LIMIT * 3];

    public MysticProjectionMenu(int id, Inventory player, boolean projectionSlot, MultiblockDisplayBlockEntity display) {
        super(projectionSlot ? ModMenus.AE_MYSTIC_PROJECTION_SLOT.get() : ModMenus.AE_MYSTIC_PROJECTION_CONTROLLER.get(), id);
        this.projectionSlot = projectionSlot;
        this.display = display;
        addDataSlot(flags);
        parallel.set(BASE_PARALLEL);
        duration.set(BASE_TICKS);
        addDataSlot(parallel);
        addDataSlot(duration);
        addDataSlot(progress);
        addDataSlot(dismantle);
        if (projectionSlot) addDataSlots(new ContainerData() {
            @Override public int get(int index) { return materials[index]; }
            @Override public void set(int index, int value) { materials[index] = value; }
            @Override public int getCount() { return materials.length; }
        });
        updateFlags();
        if (projectionSlot) {
            Container storage = display == null ? new SimpleContainer(SLOT_COUNT) : display.projectionItems();
            for (int i = 0; i < MATERIAL_SLOTS; i++) {
                addSlot(new Slot(storage, i, MATERIAL_X + i % 9 * 18, MATERIAL_Y + i / 9 * 18) {
                    @Override public boolean mayPlace(ItemStack stack) { return PentacleRequirements.accepts(storage, getContainerSlot(), stack); }
                    @Override public int getMaxStackSize(ItemStack stack) {
                        return PentacleRequirements.center(stack) ? 1 : super.getMaxStackSize(stack);
                    }
                });
            }
            for (int i = 0; i < UPGRADE_SLOTS; i++) {
                addSlot(new Slot(storage, MATERIAL_SLOTS + i, UPGRADE_X, UPGRADE_Y + i * 18) {
                    @Override public boolean isActive() { return com.appliedmoremachines.production.MachineUpgradeRules.speedAvailable(player.player.level(), "ae2mm:ae_mystic_projection_factory"); }
                    @Override public boolean mayPlace(ItemStack stack) { return isActive() && isUpgrade(stack)
                            && com.appliedmoremachines.production.MachineUpgradeRules.allowed(player.player.level(), "ae2mm:ae_mystic_projection_factory", stack); }
                    @Override public int getMaxStackSize() { return 1; }
                });
            }
        }
        int playerY = projectionSlot ? RIGHT_PLAYER_Y : FactoryControllerMenu.PLAYER_Y;
        int hotbarY = projectionSlot ? RIGHT_HOTBAR_Y : FactoryControllerMenu.HOTBAR_Y;
        for (int i = 0; i < 27; i++) addSlot(new Slot(player, 9 + i, 8 + i % 9 * 18, playerY + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(player, i, 8 + i * 18, hotbarY));
    }

    static boolean isUpgrade(ItemStack stack) {
        var kind = FactoryUpgradeCards.type(stack);
        return kind == FactoryUpgradeCards.Kind.AE_SPEED || kind == FactoryUpgradeCards.Kind.OVERLOAD;
    }

    public boolean projectionSlot() { return projectionSlot; }
    public boolean formed() { return (flags.get() & 1) != 0; }
    public boolean connected() { return (flags.get() & 2) != 0; }
    public boolean effectsDisabled() { return (flags.get() & 4) != 0; }
    public int parallel() { return parallel.get(); }
    public int durationTicks() { return duration.get(); }
    public int progress() { return progress.get(); }
    public int dismantleClicks() { return dismantle.get(); }
    public boolean projecting() { return (flags.get() & 8) != 0; }

    public java.util.List<ItemStack> missing() {
        var result = new java.util.ArrayList<ItemStack>();
        for (int i = 0; i < materials.length; i += 3) {
            int count = materials[i + 2] & 65535;
            if (count == 0) continue;
            var item = BuiltInRegistries.ITEM.byId((materials[i] & 65535) | (materials[i + 1] & 65535) << 16);
            if (item != null) result.add(new ItemStack(item, count));
        }
        return result;
    }

    private void updateFlags() {
        if (display == null) return;
        flags.set((display.formed() ? 1 : 0) | (display.getMainNode().isActive() ? 2 : 0)
                | (display.effectsDisabled() ? 4 : 0) | (display.projectionEnabled() ? 8 : 0));
        if (!projectionSlot) {
            var settings = display.projectionMetrics();
            parallel.set(settings.parallel());
            duration.set(display.mystic().activeDuration() > 0 ? display.mystic().activeDuration() : settings.durationTicks());
            progress.set(display.mystic().progress());
            dismantle.set(display.dismantleClicks());
        } else {
            var left = display.leftMysticController();
            var missing = left == null ? java.util.List.<ItemStack>of() : left.mystic().missing();
            java.util.Arrays.fill(materials, 0);
            for (int i = 0; i < Math.min(missing.size(), DISPLAY_LIMIT); i++) {
                var item = missing.get(i);
                int id = BuiltInRegistries.ITEM.getId(item.getItem());
                materials[3 * i] = id & 65535;
                materials[3 * i + 1] = id >>> 16;
                materials[3 * i + 2] = Math.min(item.getCount(), 65535);
            }
        }
    }

    @Override public void broadcastChanges() {
        updateFlags();
        super.broadcastChanges();
    }

    @Override public boolean stillValid(Player player) {
        return display == null ? player.level().isClientSide : display.canAccess(player) && display.role() == (projectionSlot
                ? MultiblockDisplayBlockEntity.Role.PROJECTION_SLOT : MultiblockDisplayBlockEntity.Role.CONTROLLER);
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (display == null || projectionSlot || player.containerMenu != this || !stillValid(player)
                || !player.level().mayInteract(player, display.getBlockPos())) return false;
        if (id == TOGGLE_EFFECTS) display.toggleEffects();
        else if (!getCarried().isEmpty()) return false;
        else if (id == PROJECT && display.mayUseStructure(player, com.appliedmoremachines.structure.StructureUnlocks.Structure.MYSTIC)) display.toggleProjection(player.getUUID());
        else if (id == PLACE && !display.formed()) MysticProjectionOperations.place(display, player);
        else if (id == DISMANTLE && display.formed() && player.getAbilities().mayBuild) display.recordMysticDismantle(player);
        else return false;
        broadcastChanges();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var original = stack.copy();
        int main = projectionSlot ? SLOT_COUNT : 0;
        int hotbar = main + 27;
        int end = hotbar + 9;
        if (index < main) moveItemStackTo(stack, main, end, true);
        else {
            if (projectionSlot) {
                if (isUpgrade(stack)) {
                    for (int target = MATERIAL_SLOTS; target < SLOT_COUNT && !stack.isEmpty(); target++) {
                        moveItemStackTo(stack, target, target + 1, false);
                    }
                } else moveItemStackTo(stack, 0, MATERIAL_SLOTS, false);
            }
            if (stack.getCount() == original.getCount()) {
                if (index < hotbar) moveItemStackTo(stack, hotbar, end, false);
                else moveItemStackTo(stack, main, hotbar, false);
            }
        }
        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }
}
