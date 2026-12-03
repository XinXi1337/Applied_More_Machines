package com.appliedmoremachines;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;

public final class MultiblockDisplayMenu extends AbstractContainerMenu {
    public static final int SELECT_PLATFORM = 0;
    public static final int TOGGLE_PROJECTION = 1;
    public static final int PLACE_PLATFORM = 2;
    public static final int SELECT_ENERGY_HUB = 3;
    public static final int TOGGLE_ENERGY_PROJECTION = 4;
    public static final int PLACE_ENERGY_HUB = 5;

    private final MultiblockDisplayBlockEntity display;
    private final Player viewer;
    private final DataSlot flags = DataSlot.standalone();

    public MultiblockDisplayMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public MultiblockDisplayMenu(int id, Inventory inventory, MultiblockDisplayBlockEntity display) {
        super(ModMenus.AE_MULTIBLOCK_DISPLAY.get(), id);
        this.display = display;
        viewer = inventory.player;
        addDataSlot(flags);
        updateFlags();
    }

    @Override public boolean stillValid(Player player) {
        return display == null ? player.level().isClientSide
                : display.canOpenSetup() && display.canAccess(player);
    }

    public boolean selected() { return (flags.get() & 1) != 0; }
    public boolean projectionEnabled() { return (flags.get() & 2) != 0; }
    public boolean energyHubSelected() { return (flags.get() & 4) != 0; }
    public boolean energyHubLocked() { return (flags.get() & 8) != 0; }

    private void updateFlags() {
        if (display == null) return;
        boolean locked = !EnergyHubOperations.maySelect(display, viewer.getUUID());
        boolean selected = display.selected() && (!display.energyHubSelected() || !locked && display.hasEnergySelection(viewer));
        flags.set((selected ? 1 : 0) | (display.projectionEnabled() ? 2 : 0)
                | (selected && display.energyHubSelected() ? 4 : 0) | (locked ? 8 : 0));
    }

    @Override public void broadcastChanges() {
        updateFlags();
        super.broadcastChanges();
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (display == null || player.level().isClientSide || player.containerMenu != this || !stillValid(player)
                || !player.level().mayInteract(player, display.getBlockPos())) return false;
        if (button >= SELECT_ENERGY_HUB && button <= PLACE_ENERGY_HUB && !EnergyHubOperations.maySelect(display, player.getUUID())) return false;
        if (button == SELECT_PLATFORM || button == SELECT_ENERGY_HUB) {
            if (!display.toggleSelected(button == SELECT_ENERGY_HUB, player.getUUID())) return false;
        }
        else if (!display.selected()) return false;
        else if (display.energyHubSelected() && !display.hasEnergySelection(player)) return false;
        else if (button == TOGGLE_PROJECTION || button == TOGGLE_ENERGY_PROJECTION) {
            if (display.energyHubSelected() != (button == TOGGLE_ENERGY_PROJECTION)) return false;
            display.toggleProjection();
        } else if (button == PLACE_PLATFORM || button == PLACE_ENERGY_HUB) {
            if (display.energyHubSelected() != (button == PLACE_ENERGY_HUB)) return false;
            try {
                if (display.energyHubSelected()) EnergyHubOperations.place(display, player);
                else MysticProjectionOperations.place(display, player);
            } finally {
                player.closeContainer();
            }
            return true;
        } else return false;
        broadcastChanges();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
