package com.appliedmoremachines;

import com.appliedmoremachines.adaptive.*;
import com.appliedmoremachines.production.*;
import com.appliedmoremachines.processing.AltarTransfers;
import java.util.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.Container;
import net.neoforged.neoforge.fluids.*;

public final class AdaptiveCompactFactoryMenu extends AbstractContainerMenu {
    public static final int MAIN_PAGE=100,CONFIG_PAGE=101,DECRYPT=140;
    public final AdaptiveCompactFactoryBlockEntity machine;
    private final ContainerData data;
    private boolean configurationOpen;
    public final int playerStart,playerEnd,hotbarStart,upgradeStart;
    public AdaptiveCompactFactoryMenu(int id,Inventory inventory,AdaptiveCompactFactoryBlockEntity machine){
        super(ModMenus.AE_ADAPTIVE_COMPACT_FACTORY.get(),id);this.machine=machine;
        data=inventory.player.level().isClientSide?new SimpleContainerData(9):machine.getSettings();addDataSlots(data);
        addSlot(new FactorySlot(machine,AdaptiveCompactFactoryBlockEntity.MACHINE,151,7,null){
            @Override public boolean mayPickup(Player player){return super.mayPickup(player)&&!machineLocked();}
            @Override public boolean mayPlace(ItemStack stack){return isActive()&&AdaptiveCompactFactoryBlockEntity.acceptsMachine(stack)&&(!machineLocked()||ItemStack.isSameItemSameComponents(getItem(),stack));}
            @Override public int getMaxStackSize(){return hasItem()?AdaptiveCompactFactoryBlockEntity.machineLimit(getItem()):8;}
            @Override public int getMaxStackSize(ItemStack stack){return AdaptiveCompactFactoryBlockEntity.machineLimit(stack);}
        });
        // Fixed vanilla coordinates, with only the current machine's slots active.
        for(var kind:AdaptiveKind.values())if(kind!=AdaptiveKind.NONE&&kind.layout()==kind){
            for(int i=0;i<kind.inputs;i++)addSlot(new FactorySlot(machine,i,kind.inputX(i),kind.inputY(i),kind));
            addSlot(new FactorySlot(machine,AdaptiveCompactFactoryBlockEntity.OUTPUT,kind.outputX+1,49,kind){@Override public boolean mayPlace(ItemStack stack){return false;}});
        }
        addSlot(new FactorySlot(machine,AdaptiveCompactFactoryBlockEntity.MATRIX,98,67,AdaptiveKind.OVERLOAD){
            @Override public boolean mayPlace(ItemStack stack){return isActive()&&AdaptiveCompactFactoryBlockEntity.matrix(stack);}
            @Override public int getMaxStackSize(){return 32;}
            @Override public int getMaxStackSize(ItemStack stack){return 32;}
        });
        playerStart=slots.size();
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new FactorySlot(inventory,col+row*9+9,8+col*18,100+row*18,null));
        hotbarStart=slots.size();for(int col=0;col<9;col++)addSlot(new FactorySlot(inventory,col,8+col*18,158,null));playerEnd=slots.size();upgradeStart=slots.size();
        for(int i=0;i<4;i++)addSlot(new FactorySlot(machine,AdaptiveCompactFactoryBlockEntity.UPGRADE+i,180,5+i*18,null){
            @Override public boolean mayPlace(ItemStack stack){return isActive()&&AdaptiveCompactFactoryBlockEntity.card(stack)>0;}
            @Override public int getMaxStackSize(){return 1;}
            @Override public int getMaxStackSize(ItemStack stack){return 1;}
        });
        if(MultiplicationUpgrade.enabled())addSlot(new MultiplicationSlot(machine,180,77,()->!configurationOpen));
        machine.startOpen(inventory.player);
    }
    private class FactorySlot extends Slot{
        private final AdaptiveKind variant;
        FactorySlot(Container container,int index,int x,int y,AdaptiveKind variant){super(container,index,x,y);this.variant=variant;}
        @Override public boolean isActive(){return !configurationOpen&&(variant==null||kind().layout()==variant);}
        @Override public boolean mayPickup(Player player){return isActive();}
        @Override public boolean mayPlace(ItemStack stack){return isActive()&&super.mayPlace(stack);}
        @Override public int getMaxStackSize(){return container==machine?131072:64;}
        @Override public int getMaxStackSize(ItemStack stack){return container==machine?machine.itemLimit(stack):stack.getMaxStackSize();}
        @Override public ItemStack remove(int amount){return super.remove(Math.min(amount,getItem().getMaxStackSize()));}
        @Override public Optional<ItemStack> tryRemove(int amount,int max,Player player){
            if(!mayPickup(player)||amount<=0||max<=0)return Optional.empty();
            var taken=remove(Math.min(amount,Math.min(max,getItem().getMaxStackSize())));
            if(taken.isEmpty())return Optional.empty();
            if(!hasItem())setByPlayer(ItemStack.EMPTY,taken);return Optional.of(taken);
        }
    }
    public AdaptiveKind kind(){return machine.kind();}
    public boolean researchMode(){return machine.research().valid();}
    public int researchTicks(){return Math.clamp(data.get(6),0,ResearchNoteDecoder.DURATION);}
    public boolean researchRunning(){return data.get(7)!=0;}
    public boolean canDecrypt(){return researchMode()&&!researchRunning()&&researchTicks()<ResearchNoteDecoder.DURATION&&data.get(8)!=0;}
    public boolean researchComplete(){return researchMode()&&researchTicks()==ResearchNoteDecoder.DURATION;}
    public List<ItemStack> researchMaterials(){return machine.research().revealed(researchTicks());}
    public boolean machineLocked(){return data.get(4)!=0;}
    public boolean autoExport(){return data.get(0)!=0;}
    public boolean isOutputSideEnabled(InfusionOutputSide side){return (data.get(1)&side.mask())!=0;}
    public void setConfigurationOpen(boolean open){configurationOpen=open;}
    public double progress(){return data.get(3)>0?Math.clamp((double)data.get(2)/data.get(3),0,1):0;}
    public FluidStack fluid(int tank){return machine.tankContents(tank);}
    public int amount(int tank){return fluid(tank).getAmount();}
    public int capacity(){return machine.capacity();}
    @Override public boolean stillValid(Player player){return machine.stillValid(player);}
    @Override public void broadcastChanges(){if(!autoExport())configurationOpen=false;super.broadcastChanges();}
    @Override public boolean clickMenuButton(Player player,int id){
        if(player.level().isClientSide||player.isSpectator()||player.containerMenu!=this||!stillValid(player))return false;
        if(id==MAIN_PAGE||id==CONFIG_PAGE){if(id==CONFIG_PAGE&&!autoExport())return false;configurationOpen=id==CONFIG_PAGE;}
        else if(id==0){data.set(0,autoExport()?0:1);if(!autoExport())configurationOpen=false;}
        else if(id>=1&&id<=6){if(!configurationOpen||!autoExport())return false;data.set(1,data.get(1)^InfusionOutputSide.fromButtonId(id).mask());}
        else if(id==DECRYPT){
            if(configurationOpen||!getCarried().isEmpty()||!machine.startResearch())return false;
        }else if(id==120){
            if(configurationOpen||capacity()==0||getCarried().isEmpty())return false;
            var one=getCarried().copyWithCount(1);
            var action=FluidUtil.tryEmptyContainer(one,machine.getGuiTank(),Integer.MAX_VALUE,player,true);
            if(!action.isSuccess())return false;
            if(getCarried().getCount()==1)setCarried(action.getResult());
            else {getCarried().shrink(1);var remainder=action.getResult();if(!player.getInventory().add(remainder))player.drop(remainder,false);}
        }else if(id==130||id==131){
            if(configurationOpen||!getCarried().isEmpty()||capacity()==0||id==131&&!kind().outputFluid())return false;
            machine.clearTankToNetwork(id-130);
        }else return false;
        broadcastChanges();return true;
    }
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(configurationOpen)return ItemStack.EMPTY;
        ItemStack multiplication=MultiplicationMenus.quickMove(this,player,index);if(multiplication!=null)return multiplication;
        if(index<0||index>=slots.size())return ItemStack.EMPTY;
        Slot slot=slots.get(index);if(!slot.isActive()||!slot.hasItem()||!slot.mayPickup(player))return ItemStack.EMPTY;
        var stack=slot.getItem();var before=stack.copy();
        if(index<playerStart||index>=playerEnd)AltarTransfers.move(stack,slots.subList(playerStart,playerEnd).reversed());
        else if(AdaptiveCompactFactoryBlockEntity.acceptsMachine(stack))AltarTransfers.move(stack,List.of(slots.getFirst()));
        else if(AdaptiveCompactFactoryBlockEntity.card(stack)>0)AltarTransfers.move(stack,slots.subList(upgradeStart,upgradeStart+4));
        else if(AdaptiveCompactFactoryBlockEntity.matrix(stack)&&kind()==AdaptiveKind.OVERLOAD)AltarTransfers.move(stack,List.of(slots.get(playerStart-1)));
        else if(!AltarTransfers.move(stack,slots.subList(1,playerStart-1)))AltarTransfers.move(stack,index<hotbarStart?slots.subList(hotbarStart,playerEnd):slots.subList(playerStart,hotbarStart));
        if(stack.getCount()==before.getCount())return ItemStack.EMPTY;
        slot.setByPlayer(stack.isEmpty()?ItemStack.EMPTY:stack);slot.onTake(player,stack);return before;
    }
    @Override public void clicked(int index,int button,ClickType type,Player player){
        if(configurationOpen||index>=0&&index<slots.size()&&!slots.get(index).isActive())return;
        if(index==0&&machineLocked()){
            if(type!=ClickType.PICKUP&&type!=ClickType.QUICK_CRAFT)return;
            if(getCarried().isEmpty()||!ItemStack.isSameItemSameComponents(getCarried(),slots.getFirst().getItem()))return;
        }
        // Vanilla SWAP assumes a native-sized stack. Never put an expanded stack in a hotbar/offhand slot.
        if(type==ClickType.SWAP&&index>=0&&index<slots.size()){
            Slot slot=slots.get(index);var stack=slot.getItem();
            if(stack.getCount()>stack.getMaxStackSize()){
                if((button>=0&&button<9||button==Inventory.SLOT_OFFHAND)&&slot.mayPickup(player)&&player.getInventory().getItem(button).isEmpty()){
                    var taken=slot.remove(stack.getMaxStackSize());player.getInventory().setItem(button,taken);slot.onTake(player,taken);
                }return;
            }
        }
        super.clicked(index,button,type,player);
    }
    @Override public boolean canDragTo(Slot slot){return slot.isActive()&&super.canDragTo(slot);}
    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot){return slot.isActive()&&slot.mayPickup(null)&&super.canTakeItemForPickAll(stack,slot);}
    @Override public void removed(Player player){super.removed(player);machine.stopOpen(player);}
}
