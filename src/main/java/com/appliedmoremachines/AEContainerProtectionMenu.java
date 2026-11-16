package com.appliedmoremachines;

import com.appliedmoremachines.protection.ProtectionNumbers;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** The apply protocol uses only native, byte-sized inventory button IDs. Draft text is menu-local. */
public final class AEContainerProtectionMenu extends AbstractContainerMenu {
    public static final int DATA_COUNT = 5, PROTECTION = 0, COLLECT = 1, BEGIN = 10, APPLY = 11, DIGIT = 20, SUFFIX = 30;
    private final AEContainerProtectionBlockEntity machine;
    private final ContainerData data;
    private StringBuilder draft;
    private boolean receivedData;
    public AEContainerProtectionMenu(int id, Inventory inventory) { this(id, inventory, null); }
    public AEContainerProtectionMenu(int id, Inventory inventory, AEContainerProtectionBlockEntity machine) {
        super(ModMenus.AE_CONTAINER_PROTECTION.get(), id); this.machine = machine;
        data = machine == null ? new SimpleContainerData(DATA_COUNT) : machine.settings(inventory.player);
        if (machine == null) { data.set(0, 1024); data.set(4, 1); }
        addDataSlots(data);
        for (int row = 0; row < 3; row++) for (int column = 0; column < 9; column++)
            addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, 100 + row * 18));
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 8 + column * 18, 158));
    }
    public long threshold() { long result = 0; for (int i = 0; i < 4; i++) result |= ((long)data.get(i) & 65535) << (16*i); return result; }
    public boolean protection() { return (data.get(4) & 1) != 0; }
    public boolean collect() { return (data.get(4) & 2) != 0; }
    public boolean canEdit() { return (data.get(4) & 4) != 0; }
    public boolean receivedData() { return receivedData; }
    @Override public void setData(int id, int value) { super.setData(id, value); if (id == 4) receivedData = true; }
    @Override public boolean stillValid(Player player) {
        return machine == null || !machine.isRemoved() && machine.getLevel() == player.level()
                && player.canInteractWithBlock(machine.getBlockPos(), 4);
    }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (machine == null || !stillValid(player) || player.containerMenu != this || !machine.canEdit(player)) return false;
        if (id == PROTECTION) { machine.toggleProtection(); return true; }
        if (id == COLLECT) { machine.toggleCollection(); return true; }
        if (id == BEGIN) { draft = new StringBuilder(); return true; }
        if (id == APPLY) {
            if (draft == null) return false;
            var parsed = ProtectionNumbers.parse(draft.toString()); draft = null;
            if (parsed.isEmpty()) return false;
            machine.threshold(parsed.getAsLong()); return true;
        }
        if (draft == null || draft.length() >= 20) { draft = null; return false; }
        if (id >= DIGIT && id < DIGIT + 10) { draft.append((char)('0' + id - DIGIT)); return true; }
        if (id >= SUFFIX && id < SUFFIX + 5) { draft.append("kmgte".charAt(id-SUFFIX)); return true; }
        draft = null; return false;
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index); if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), original = stack.copy();
        if (!(index < 27 ? moveItemStackTo(stack, 27, 36, false) : moveItemStackTo(stack, 0, 27, false))) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged(); slot.onTake(player, stack); return original;
    }
}
