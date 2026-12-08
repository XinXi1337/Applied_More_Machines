package com.appliedmoremachines;

import com.appliedmoremachines.tower.TowerProcessor;
import com.appliedmoremachines.tower.TowerTaskDisplay;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import appeng.core.definitions.AEItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class ImmersiveTowerMenu extends AbstractContainerMenu {
    public static final int PROJECT=0, PLACE=1, DISMANTLE=2, UPGRADES=4;
    private static final ResourceLocation OVERLOAD=ResourceLocation.parse("ae2cs:overload_card");
    private final Player viewer;
    private TowerTaskDisplay task;
    private TowerProcessor.TaskView sentTask = TowerProcessor.TaskView.EMPTY;
    private final MultiblockDisplayBlockEntity tower;
    private final ContainerData data=new SimpleContainerData(6);

    public ImmersiveTowerMenu(int id,Inventory inventory) { this(id,inventory,null); }
    public ImmersiveTowerMenu(int id,Inventory inventory,MultiblockDisplayBlockEntity tower) {
        super(ModMenus.AE_IMMERSIVE_TOWER.get(),id);
        this.tower=tower;
        this.viewer=inventory.player;
        var cards=tower==null ? new SimpleContainer(UPGRADES) : tower.towerCards();
        for (int i=0;i<UPGRADES;i++) addSlot(new Slot(cards,i,FactoryControllerMenu.UPGRADE_X,FactoryControllerMenu.UPGRADE_Y+18*i) {
            @Override public boolean isActive() { return com.appliedmoremachines.production.MachineUpgradeRules.speedAvailable(inventory.player.level(), "ae2mm:ae_immersive_tower"); }
            @Override public boolean mayPlace(ItemStack stack) { return isActive() && speedType(stack)>0
                    && com.appliedmoremachines.production.MachineUpgradeRules.allowed(inventory.player.level(), "ae2mm:ae_immersive_tower", stack); }
            @Override public int getMaxStackSize() { return 1; }
        });
        for (int row=0;row<3;row++) for (int col=0;col<9;col++)
            addSlot(new Slot(inventory,9+row*9+col,FactoryControllerMenu.PLAYER_X+18*col,FactoryControllerMenu.PLAYER_Y+18*row));
        for (int col=0;col<9;col++) addSlot(new Slot(inventory,col,FactoryControllerMenu.PLAYER_X+18*col,FactoryControllerMenu.HOTBAR_Y));
        addDataSlots(data);
        refresh();
    }
    static int speedType(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.equals(AEItems.SPEED_CARD.id()) ? 1 : OVERLOAD.equals(id) ? 2 : 0;
    }
    private void refresh() {
        if (tower==null) return;
        data.set(0,(tower.formed()?1:0)|(tower.projectionEnabled()?2:0)|(tower.immersiveTowerGrid()!=null?4:0));
        data.set(1,tower.towerParallel()); data.set(2,tower.towerDuration());
        var processor=tower.towerProcessor();
        data.set(3,processor==null?0:processor.progress());
        data.set(4,tower.dismantleClicks());
        data.set(5,processor==null?0:processor.duration());
    }
    @Override public void broadcastChanges() {
        refresh();
        super.broadcastChanges();
        if (tower != null && viewer instanceof ServerPlayer player && player.containerMenu == this) {
            var processor = tower.towerProcessor();
            var current = tower.formed() && processor != null ? processor.activeRecipe(player.registryAccess()) : TowerProcessor.TaskView.EMPTY;
            if (!sentTask.equals(current)) {
                sentTask = current;
                PacketDistributor.sendToPlayer(player, new TowerTaskDisplay(containerId, current.recipe(), current.copies(), current.outputs()));
            }
        }
    }
    public TowerTaskDisplay task() { return task; }
    public void receiveTask(TowerTaskDisplay packet) { if (packet.containerId() == containerId) task = packet; }
    public boolean formed() { return (data.get(0)&1)!=0; }
    public boolean projecting() { return (data.get(0)&2)!=0; }
    public boolean connected() { return (data.get(0)&4)!=0; }
    public int parallel() { return data.get(1); }
    public int duration() { return data.get(2); }
    public int progress() { return data.get(3); }
    public int confirmations() { return data.get(4); }
    public int activeDuration() { return data.get(5); }
    @Override public boolean stillValid(Player player) {
        return tower==null ? player.level().isClientSide : tower.role()==MultiblockDisplayBlockEntity.Role.IMMERSIVE_TOWER_CONTROLLER && tower.canAccess(player);
    }
    @Override public boolean clickMenuButton(Player player,int id) {
        if (tower==null || player.containerMenu!=this || !stillValid(player) || !getCarried().isEmpty()
                || !player.getAbilities().mayBuild || !player.level().mayInteract(player,tower.getBlockPos())) return false;
        if (!tower.mayUseStructure(player,com.appliedmoremachines.structure.StructureUnlocks.Structure.TOWER)) return false;
        switch (id) {
            case PROJECT -> tower.toggleProjection(player.getUUID());
            case PLACE -> { if (tower.formed()) return false; ImmersiveTowerOperations.place(tower,player); }
            case DISMANTLE -> { if (!tower.formed()) return false; tower.recordTowerDismantle(player); }
            default -> { return false; }
        }
        broadcastChanges();
        return true;
    }
    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (index<0 || index>=slots.size()) return ItemStack.EMPTY;
        var slot=getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack=slot.getItem(); var before=stack.copy();
        if (index<UPGRADES) {
            if (!moveItemStackTo(stack,UPGRADES,slots.size(),true)) return ItemStack.EMPTY;
        } else if (speedType(stack)==0 || !moveItemStackTo(stack,0,UPGRADES,false)) {
            if (!moveItemStackTo(stack,index<UPGRADES+27 ? UPGRADES+27 : UPGRADES,
                    index<UPGRADES+27 ? slots.size() : UPGRADES+27,false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        slot.onTake(player,stack);
        return before;
    }
}
