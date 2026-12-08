package com.appliedmoremachines;

import com.appliedmoremachines.production.MachineUpgradeRules;

import com.appliedmoremachines.processing.AltarTransfers;
import com.appliedmoremachines.genebank.GeneBankTraits;
import com.appliedmoremachines.genebank.ProductiveGeneBank;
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

import static com.appliedmoremachines.BeeGeneBankBlockEntity.*;
import static com.appliedmoremachines.grower.TimeCrystalGrowerItems.speedSteps;

public final class BeeGeneBankMenu extends AbstractContainerMenu {
    public static final int INPUT_X = 8, SUBJECT_X = 32, INPUT_Y = 108, RESULT_Y = 108;
    public static final int RESULT_X = 152;
    public static final int PLAYER_START = INPUT_COUNT + 1, HOTBAR_START = PLAYER_START + 27, PLAYER_END = HOTBAR_START + 9;
    public static final int UPGRADE_START = PLAYER_END, UPGRADE_COUNT = SIZE - UPGRADE;
    public static final int TARGETS = 6, POINTS = TARGETS + GeneBankTraits.COUNT, DATA_COUNT = POINTS + 4 * GeneBankTraits.COUNT, MAIN_PAGE = 100, CONFIG_PAGE = 101, EFFECTS = 102, TARGET_BUTTON = 120;

    private final Container machine;
    private final ContainerData data;
    private boolean configurationOpen;

    public BeeGeneBankMenu(int id, Inventory inventory) { this(id, inventory, new SimpleContainer(SIZE)); }

    public BeeGeneBankMenu(int id, Inventory inventory, Container machine) {
        super(ModMenus.AE_BEE_GENE_BANK.get(), id);
        this.machine = machine;
        data = machine instanceof BeeGeneBankBlockEntity bank ? bank.getSettings() : new SimpleContainerData(DATA_COUNT);
        checkContainerSize(machine, SIZE);
        checkContainerDataCount(data, DATA_COUNT);
        addDataSlots(data);
        for (int i = 0; i < INPUT_COUNT; i++) {
            final int input = i;
            addSlot(new PageSlot(machine, input, input == SAMPLE ? INPUT_X : SUBJECT_X, INPUT_Y) {
                @Override public boolean mayPlace(ItemStack stack) {
                    return isActive() && (input == SAMPLE ? ProductiveGeneBank.extractionInput(stack) : ProductiveGeneBank.modificationInput(stack));
                }
            });
        }
        addSlot(new PageSlot(machine, OUTPUT, RESULT_X, RESULT_Y) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) addSlot(new PageSlot(inventory, col + row * 9 + 9, 8 + col * 18, 132 + row * 18));
        }
        for (int col = 0; col < 9; col++) addSlot(new PageSlot(inventory, col, 8 + col * 18, 190));
        for (int i = UPGRADE; i < SIZE; i++) {
            addSlot(new PageSlot(machine, i, 180, 5 + (i - UPGRADE) * 18) {
                @Override public boolean isActive() { return super.isActive() && MachineUpgradeRules.speedAvailable(inventory.player.level(), "ae2mm:ae_bee_gene_bank"); }
                @Override public boolean mayPlace(ItemStack stack) { return MachineUpgradeRules.allowed(inventory.player.level(), "ae2mm:ae_bee_gene_bank", stack) && isActive() && speedSteps(stack) != 0; }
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

    public int target(int row) { return GeneBankTraits.at(row).clamp(data.get(TARGETS + row)); }
    public long points(int row) {
        long count = 0;
        for (int i = 0; i < 4; i++) count |= (data.get(POINTS + row * 4 + i) & 0xffffL) << (i * 16);
        return count;
    }
    public boolean effectsDisabled() { return data.get(4) != 0; }
    public boolean pointsMissing() { return data.get(5) != 0; }
    public boolean autoExport() { return data.get(0) != 0; }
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
        } else if (id >= TARGET_BUTTON && id < TARGET_BUTTON + 2 * GeneBankTraits.COUNT) {
            if (configurationOpen || !(machine instanceof BeeGeneBankBlockEntity bank)) return false;
            int offset = id - TARGET_BUTTON;
            if (!bank.changeTarget(offset / 2, offset % 2 == 0 ? -1 : 1)) return false;
        } else if (id == EFFECTS) {
            if (configurationOpen) return false;
            data.set(4, effectsDisabled() ? 0 : 1);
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
        } else if (!AltarTransfers.move(stack, slots.subList(0, INPUT_COUNT))) {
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
        super.clicked(index, button, type, player);
    }

    @Override public boolean canDragTo(Slot slot) { return slot.isActive() && slot.index != OUTPUT && super.canDragTo(slot); }
    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.isActive() && super.canTakeItemForPickAll(stack, slot);
    }
    @Override public void removed(Player player) { super.removed(player); machine.stopOpen(player); }
}
