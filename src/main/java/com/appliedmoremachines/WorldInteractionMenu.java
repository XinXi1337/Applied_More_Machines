package com.appliedmoremachines;

import com.appliedmoremachines.production.MachineUpgradeRules;

import com.appliedmoremachines.processing.AltarTransfers;
import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import static com.appliedmoremachines.world.WorldInteractionItems.*;

public final class WorldInteractionMenu extends AbstractContainerMenu {
    public static final int INPUT_X = 80, INPUT_Y = 9, RESULT_Y = 53;
    public static final int FIRST_STAGE_X = 44, SECOND_STAGE_X = 80, RESULT_X = 116;
    public static final int PLAYER_START = 12, HOTBAR_START = PLAYER_START + 27, PLAYER_END = HOTBAR_START + 9;
    public static final int UPGRADE_START = PLAYER_END, UPGRADE_COUNT = SIZE - UPGRADE;
    public static final int DATA_COUNT = 10, MAIN_PAGE = 100, CONFIG_PAGE = 101, TOGGLE_EFFECTS = 102;
    static final int EFFECTS_DISABLED_DATA = 5;

    private static final class ClientInventory extends SimpleContainer {
        private ClientInventory() { super(SIZE); }
        @Override public int getMaxStackSize() { return Integer.MAX_VALUE; }
        @Override public int getMaxStackSize(ItemStack stack) { return Integer.MAX_VALUE; }
    }

    private final Container machine;
    private final ContainerData data;
    private boolean configurationOpen;

    public WorldInteractionMenu(int id, Inventory inventory) { this(id, inventory, new ClientInventory()); }

    public WorldInteractionMenu(int id, Inventory inventory, Container machine) {
        super(ModMenus.AE_WORLD_INTERACTION_MACHINE.get(), id);
        this.machine = machine;
        data = machine instanceof WorldInteractionBlockEntity grower ? grower.getSettings() : new SimpleContainerData(DATA_COUNT);
        checkContainerSize(machine, SIZE);
        checkContainerDataCount(data, DATA_COUNT);
        addDataSlots(data);
        for (int i = 0; i < OUTPUT; i++) {
            int input = i;
            addSlot(new PageSlot(machine, i, 40 + 18 * (i % 3), 22 + 18 * (i / 3)) {
                @Override public boolean mayPlace(ItemStack stack) { return data.get(4) != input + 1 && super.mayPlace(stack); }
                @Override public boolean mayPickup(Player player) { return data.get(4) != input + 1 && super.mayPickup(player); }
            });
        }
        for (int i = OUTPUT; i < UPGRADE; i++) addSlot(new PageSlot(machine, i, 125, 22 + 18 * (i - OUTPUT)) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) addSlot(new PageSlot(inventory, col + row * 9 + 9, 8 + col * 18, 100 + row * 18));
        }
        for (int col = 0; col < 9; col++) addSlot(new PageSlot(inventory, col, 8 + col * 18, 158));
        for (int i = UPGRADE; i < SIZE; i++) {
            addSlot(new PageSlot(machine, i, 180, 5 + (i - UPGRADE) * 18) {
                @Override public boolean isActive() { return super.isActive() && MachineUpgradeRules.speedAvailable(inventory.player.level(), "ae2mm:ae_world_interaction_machine"); }
                @Override public boolean mayPlace(ItemStack stack) { return MachineUpgradeRules.allowed(inventory.player.level(), "ae2mm:ae_world_interaction_machine", stack) && isActive() && speedSteps(stack) != 0; }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        machine.startOpen(inventory.player);
    }

    private int slotLimit(int slot, ItemStack stack) {
        if (slot >= UPGRADE) return 1;
        int low = slot < OUTPUT ? 6 : 8;
        int limit = (data.get(low) & 65535) | (data.get(low + 1) & 65535) << 16;
        return limit == 0 ? Math.min(64, stack.getMaxStackSize()) : limit;
    }

    private class PageSlot extends Slot {
        PageSlot(Container container, int index, int x, int y) { super(container, index, x, y); }
        @Override public boolean isActive() { return !configurationOpen; }
        @Override public boolean mayPlace(ItemStack stack) { return isActive() && super.mayPlace(stack); }
        @Override public boolean mayPickup(Player player) { return isActive() && super.mayPickup(player); }
        @Override public int getMaxStackSize() { return container == machine ? slotLimit(getContainerSlot(), ItemStack.EMPTY) : super.getMaxStackSize(); }
        @Override public int getMaxStackSize(ItemStack stack) { return container == machine ? slotLimit(getContainerSlot(), stack) : super.getMaxStackSize(stack); }
        @Override public ItemStack safeInsert(ItemStack stack, int amount) {
            return !getItem().isEmpty() && getItem().getCount() >= getMaxStackSize(stack) ? stack : super.safeInsert(stack, amount);
        }
        @Override public ItemStack remove(int amount) { return super.remove(Math.min(amount, getItem().getMaxStackSize())); }
        @Override public java.util.Optional<ItemStack> tryRemove(int amount, int max, Player player) {
            if (!mayPickup(player) || amount <= 0 || max <= 0) return java.util.Optional.empty();
            var taken = remove(Math.min(amount, max));
            if (taken.isEmpty()) return java.util.Optional.empty();
            if (!hasItem()) setByPlayer(ItemStack.EMPTY, taken);
            return java.util.Optional.of(taken);
        }
    }

    public boolean autoExport() { return data.get(0) != 0; }
    public boolean effectsDisabled() { return data.get(EFFECTS_DISABLED_DATA) != 0; }
    public boolean isOutputSideEnabled(InfusionOutputSide side) { return (data.get(1) & side.mask()) != 0; }
    public float progress() { return data.get(3) > 0 ? Math.clamp((float) data.get(2) / data.get(3), 0F, 1F) : 0F; }
    public void setConfigurationOpen(boolean open) { configurationOpen = open; }

    @Override public boolean stillValid(Player player) { return machine.stillValid(player); }

    @Override public void broadcastChanges() {
        if (!autoExport()) configurationOpen = false;
        super.broadcastChanges();
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (player.level().isClientSide || player.isSpectator() || player.containerMenu != this || !stillValid(player)) return false;
        if (id == MAIN_PAGE || id == CONFIG_PAGE) {
            if (id == CONFIG_PAGE && !autoExport()) return false;
            configurationOpen = id == CONFIG_PAGE;
        } else if (id == 0) {
            data.set(0, autoExport() ? 0 : 1);
            if (!autoExport()) configurationOpen = false;
        } else if (id == TOGGLE_EFFECTS) {
            if (configurationOpen) return false;
            data.set(EFFECTS_DISABLED_DATA, effectsDisabled() ? 0 : 1);
        } else {
            var side = InfusionOutputSide.fromButtonId(id);
            if (side == null || !configurationOpen || !autoExport()) return false;
            data.set(1, data.get(1) ^ side.mask());
        }
        broadcastChanges();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (configurationOpen || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var before = stack.copy();
        if (index < PLAYER_START || index >= PLAYER_END) {
            AltarTransfers.move(stack, slots.subList(PLAYER_START, PLAYER_END).reversed());
        } else if (speedSteps(stack) > 0) {
            AltarTransfers.move(stack, slots.subList(UPGRADE_START, UPGRADE_START + UPGRADE_COUNT));
        } else if (!AltarTransfers.move(stack, slots.subList(0, OUTPUT))) {
            AltarTransfers.move(stack, index < HOTBAR_START ? slots.subList(HOTBAR_START, PLAYER_END)
                    : slots.subList(PLAYER_START, HOTBAR_START));
        }
        if (stack.getCount() == before.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return before;
    }

    @Override public void clicked(int index, int button, ClickType type, Player player) {
        if (configurationOpen) return;
        if (index >= 0 && index < slots.size() && (type == ClickType.SWAP || type == ClickType.CLONE)) {
            var slot = slots.get(index);
            if (slot.container == machine && slot.getItem().getCount() > slot.getItem().getMaxStackSize()) return;
        }
        super.clicked(index, button, type, player);
    }

    @Override public boolean canDragTo(Slot slot) { return slot.isActive() && (slot.index < OUTPUT || slot.index >= UPGRADE) && super.canDragTo(slot); }
    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.isActive() && super.canTakeItemForPickAll(stack, slot);
    }
    @Override public void removed(Player player) { super.removed(player); machine.stopOpen(player); }
}
