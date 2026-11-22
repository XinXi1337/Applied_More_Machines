package com.appliedmoremachines;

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

import static com.appliedmoremachines.SalvagingTableBlockEntity.SIZE;

public final class SalvagingTableMenu extends AbstractContainerMenu {
    public static final int PLAYER_START=18, HOTBAR_START=45, PLAYER_END=54;
    public static final int DATA_COUNT = 6, MAIN_PAGE = 100, CONFIG_PAGE = 101;

    private final Container machine;
    private final ContainerData data;
    private boolean configurationOpen;
    private boolean own;
    public boolean allowsInput(){return data.get(5)!=0;}
    public boolean owns(){return own;}
    public boolean option(int i){return data.get(i+2)!=0;}

    public SalvagingTableMenu(int id, Inventory inventory) { this(id, inventory, new SimpleContainer(SIZE)); }

    public SalvagingTableMenu(int id, Inventory inventory, Container machine) {
        super(ModMenus.AE_SALVAGING_TABLE.get(), id);
        this.machine = machine;
        data = machine instanceof SalvagingTableBlockEntity grower ? grower.getSettings() : new SimpleContainerData(DATA_COUNT);
        checkContainerSize(machine, SIZE);
        checkContainerDataCount(data, DATA_COUNT);
        addDataSlots(data);
        addDataSlot(new net.minecraft.world.inventory.DataSlot(){
            private int local;
            public int get(){return machine instanceof SalvagingTableBlockEntity be?(be.owns(inventory.player)?1:0):local;}
            public void set(int v){local=v;own=v!=0;}
        });
        for(int i=0;i<12;i++)addSlot(new PageSlot(machine,i,16+18*(i%4),11+18*(i/4)));
        for(int i=0;i<6;i++)addSlot(new PageSlot(machine,i+12,126+18*(i%2),11+18*(i/2)){
            @Override public boolean mayPlace(ItemStack stack){return false;}
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) addSlot(new PageSlot(inventory, col + row * 9 + 9, 8 + col * 18, 100 + row * 18));
        }
        for (int col = 0; col < 9; col++) addSlot(new PageSlot(inventory, col, 8 + col * 18, 158));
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
    public void setConfigurationOpen(boolean open) { configurationOpen = open; }

    @Override public boolean stillValid(Player player) { return machine.stillValid(player); }

    @Override public void broadcastChanges() {
        if (!autoExport()) configurationOpen = false;
        super.broadcastChanges();
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (player.level().isClientSide || player.isSpectator() || player.containerMenu != this || !stillValid(player)) return false;
        if(id>=110&&id<=114){
            if(configurationOpen||!getCarried().isEmpty()||!(machine instanceof SalvagingTableBlockEntity be)||!(player instanceof net.minecraft.server.level.ServerPlayer sp))return false;
            boolean changed=be.action(sp,id);broadcastChanges();return changed;
        }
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
        } else if (!AltarTransfers.move(stack, slots.subList(0,12))) {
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
        if(configurationOpen)return;
        super.clicked(index, button, type, player);
    }

    @Override public boolean canDragTo(Slot slot) { return slot.isActive() && super.canDragTo(slot); }
    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.isActive() && super.canTakeItemForPickAll(stack, slot);
    }
    @Override public void removed(Player player) { super.removed(player); machine.stopOpen(player); }
}
