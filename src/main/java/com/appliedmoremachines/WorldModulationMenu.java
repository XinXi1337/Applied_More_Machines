package com.appliedmoremachines;

import com.appliedmoremachines.world.WorldModulation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class WorldModulationMenu extends AbstractContainerMenu {
    private final Container container;
    private final ServerLevel overworld;
    private final DataSlot selected = DataSlot.standalone();

    public WorldModulationMenu(int id, Inventory inventory) { this(id, inventory, new SimpleContainer(2)); }

    WorldModulationMenu(int id, Inventory inventory, Container container) {
        super(ModMenus.AE_WORLD_MODULATION.get(), id);
        this.container = container;
        overworld = inventory.player instanceof ServerPlayer player ? player.serverLevel().getServer().overworld() : null;
        addDataSlot(selected);
        refreshSelection();
        addSlot(machineSlot(container, 0, 14));
        addSlot(machineSlot(container, 1, 41));
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, i + 9, 8 + i % 9 * 18, 100 + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, 8 + 18 * i, 158));
    }

    private static Slot machineSlot(Container container, int index, int y) {
        return new Slot(container, index, 80, y) {
            @Override public boolean mayPlace(ItemStack stack) { return WorldModulationBlockEntity.accepts(index, stack); }
        };
    }

    private void refreshSelection() {
        var data = overworld == null ? null : WorldModulation.get(overworld);
        if (data != null) selected.set(data.selection());
    }
    public boolean selected(WorldModulation.Mode mode) { return (selected.get() & (1 << mode.ordinal())) != 0; }
    @Override public void broadcastChanges() { refreshSelection(); super.broadcastChanges(); }
    @Override public boolean stillValid(Player player) {
        return container instanceof WorldModulationBlockEntity machine ? machine.mayConfigure(player) : player.level().isClientSide;
    }
    @Override public boolean clickMenuButton(Player player, int button) {
        var mode = WorldModulation.Mode.byButton(button);
        if (mode == null || overworld == null || player.containerMenu != this || !stillValid(player)
                || !(container instanceof WorldModulationBlockEntity machine)) return false;
        var data = WorldModulation.get(overworld);
        if (data == null || !machine.authorizeControl((data.selection() & (1 << button)) != 0)) return false;
        data.toggle(overworld, mode);
        broadcastChanges();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = getSlot(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var original = stack.copy();
        boolean moved;
        if (index < 2) moved = moveItemStackTo(stack, 2, 38, true);
        else {
            moved = moveItemStackTo(stack, 0, 2, false);
            if (!moved) moved = index < 29 ? moveItemStackTo(stack, 29, 38, false) : moveItemStackTo(stack, 2, 29, false);
        }
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }
}
