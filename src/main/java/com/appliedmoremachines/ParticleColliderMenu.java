package com.appliedmoremachines;

import com.appliedmoremachines.grower.TimeCrystalGrowerItems;
import com.appliedmoremachines.production.MachineUpgradeRules;
import java.util.Optional;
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
import static com.appliedmoremachines.ParticleColliderBlockEntity.*;

public final class ParticleColliderMenu extends AbstractContainerMenu {
    public static final int INPUT_X = 39, FIRST_Y = 31, SECOND_Y = 55, OUTPUT_X = 121, OUTPUT_Y = 43;
    public static final int FIRST_PLAYER=SIZE, END_PLAYER=SIZE+36;
    private final Container machine;
    private final Inventory playerInventory;
    private final ContainerData data;
    public ParticleColliderMenu(int id,Inventory inventory) { this(id,inventory,new SimpleContainer(SIZE)); }
    public ParticleColliderMenu(int id,Inventory inventory,Container machine) {
        super(ModMenus.AE_PARTICLE_COLLIDER.get(),id);
        this.machine=machine; playerInventory=inventory;
        data=machine instanceof ParticleColliderBlockEntity be?new ContainerData() {
            @Override public int get(int i) { return switch(i) {
                case 0->be.progress(); case 1->be.locked()?1:0; case 2->be.online()?1:0;
                case 3->(int)be.storedAE()&65535; case 4->(int)be.storedAE()>>>16; default->0;
            }; }
            @Override public void set(int i,int v) { }
            @Override public int getCount() { return 5; }
        }:new SimpleContainerData(5);
        addDataSlots(data);
        addSlot(new MachineSlot(0,INPUT_X,FIRST_Y)); addSlot(new MachineSlot(1,INPUT_X,SECOND_Y));
        addSlot(new MachineSlot(OUTPUT,OUTPUT_X,OUTPUT_Y));
        for (int i=UPGRADE;i<SIZE;i++) addSlot(new MachineSlot(i,180,5+(i-UPGRADE)*18));
        for (int i=0;i<27;i++) addSlot(new Slot(inventory,9+i,8+i%9*18,100+i/9*18));
        for (int i=0;i<9;i++) addSlot(new Slot(inventory,i,8+i*18,158));
    }
    public float progress() { return data.get(0)/1000F; }
    public boolean online() { return data.get(2)!=0; }
    public int storedAE() { return (data.get(3)&65535) | (data.get(4)&65535)<<16; }
    public static String target() { return TARGET; }
    @Override public boolean stillValid(Player player) { return machine.stillValid(player); }

    private final class MachineSlot extends Slot {
        private final int index;
        MachineSlot(int index,int x,int y) { super(machine,index,x,y); this.index=index; }
        @Override public boolean isActive() { return index<UPGRADE || MachineUpgradeRules.speedAvailable(playerInventory.player.level(),TARGET); }
        @Override public boolean mayPlace(ItemStack stack) {
            if (!isActive() || index==OUTPUT || index<OUTPUT && data.get(1)!=0) return false;
            if (index>=UPGRADE) return TimeCrystalGrowerItems.speedSteps(stack)>0 && MachineUpgradeRules.allowed(playerInventory.player.level(),TARGET,stack);
            return !(machine instanceof ParticleColliderBlockEntity) || machine.canPlaceItem(index,stack);
        }
        @Override public boolean mayPickup(Player player) { return isActive() && (index>=OUTPUT || data.get(1)==0); }
        @Override public int getMaxStackSize() { return index>=UPGRADE?1:64; }
        @Override public ItemStack remove(int count) { return super.remove(Math.min(count,getItem().getMaxStackSize())); }
        @Override public Optional<ItemStack> tryRemove(int amount,int limit,Player player) {
            if (index!=OUTPUT) return super.tryRemove(amount,limit,player);
            if (amount<=0 || limit<=0 || !mayPickup(player)) return Optional.empty();
            var stack=remove(Math.min(amount,limit));
            return stack.isEmpty()?Optional.empty():Optional.of(stack);
        }
    }

    @Override public void clicked(int index,int button,ClickType type,Player player) {
        if (index>=0 && index<SIZE && type==ClickType.CLONE) return;
        if (index==OUTPUT && type==ClickType.SWAP) {
            if ((button>=0 && button<9 || button==40) && playerInventory.getItem(button).isEmpty()) {
                var taken=getSlot(OUTPUT).safeTake(64,64,player);
                if (!taken.isEmpty()) playerInventory.setItem(button,taken);
            }
            return;
        }
        super.clicked(index,button,type,player);
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (index<0 || index>=slots.size()) return ItemStack.EMPTY;
        var slot=slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack=slot.getItem();
        if (index==OUTPUT) {
            var part=stack.copyWithCount(Math.min(stack.getCount(),stack.getMaxStackSize()));
            int before=part.getCount();
            if (!moveItemStackTo(part,FIRST_PLAYER,END_PLAYER,true)) return ItemStack.EMPTY;
            return slot.safeTake(before-part.getCount(),before-part.getCount(),player);
        }
        var original=stack.copy();
        if (index<SIZE) {
            if (!moveItemStackTo(stack,FIRST_PLAYER,END_PLAYER,true)) return ItemStack.EMPTY;
        } else {
            boolean moved=false;
            if (TimeCrystalGrowerItems.speedSteps(stack)>0) moved=moveItemStackTo(stack,UPGRADE,SIZE,false);
            else if (data.get(1)==0) for (int input=0;input<OUTPUT && !stack.isEmpty();input++) {
                var destination=slots.get(input);
                if (!destination.mayPlace(stack)) continue;
                var present=destination.getItem();
                if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(stack,present)) continue;
                int count=Math.min(stack.getCount(),stack.getMaxStackSize()-present.getCount());
                if (count<=0) continue;
                destination.setByPlayer(stack.copyWithCount(present.getCount()+count)); stack.shrink(count); moved=true;
            }
            if (!moved && !(index<FIRST_PLAYER+27?moveItemStackTo(stack,FIRST_PLAYER+27,END_PLAYER,false)
                    :moveItemStackTo(stack,FIRST_PLAYER,FIRST_PLAYER+27,false))) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        return original;
    }
}
