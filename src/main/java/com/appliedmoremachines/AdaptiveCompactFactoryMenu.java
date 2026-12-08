package com.appliedmoremachines;

import com.appliedmoremachines.adaptive.*;
import com.appliedmoremachines.production.*;
import com.appliedmoremachines.processing.AltarTransfers;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.Container;
import net.neoforged.neoforge.fluids.*;

public final class AdaptiveCompactFactoryMenu extends AbstractContainerMenu {
    public static final int MAIN_PAGE=100,CONFIG_PAGE=101,DECRYPT=140,TESLA_AUTO_PULL=141;
    public static final int CATALYZER_MODE=142,CATALYZER_OPEN=143,CATALYZER_CLOSE=144,CATALYZER_DIRECT=145,CATALYZER_CHOICE=256;
    private static final ResourceLocation OH_SO_COMPACT = ResourceLocation.parse("ae2mm:oh_so_compact");
    private static final int LONG_WORDS=4, TESLA_HIGH_VOLTAGE=0, TESLA_EXTREME_HIGH_VOLTAGE=4, TESLA_STORED_FE=8;
    public final AdaptiveCompactFactoryBlockEntity machine;
    private final Player viewer;
    private final ContainerData data;
    private final ContainerData teslaData=new SimpleContainerData(3*LONG_WORDS);
    private final ContainerData catalyzerData=new SimpleContainerData(2);
    private List<ItemStack> catalyzerChoices=List.of();
    private boolean selectorOpen;
    private final boolean clientSide;
    private boolean configurationOpen;
    private final int teslaInputSlot,teslaMatrixSlot,simulationInputStart,simulationMatrixSlot,catalyzerInputSlot,catalyzerMatrixSlot;
    public final int playerStart,playerEnd,hotbarStart,upgradeStart;
    public AdaptiveCompactFactoryMenu(int id,Inventory inventory,AdaptiveCompactFactoryBlockEntity machine){
        super(ModMenus.AE_ADAPTIVE_COMPACT_FACTORY.get(),id);this.machine=machine;
        viewer = inventory.player;
        clientSide=inventory.player.level().isClientSide;
        data=clientSide?new SimpleContainerData(machine.getSettings().getCount()):machine.getSettings();
        refreshTeslaTelemetry();
        addDataSlots(data);addDataSlots(teslaData);addDataSlots(catalyzerData);refreshCatalyzerSettings();
        addSlot(new FactorySlot(machine,AdaptiveCompactFactoryBlockEntity.MACHINE,151,7,null){
            @Override public boolean mayPickup(Player player){return isActive()&&player!=null&&machine.canRemoveMachine(player);}
            @Override public boolean mayPlace(ItemStack stack){return isActive()&&AdaptiveCompactFactoryBlockEntity.acceptsMachine(stack)&&(!machineLocked()||ItemStack.isSameItemSameComponents(getItem(),stack));}
            @Override public int getMaxStackSize(){return hasItem()?AdaptiveCompactFactoryBlockEntity.machineLimit(getItem()):8;}
            @Override public int getMaxStackSize(ItemStack stack){return AdaptiveCompactFactoryBlockEntity.machineLimit(stack);}
            @Override public Optional<ItemStack> tryRemove(int amount,int max,Player player){
                if (!machine.evacuateForMachineRemoval(player)) return Optional.empty();
                return super.tryRemove(amount,max,player);
            }
        });
        // Fixed vanilla coordinates, with only the current machine's slots active.
        for(var kind:AdaptiveKind.values())if(kind!=AdaptiveKind.NONE&&kind!=AdaptiveKind.TESLA&&kind!=AdaptiveKind.SIMULATION&&!kind.isCatalyzer()&&!kind.isSelf()&&kind.layout()==kind){
            for(int i=0;i<kind.inputs;i++)addSlot(new FactorySlot(machine,i,kind.inputX(i),kind.inputY(i),kind));
            if(kind!=AdaptiveKind.TESLA)addSlot(new FactorySlot(machine,AdaptiveCompactFactoryBlockEntity.OUTPUT,kind.outputX+1,49,kind){
                @Override public boolean mayPlace(ItemStack stack){
                    return isActive() && machine.kind().isFake() && FakeRecipes.isOutput(machine.getLevel(), machine.kind().fakeTier(), stack);
                }
                @Override public int getMaxStackSize(){return machine.kind().isFake()?64:super.getMaxStackSize();}
                @Override public int getMaxStackSize(ItemStack stack){
                    return machine.kind().isFake()?Math.min(64,stack.getMaxStackSize()):super.getMaxStackSize(stack);
                }
            });
        }
        addSlot(matrixSlot(98,67,AdaptiveKind.OVERLOAD));
        playerStart=slots.size();
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new FactorySlot(inventory,col+row*9+9,8+col*18,100+row*18,null));
        hotbarStart=slots.size();for(int col=0;col<9;col++)addSlot(new FactorySlot(inventory,col,8+col*18,158,null));playerEnd=slots.size();upgradeStart=slots.size();
        for(int i=0;i<4;i++)addSlot(new FactorySlot(machine,AdaptiveCompactFactoryBlockEntity.UPGRADE+i,180,5+i*18,null){
            @Override public boolean isActive() { return super.isActive() && MachineUpgradeRules.speedAvailable(inventory.player.level(), "ae2mm:ae_adaptive_compact_factory"); }
            @Override public boolean mayPlace(ItemStack stack){return MachineUpgradeRules.allowed(inventory.player.level(), "ae2mm:ae_adaptive_compact_factory", stack) && isActive() && machine.canPlaceItem(getContainerSlot(), stack);}
            @Override public int getMaxStackSize(){return 1;}
            @Override public int getMaxStackSize(ItemStack stack){return 1;}
        });
        if(MultiplicationUpgrade.enabled())addSlot(new MultiplicationSlot(machine,180,77,()->!configurationOpen, inventory.player.level(), "ae2mm:ae_adaptive_compact_factory"));
        // Append optional layouts so existing machine, player and upgrade indices stay stable.
        teslaInputSlot=slots.size();addSlot(new FactorySlot(machine,0,80,42,AdaptiveKind.TESLA));
        teslaMatrixSlot=slots.size();addSlot(matrixSlot(80,67,AdaptiveKind.TESLA));
        var room = AdaptiveKind.SIMULATION;
        simulationInputStart = slots.size();
        for (int i = 0; i < room.inputs; i++) addSlot(new FactorySlot(machine, i, room.inputX(i), room.inputY(i), room));
        addSlot(new FactorySlot(machine, AdaptiveCompactFactoryBlockEntity.OUTPUT, room.outputX+1, 49, room) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        });
        simulationMatrixSlot = slots.size();
        addSlot(matrixSlot(80, 67, room));
        var catalyzer = AdaptiveKind.CATALYZER;
        catalyzerInputSlot = slots.size();
        addSlot(new FactorySlot(machine, 0, 64, 26, catalyzer) {
            @Override public boolean mayPlace(ItemStack stack) { return isActive() && machine.canPlaceItem(0, stack); }
        });
        addSlot(new FactorySlot(machine, AdaptiveCompactFactoryBlockEntity.OUTPUT, 112, 26, catalyzer) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        });
        catalyzerMatrixSlot = slots.size();
        addSlot(matrixSlot(88, 55, catalyzer));
        machine.startOpen(inventory.player);
    }
    private Slot matrixSlot(int x,int y,AdaptiveKind variant){return new FactorySlot(machine,AdaptiveCompactFactoryBlockEntity.MATRIX,x,y,variant){
        @Override public boolean mayPickup(Player player){return isActive()&&!matrixLocked();}
        @Override public boolean mayPlace(ItemStack stack){return isActive()&&!matrixLocked()&&AdaptiveCompactFactoryBlockEntity.matrix(stack);}
        @Override public int getMaxStackSize(){return variant==AdaptiveKind.OVERLOAD?32:1;}
        @Override public int getMaxStackSize(ItemStack stack){return getMaxStackSize();}
    };}
    private class FactorySlot extends Slot{
        private final AdaptiveKind variant;
        FactorySlot(Container container,int index,int x,int y,AdaptiveKind variant){super(container,index,x,y);this.variant=variant;}
        @Override public boolean isActive(){return !configurationOpen&&!catalyzerSelectorOpen()&&(variant==null||!kind().isFusion()&&kind().layout()==variant);}
        @Override public boolean mayPickup(Player player){return isActive();}
        @Override public boolean mayPlace(ItemStack stack){return isActive()&&super.mayPlace(stack);}
        @Override public int getMaxStackSize(){return container==machine?131072:64;}
        @Override public int getMaxStackSize(ItemStack stack){return container==machine?machine.slotLimit(getContainerSlot(),stack):stack.getMaxStackSize();}
        @Override public ItemStack safeInsert(ItemStack stack,int amount){
            if(amount<=0||!getItem().isEmpty()&&getItem().getCount()>=getMaxStackSize(stack))return stack;
            return super.safeInsert(stack,amount);
        }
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
    public boolean canDecrypt(){return researchMode()&&!researchRunning()&&researchTicks()<ResearchNoteDecoder.DURATION&&networkOnline();}
    public boolean researchComplete(){return researchMode()&&researchTicks()==ResearchNoteDecoder.DURATION;}
    public List<ItemStack> researchMaterials(){return machine.research().revealed(researchTicks());}
    public boolean machineLocked(){return data.get(4)!=0;}
    public boolean matrixLocked(){return kind()==AdaptiveKind.OVERLOAD&&data.get(10)!=0;}
    public boolean supportsOutputConfiguration(){return kind()!=AdaptiveKind.TESLA&&!kind().isSelf();}
    public boolean autoExport(){return data.get(0)!=0;}
    public boolean teslaAutoPull(){return data.get(9)!=0;}
    public boolean catalyzerDust() { return (catalyzerData.get(0) & 1) != 0; }
    public boolean catalyzerDirect() { return (catalyzerData.get(0) & 2) != 0; }
    public boolean catalyzerPassive() { return (catalyzerData.get(0) & 4) != 0; }
    public boolean catalyzerSelectorOpen() { return kind().isCatalyzer() && (clientSide ? (catalyzerData.get(0) & 8) != 0 : selectorOpen); }
    public int catalyzerSelectedIndex() { return catalyzerData.get(1) - 1; }
    public List<ItemStack> catalyzerChoices() { return catalyzerChoices; }
    public void receiveCatalyzerChoices(List<ItemStack> choices) { if (clientSide) catalyzerChoices = List.copyOf(choices); }

    private void refreshCatalyzerSettings() {
        if (clientSide) return;
        if (!kind().isCatalyzer()) selectorOpen = false;
        var selection = machine.catalyzerSelection();
        int selected = 0;
        if (selectorOpen && !selection.isEmpty()) {
            for (int i = 0; i < catalyzerChoices.size(); i++) {
                if (ItemStack.isSameItemSameComponents(selection, catalyzerChoices.get(i))) { selected = i + 1; break; }
            }
        }
        catalyzerData.set(0, (machine.catalyzerDust() ? 1 : 0) | (machine.catalyzerDirect() ? 2 : 0)
                | (selection.isEmpty() ? 0 : 4) | (selectorOpen ? 8 : 0));
        catalyzerData.set(1, selected);
    }
    public boolean teslaExtremeMode(){return kind()==AdaptiveKind.TESLA&&AdaptiveCompactFactoryBlockEntity.matrix(machine.getItem(AdaptiveCompactFactoryBlockEntity.MATRIX));}
    public boolean networkOnline(){return data.get(8)!=0;}
    public long teslaHighVoltage(){return teslaLong(TESLA_HIGH_VOLTAGE);}
    public long teslaExtremeHighVoltage(){return teslaLong(TESLA_EXTREME_HIGH_VOLTAGE);}
    public long teslaStoredFe(){return teslaLong(TESLA_STORED_FE);}
    public int teslaDustCount(){var stack=machine.getItem(0);return TeslaCoilNative.isDust(stack)?stack.getCount():0;}
    private long teslaLong(int start){
        long value=0;
        for(int i=0;i<LONG_WORDS;i++)value|=(teslaData.get(start+i)&0xffffL)<<(i*16);
        return value;
    }
    private void setTeslaLong(int start,long value){
        for(int i=0;i<LONG_WORDS;i++)teslaData.set(start+i,(int)(value>>>(i*16))&0xffff);
    }
    private void refreshTeslaTelemetry(){
        if(clientSide)return;
        if(kind().isTesla()){
            var telemetry=machine.teslaTelemetry();
            setTeslaLong(TESLA_HIGH_VOLTAGE,telemetry.highVoltage());
            setTeslaLong(TESLA_EXTREME_HIGH_VOLTAGE,telemetry.extremeHighVoltage());
            setTeslaLong(TESLA_STORED_FE,telemetry.storedFe());
        }else if(teslaLong(TESLA_HIGH_VOLTAGE)!=0||teslaLong(TESLA_EXTREME_HIGH_VOLTAGE)!=0||teslaLong(TESLA_STORED_FE)!=0){
            for(int i=0;i<teslaData.getCount();i++)teslaData.set(i,0);
        }
    }
    public boolean isOutputSideEnabled(InfusionOutputSide side){return (data.get(1)&side.mask())!=0;}
    public void setConfigurationOpen(boolean open){configurationOpen=open;}
    public double progress(){return data.get(3)>0?Math.clamp((double)data.get(2)/data.get(3),0,1):0;}
    public FluidStack fluid(int tank){return machine.tankContents(tank);}
    public int amount(int tank){return fluid(tank).getAmount();}
    public int capacity(){return machine.capacity();}
    @Override public boolean stillValid(Player player){return machine.stillValid(player);}
    private Slot fakeOutputSlot(){
        return slots.stream().filter(slot -> slot.container == machine
                && slot.getContainerSlot() == AdaptiveCompactFactoryBlockEntity.OUTPUT
                && slot.isActive()).findFirst().orElse(null);
    }
    @Override public void broadcastChanges() {
        if (!autoExport() || !supportsOutputConfiguration()) configurationOpen = false;
        refreshTeslaTelemetry(); refreshCatalyzerSettings(); super.broadcastChanges();
        if (!clientSide && kind().isFusion() && getCarried().isEmpty()
                && viewer instanceof net.minecraft.server.level.ServerPlayer player
                && player.containerMenu == this && stillValid(player)) machine.openMachineMenu(player);
    }
    @Override public boolean clickMenuButton(Player player,int id){
        if(player.level().isClientSide||player.isSpectator()||player.containerMenu!=this||!stillValid(player))return false;
        if (selectorOpen) {
            if (id == CATALYZER_CLOSE) selectorOpen = false;
            else {
                int choice = id - CATALYZER_CHOICE;
                if (id < CATALYZER_CHOICE || choice >= catalyzerChoices.size() || !kind().isCatalyzer() || !getCarried().isEmpty()) return false;
                var stack = catalyzerChoices.get(choice);
                if (!CrystalCatalyzerRecipes.known(player.level(), stack)) return false;
                selectorOpen = ItemStack.isSameItemSameComponents(machine.catalyzerSelection(), stack);
                machine.selectCatalyzer(stack);
                if (!selectorOpen && player instanceof net.minecraft.server.level.ServerPlayer server && machine.orderCatalyzerFill(server)) return true;
            }
        } else if (id == CATALYZER_MODE || id == CATALYZER_OPEN || id == CATALYZER_DIRECT) {
            if (configurationOpen || !kind().isCatalyzer() || !getCarried().isEmpty()) return false;
            if (id == CATALYZER_MODE) machine.toggleCatalyzerMode();
            else if (id == CATALYZER_DIRECT) machine.toggleCatalyzerDirect();
            else if (player instanceof net.minecraft.server.level.ServerPlayer server) {
                catalyzerChoices = CrystalCatalyzerRecipes.choices(player.level());
                if (catalyzerChoices.size() > CatalyzerSelectionPacket.MAX_CHOICES) return false;
                selectorOpen = true;
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(server, new CatalyzerSelectionPacket(containerId, catalyzerChoices));
            } else return false;
        } else if(id==MAIN_PAGE||id==CONFIG_PAGE){if(id==CONFIG_PAGE&&(!autoExport()||!supportsOutputConfiguration()))return false;configurationOpen=id==CONFIG_PAGE;}
        else if(id==0){if(!supportsOutputConfiguration())return false;data.set(0,autoExport()?0:1);if(!autoExport())configurationOpen=false;}
        else if(id>=1&&id<=6){if(!configurationOpen||!autoExport()||!supportsOutputConfiguration())return false;data.set(1,data.get(1)^InfusionOutputSide.fromButtonId(id).mask());}
        else if(id==DECRYPT){
            if(configurationOpen||!getCarried().isEmpty()||!machine.startResearch())return false;
        }else if(id==TESLA_AUTO_PULL){
            if(configurationOpen||kind()!=AdaptiveKind.TESLA||teslaExtremeMode()||!getCarried().isEmpty())return false;
            data.set(9,teslaAutoPull()?0:1);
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
        if(configurationOpen||catalyzerSelectorOpen())return ItemStack.EMPTY;
        ItemStack multiplication=MultiplicationMenus.quickMove(this,player,index);if(multiplication!=null)return multiplication;
        if(index<0||index>=slots.size())return ItemStack.EMPTY;
        Slot slot=slots.get(index);if(!slot.isActive()||!slot.hasItem()||!slot.mayPickup(player))return ItemStack.EMPTY;
        if(index==0&&(kind().isFusion()&&!machine.canFitFusionMachineAfterEvacuation(player)
                ||!machine.evacuateForMachineRemoval(player)))return ItemStack.EMPTY;
        var stack=slot.getItem();var before=stack.copy();
        if(index<playerStart||index>=playerEnd)AltarTransfers.move(stack,slots.subList(playerStart,playerEnd).reversed());
        else if(AdaptiveCompactFactoryBlockEntity.acceptsMachine(stack))AltarTransfers.move(stack,List.of(slots.getFirst()));
        else if(AdaptiveCompactFactoryBlockEntity.card(stack)>0)AltarTransfers.move(stack,slots.subList(upgradeStart,upgradeStart+4));
        else if(AdaptiveCompactFactoryBlockEntity.matrix(stack)&&(kind()==AdaptiveKind.OVERLOAD||kind()==AdaptiveKind.TESLA))AltarTransfers.move(stack,List.of(slots.get(kind()==AdaptiveKind.TESLA?teslaMatrixSlot:playerStart-1)));
        else if(kind().isFake()&&FakeRecipes.isOutput(machine.getLevel(),kind().fakeTier(),stack)
                && !(kind() == AdaptiveKind.REAL && machine.getItem(AdaptiveCompactFactoryBlockEntity.OUTPUT).isEmpty()
                && machine.tankContents(0).is(net.minecraft.world.level.material.Fluids.WATER)
                && FakeRecipes.isCorrosionInput(machine.getLevel(), stack))){
            var output=fakeOutputSlot();
            if(output==null||!AltarTransfers.move(stack,List.of(output)))
                AltarTransfers.move(stack,index<hotbarStart?slots.subList(hotbarStart,playerEnd):slots.subList(playerStart,hotbarStart));
        }
        else if(kind()==AdaptiveKind.SIMULATION){
            var targets=AdaptiveCompactFactoryBlockEntity.matrix(stack)?List.of(slots.get(simulationMatrixSlot)):
                    slots.subList(simulationInputStart,simulationInputStart+kind().inputs);
            if(!AltarTransfers.move(stack,targets))AltarTransfers.move(stack,index<hotbarStart?slots.subList(hotbarStart,playerEnd):slots.subList(playerStart,hotbarStart));
        }
        else if(kind()==AdaptiveKind.TESLA){if(!AltarTransfers.move(stack,List.of(slots.get(teslaInputSlot))))AltarTransfers.move(stack,index<hotbarStart?slots.subList(hotbarStart,playerEnd):slots.subList(playerStart,hotbarStart));}
        else if (kind().isCatalyzer()) {
            var target = slots.get(AdaptiveCompactFactoryBlockEntity.matrix(stack) ? catalyzerMatrixSlot : catalyzerInputSlot);
            if (!AltarTransfers.move(stack, List.of(target))) AltarTransfers.move(stack,index<hotbarStart?slots.subList(hotbarStart,playerEnd):slots.subList(playerStart,hotbarStart));
        }
        else if(!AltarTransfers.move(stack,slots.subList(1,playerStart-1)))AltarTransfers.move(stack,index<hotbarStart?slots.subList(hotbarStart,playerEnd):slots.subList(playerStart,hotbarStart));
        if(stack.getCount()==before.getCount())return ItemStack.EMPTY;
        slot.setByPlayer(stack.isEmpty()?ItemStack.EMPTY:stack);slot.onTake(player,stack);return before;
    }
    @Override public void clicked(int index,int button,ClickType type,Player player){
        if(configurationOpen||catalyzerSelectorOpen()||index>=0&&index<slots.size()&&!slots.get(index).isActive())return;
        // Vanilla SWAP assumes a native-sized stack. Never put an expanded stack in a hotbar/offhand slot.
        if((type==ClickType.SWAP||type==ClickType.CLONE)&&index>=0&&index<slots.size()){
            Slot slot=slots.get(index);var stack=slot.getItem();
            if(type==ClickType.CLONE&&stack.getCount()>stack.getMaxStackSize())return;
            if(stack.getCount()>stack.getMaxStackSize()){
                if((button>=0&&button<9||button==Inventory.SLOT_OFFHAND)&&slot.mayPickup(player)&&player.getInventory().getItem(button).isEmpty()){
                    var taken=slot.remove(stack.getMaxStackSize());player.getInventory().setItem(button,taken);slot.onTake(player,taken);
                }return;
            }
            if(index==0&&!machine.evacuateForMachineRemoval(player))return;
        }
        boolean watchAdvancement = player instanceof ServerPlayer && player.containerMenu == this && !player.isSpectator()
                && !hasFullSelfStack(machine.getItem(AdaptiveCompactFactoryBlockEntity.MACHINE));
        super.clicked(index,button,type,player);
        if (watchAdvancement && player instanceof ServerPlayer actor
                && hasFullSelfStack(machine.getItem(AdaptiveCompactFactoryBlockEntity.MACHINE))) {
            var advancement = actor.server.getAdvancements().get(OH_SO_COMPACT);
            if (advancement != null) actor.getAdvancements().award(advancement, "fill_factory");
        }
    }
    static boolean hasFullSelfStack(ItemStack stack) {
        return stack.getCount() == 8 && stack.is(ModBlocks.AE_ADAPTIVE_COMPACT_FACTORY_ITEM.get());
    }
    @Override public boolean canDragTo(Slot slot){return slot.isActive()&&super.canDragTo(slot);}
    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot){return slot.isActive()&&slot.mayPickup(null)&&super.canTakeItemForPickAll(stack,slot);}
    @Override public void removed(Player player){super.removed(player);machine.stopOpen(player);}
}
