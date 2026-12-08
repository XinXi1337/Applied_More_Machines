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

import static com.appliedmoremachines.grower.TimeCrystalGrowerItems.*;

public final class TimeCrystalGrowerMenu extends AbstractContainerMenu {
    public static final int INPUT_X = 80, INPUT_Y = 9, RESULT_Y = 53;
    public static final int FIRST_STAGE_X = 44, SECOND_STAGE_X = 80, RESULT_X = 116;
    public static final int PLAYER_START = 2, HOTBAR_START = PLAYER_START + 27, PLAYER_END = HOTBAR_START + 9;
    public static final int UPGRADE_START = PLAYER_END, UPGRADE_COUNT = SIZE - UPGRADE;
    public static final int DATA_COUNT = 5, MAIN_PAGE = 100, CONFIG_PAGE = 101;

    private final Container machine;
    private final ContainerData data;
    private boolean configurationOpen;

    public TimeCrystalGrowerMenu(int id, Inventory inventory) { this(id, inventory, new SimpleContainer(SIZE)); }

    public TimeCrystalGrowerMenu(int id, Inventory inventory, Container machine) {
        super(ModMenus.AE_TIME_CRYSTAL_GROWER.get(), id);
        this.machine = machine;
        data = machine instanceof TimeCrystalGrowerBlockEntity grower ? grower.getSettings() : new SimpleContainerData(DATA_COUNT);
        checkContainerSize(machine, SIZE);
        checkContainerDataCount(data, DATA_COUNT);
        addDataSlots(data);
        addSlot(new PageSlot(machine, INPUT, INPUT_X, INPUT_Y) {
            @Override public boolean mayPlace(ItemStack stack) { return isActive() && isMaterial(stack); }
            @Override public boolean mayPickup(Player player) { return false; }
        });
        // The first two display cells intentionally have no inventory slots.
        addSlot(new PageSlot(machine, OUTPUT, RESULT_X, RESULT_Y) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) addSlot(new PageSlot(inventory, col + row * 9 + 9, 8 + col * 18, 100 + row * 18));
        }
        for (int col = 0; col < 9; col++) addSlot(new PageSlot(inventory, col, 8 + col * 18, 158));
        for (int i = UPGRADE; i < SIZE; i++) {
            addSlot(new PageSlot(machine, i, 180, 5 + (i - UPGRADE) * 18) {
                @Override public boolean isActive() { return super.isActive() && MachineUpgradeRules.speedAvailable(inventory.player.level(), "ae2mm:ae_time_crystal_grower"); }
                @Override public boolean mayPlace(ItemStack stack) { return MachineUpgradeRules.allowed(inventory.player.level(), "ae2mm:ae_time_crystal_grower", stack) && isActive() && speedSteps(stack) != 0; }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        machine.startOpen(inventory.player);
    }

    private class PageSlot extends Slot {
        PageSlot(Container container, int index, int x, int y) { super(container, index, x, y); }
        @Override public boolean isActive() { return !configurationOpen; }
        @Override public boolean mayPlace(ItemStack stack) { return isActive() && super.mayPlace(stack); }
        @Override public boolean mayPickup(Player player) { return isActive() && super.mayPickup(player); }
    }

    public boolean autoExport() { return data.get(0) != 0; }
    public boolean isOutputSideEnabled(InfusionOutputSide side) { return (data.get(1) & side.mask()) != 0; }
    public int stage() { return Math.clamp(data.get(4), 0, FINAL_STAGE - 1); }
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
        } else if (!AltarTransfers.move(stack, List.of(slots.get(INPUT)))) {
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
        if (configurationOpen || (index == INPUT && type == ClickType.CLONE)) return;
        if (index == INPUT && type == ClickType.PICKUP) {
            // Vanilla only merges with an occupied slot if the player can pick up its contents.
            var carried = getCarried();
            if ((button == 0 || button == 1) && !carried.isEmpty()) {
                var input = slots.get(INPUT);
                if (input.getItem().getCount() < input.getMaxStackSize(carried)) {
                    setCarried(input.safeInsert(carried, button == 0 ? carried.getCount() : 1));
                }
            }
            return;
        }
        super.clicked(index, button, type, player);
    }

    @Override public boolean canDragTo(Slot slot) { return slot.isActive() && slot.index != OUTPUT && super.canDragTo(slot); }
    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.isActive() && slot.index != INPUT && super.canTakeItemForPickAll(stack, slot);
    }
    @Override public void removed(Player player) { super.removed(player); machine.stopOpen(player); }
}
