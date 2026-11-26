package com.appliedmoremachines;

import com.appliedmoremachines.processing.MachineTime;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.energy.IAEPowerStorage;
import appeng.api.networking.security.IActionSource;
import appeng.me.helpers.BlockEntityNodeListener;
import appeng.me.helpers.IGridConnectedBlockEntity;
import com.appliedmoremachines.dissolution.DissolutionCharging;
import com.appliedmoremachines.dissolution.DissolutionEnergyStorage;
import com.appliedmoremachines.factory.FactoryEnergy;

import java.util.*;
import appeng.api.stacks.*;
import appeng.api.networking.IStackWatcher;
import appeng.api.networking.storage.IStorageWatcherNode;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import com.appliedmoremachines.integration.SalvagingRecipes;
import static com.appliedmoremachines.SalvagingTableBlock.ID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import com.appliedmoremachines.automation.BulkItemExport;



public final class SalvagingTableBlockEntity extends BaseContainerBlockEntity
        implements IGridConnectedBlockEntity, IAEPowerStorage, WorldlyContainer, IStorageWatcherNode, MachineTime.Target {
    private final MachineTime.State machineTime = new MachineTime.State();
    @Override public MachineTime.State machineTime() { return machineTime; }
    @Override public boolean acceptsMachineTime() { return false; }
    static final int SIZE=18;
    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private int outputSides;
    private boolean autoExport;
    private boolean allowInput = true;
    private final DissolutionEnergyStorage energy = new DissolutionEnergyStorage(this::setChanged, 64000);
    private final IEnergyStorage forgeEnergy = new InfusionForgeEnergyStorage(energy);
    private final IManagedGridNode mainNode = GridHelper.createManagedNode(this, BlockEntityNodeListener.INSTANCE)
            .setInWorldNode(true).setFlags(GridFlags.REQUIRE_CHANNEL).setTagName("MainNode")
            .setIdlePowerUsage(0).setExposedOnSides(EnumSet.allOf(Direction.class))
            .setVisualRepresentation(ModBlocks.AE_SALVAGING_TABLE.get()).addService(IAEPowerStorage.class, this).addService(IStorageWatcherNode.class, this);
    private boolean passive, gems, backpack, networkDirty = true;
    private UUID owner, operator;
    private int untilSearch, delay = -1;
    private final List<ItemStack> pending = new ArrayList<>();
    private final ContainerData settings = new ContainerData() {
        public int get(int i) { return switch (i) { case 0 -> autoExport ? 1 : 0; case 1 -> outputSides; case 2 -> passive ? 1 : 0; case 3 -> gems ? 1 : 0; case 4 -> backpack ? 1 : 0; case 5 -> allowInput ? 1 : 0; default -> 0; }; }
        public void set(int i, int value) { if (i==0) autoExport=value!=0; else if(i==1) outputSides=value&63; setChanged(); }
        public int getCount() { return 6; }
    };
    @Override public void updateWatcher(IStackWatcher watcher) {
        this.watcher=watcher;
        if (watcher!=null) watcher.setWatchAll(passive);
        networkDirty=true;
    }
    private IStackWatcher watcher;
    @Override public void onStackChange(AEKey key, long amount) {
        if (passive && amount>0 && key instanceof AEItemKey item && SalvageProgress.eligible(item.toStack(),gems)) networkDirty=true;
    }
    boolean owns(Player p) { return p.getUUID().equals(owner); }
    boolean action(ServerPlayer player, int id) {
        switch (id) {
            case 114 -> allowInput = !allowInput;
            case 110 -> { if (salvage(player.getUUID(),false)) playSalvageSounds(player); }
            case 111 -> {
                passive=!passive; operator=passive?player.getUUID():null;
                if (!passive) { gems=false; backpack=false; }
                delay=-1; untilSearch=0;networkDirty=true;
                if(watcher!=null) watcher.setWatchAll(passive);
            }
            case 112 -> { if(!passive)return false;gems=!gems;networkDirty=true; }
            case 113 -> {
                if(!passive||!owns(player))return false;
                backpack=!backpack;
                if(backpack) SalvageProgress.firstInventoryUse(player);
                
            }
            default -> { return false; }
        }
        setChanged();return true;
    }
    private void playSalvageSounds(ServerPlayer player) {
        var pos=player.blockPosition();var rng=level.random;
        level.playSound(null,pos,SoundEvents.EVOKER_CAST_SPELL,SoundSource.BLOCKS,.99F,1+rng.nextFloat()*.25F);
        level.playSound(null,pos,SoundEvents.AMETHYST_CLUSTER_STEP,SoundSource.BLOCKS,.34F,.8F+rng.nextFloat()*.2F);
        level.playSound(null,pos,SoundEvents.SMITHING_TABLE_USE,SoundSource.BLOCKS,.45F,.75F+rng.nextFloat()*.5F);
    }
    private boolean matches(ItemStack item) { return SalvagingRecipes.find(level, item) != null; }
    static boolean place(List<ItemStack> slots, List<ItemStack> products) {
        for (var item:products) {
            int left=item.getCount();
            for(int pass=0;pass<2&&left>0;pass++) for(int i=0;i<slots.size()&&left>0;i++) {
                var existing=slots.get(i);
                if(pass==0?!ItemStack.isSameItemSameComponents(existing,item):!existing.isEmpty()) continue;
                int count=Math.min(left, Math.max(0,item.getMaxStackSize()-existing.getCount()));
                if(count>0){slots.set(i,item.copyWithCount(existing.getCount()+count));left-=count;}
            }
            if(left>0)return false;
        }
        return true;
    }
    private boolean salvage(UUID actor, boolean automatic) {
        if(actor==null||level==null||level.getServer()==null)return false;
        boolean changed=false;
        for(int i=0;i<12;i++) {
            var stack=getItem(i);
            if(stack.isEmpty() || automatic&&!SalvageProgress.eligible(stack,gems))continue;
            var plan = SalvagingRecipes.find(level, stack.copyWithCount(1));
            if (plan == null) continue;
            while(!stack.isEmpty()&&getAECurrentPower()>=plan.fee()) {
                var one=stack.copyWithCount(1);
                var output=new ArrayList<>(items.subList(12,18));
                if(!automatic&&!place(new ArrayList<>(output), plan.results(level,one,true)))break;
                var result=plan.results(level,one,false);
                if(!automatic&&!place(output,result))break;
                extractAEPower(plan.fee(),Actionable.MODULATE,PowerMultiplier.ONE);stack.shrink(1);
                if(automatic) { for(var s:result) if(!s.isEmpty()) pending.add(s); }
                else for(int j=0;j<6;j++) items.set(12+j,output.get(j));
                changed=true;setChanged();SalvageProgress.credit(level.getServer(),actor,one);
                if(automatic&&!deliver())return true;
            }
        }
        return changed;
    }
    List<ItemStack> takePending(){var drops=List.copyOf(pending);pending.clear();return drops;}
    private boolean deliver(){
        if(pending.isEmpty())return true;
        var grid=mainNode.getGrid();if(grid==null||!mainNode.isActive())return false;
        var storage=grid.getStorageService().getInventory();
        for(var it=pending.iterator();it.hasNext();) {
            var s=it.next();int sent=(int)storage.insert(AEItemKey.of(s),s.getCount(),Actionable.MODULATE,IActionSource.ofMachine(this));
            if(sent>0){s.shrink(sent);if(s.isEmpty())it.remove();setChanged();}
        }
        return pending.isEmpty();
    }
    private int inputRoom(ItemStack type) {
        int total=0;
        for(int i=0;i<12;i++){var s=getItem(i);if(s.isEmpty()||ItemStack.isSameItemSameComponents(s,type))total+=Math.max(0,type.getMaxStackSize()-s.getCount());}
        return total;
    }
    private void addInputs(ItemStack type,int count){
        for(int pass=0;pass<2&&count>0;pass++)for(int i=0;i<12&&count>0;i++){
            var s=getItem(i);if(pass==0?!ItemStack.isSameItemSameComponents(s,type):!s.isEmpty())continue;
            int n=Math.min(count,type.getMaxStackSize()-s.getCount());if(n>0){setItem(i,type.copyWithCount(s.getCount()+n));count-=n;}
        }
    }
    private boolean scanNetwork(){
        var service=mainNode.getGrid().getStorageService();boolean found=false;
        networkDirty=false;
        for(var entry:service.getCachedInventory()) {
            if(!(entry.getKey() instanceof AEItemKey key)||entry.getLongValue()<=0)continue;
            var sample=key.toStack();if(!SalvageProgress.eligible(sample,gems)||!matches(sample))continue;
            int room=inputRoom(sample);
            if(room==0){networkDirty=true;continue;}
            int n=(int)service.getInventory().extract(key,room,Actionable.MODULATE,IActionSource.ofMachine(this));
            if(n>0){addInputs(sample,n);found=true;if(entry.getLongValue()>n)networkDirty=true;}
        }
        return found;
    }
    private void scanBag(){
        if(!backpack||owner==null)return;
        var player=level.getServer().getPlayerList().getPlayer(owner);
        if(player==null)return;
        var bag=player.getInventory();
        for(int i=0;i<bag.items.size();i++){
            if(i==bag.selected)continue;
            var s=bag.items.get(i);
            if(!SalvageProgress.eligible(s,gems)||SalvageProgress.protectedItem(s)||!matches(s))continue;
            int count=Math.min(s.getCount(),inputRoom(s));
            if(count>0){addInputs(s,count);s.shrink(count);bag.setChanged();}
        }
    }
    public void serverTick(){
        if (!MachineTime.enter(this)) return;
        if(level==null||level.isClientSide||isRemoved())return;
        if(level.getGameTime()%4==0)pushAdjacent();
        if(!mainNode.isActive())return;
        if(getAECurrentPower()<getAEMaxPower()) mainNode.ifPresent(grid -> DissolutionCharging.charge(energy,FactoryEnergy.source(grid,IActionSource.ofMachine(this))));
        if(!deliver()||!passive)return;
        if(untilSearch>0)untilSearch--;
        if(delay>0 && --delay==0){delay=-1;salvage(operator,true);setChanged();}
        if(untilSearch==0 && delay<0 && getAECurrentPower()>=64 && pending.isEmpty()){
            untilSearch=20;
            if(networkDirty)scanNetwork();
            scanBag();
            for(int i=0;i<12;i++) if(SalvageProgress.eligible(getItem(i),gems)&&matches(getItem(i))){delay=10;setChanged();break;}
        }
    }

    public SalvagingTableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AE_SALVAGING_TABLE.get(), pos, state);
    }

    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> value) { items = value; }
    @Override protected Component getDefaultName() { return Component.translatable("block.ae2mm." + ID); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) { return new SalvagingTableMenu(id, inventory, this); }
    public ContainerData getSettings() { return settings; }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot>=0 && slot<12 && matches(stack);
    }
    @Override public boolean canTakeItem(Container target,int slot,ItemStack stack){return slot>=12;}
    private boolean outputAllowed(Direction direction) {
        if (direction == null || outputSides == 0) return false;
        var front = getBlockState().getValue(SalvagingTableBlock.FACING);
        for (var side : InfusionOutputSide.values()) {
            if (side.worldDirection(front) == direction) return (outputSides & side.mask()) != 0;
        }
        return false;
    }

    @Override public int[] getSlotsForFace(Direction side) { return java.util.stream.IntStream.range(0,SIZE).toArray(); }

    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        return allowInput && slot >= 0 && slot < 12 && matches(stack) && stack.getCount() <= stack.getMaxStackSize();
    }

    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return slot >= 12 && outputAllowed(side);
    }

    public IItemHandler getAutomationInventory(Direction side) {
        return new IItemHandler() {
            @Override public int getSlots() { return SIZE; }

            private void check(int slot) {
                if (slot < 0 || slot >= getSlots()) throw new IndexOutOfBoundsException(slot);
            }

            @Override public ItemStack getStackInSlot(int slot) { check(slot); return getItem(slot).copy(); }
            @Override public int getSlotLimit(int slot) { check(slot); return getMaxStackSize(); }
            @Override public boolean isItemValid(int slot, ItemStack stack) { check(slot); return allowInput && slot >= 0 && slot < 12 && matches(stack); }

            @Override public ItemStack insertItem(int slot, ItemStack offered, boolean simulate) {
                if (!isItemValid(slot, offered)) return offered;
                var present = getItem(slot);
                if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, offered)) return offered;
                int limit = Math.min(getSlotLimit(slot), offered.getMaxStackSize());
                int count = Math.max(0, Math.min(offered.getCount(), limit - present.getCount()));
                if (!simulate && count > 0) setItem(slot, offered.copyWithCount(present.getCount() + count));
                return offered.copyWithCount(offered.getCount() - count);
            }

            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                check(slot);
                if (slot < 12 || !outputAllowed(side) || amount <= 0) return ItemStack.EMPTY;
                var present = getItem(slot);
                int count = Math.min(amount, present.getCount());
                return simulate ? present.copyWithCount(count) : removeItem(slot, count);
            }
        };
    }

    private void pushAdjacent() {
        if(!autoExport||outputSides==0)return;
        var front=getBlockState().getValue(SalvagingTableBlock.FACING);
        for(var side:InfusionOutputSide.values()){
            if((outputSides&side.mask())==0)continue;
            var direction=side.worldDirection(front);var pos=worldPosition.relative(direction);
            if(!level.hasChunkAt(pos))continue;
            var target=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,direction.getOpposite());
            if(target!=null)for(int i=12;i<SIZE;i++){
                var s=getItem(i);if(s.isEmpty())continue;
                var remainder=BulkItemExport.insert(target,s);
                if(remainder.getCount()<s.getCount())setItem(i,remainder);
            }
        }
    }
    @Override public IManagedGridNode getMainNode() { return mainNode; }
    @Override public void saveChanges() { setChanged(); }
    public void setOwner(Player player) { owner=player.getUUID();mainNode.setOwningPlayer(player);setChanged(); }
    public IEnergyStorage getForgeEnergyStorage() { return forgeEnergy; }

    @Override public void clearRemoved() {
        super.clearRemoved();
        GridHelper.onFirstTick(this, machine -> {
            if (!machine.isRemoved() && machine.level != null && !machine.level.isClientSide && !machine.mainNode.isReady())
                machine.mainNode.create(machine.level, machine.worldPosition);
        });
    }

    @Override public void setRemoved() { mainNode.destroy(); super.setRemoved(); }
    @Override public void onChunkUnloaded() { mainNode.destroy(); super.onChunkUnloaded(); }
    @Override public double injectAEPower(double amount, Actionable mode) { return energy.injectAEPower(amount, mode); }
    @Override public double extractAEPower(double amount, Actionable mode, PowerMultiplier multiplier) {
        return energy.extractAEPower(amount, mode, multiplier);
    }
    @Override public double getAECurrentPower() { return energy.getAECurrentPower(); }
    @Override public double getAEMaxPower() { return energy.getAEMaxPower(); }
    @Override public boolean isAEPublicPowerStorage() { return false; }
    @Override public AccessRestriction getPowerFlow() { return energy.getPowerFlow(); }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        ContainerHelper.saveAllItems(tag, items, lookup);
        if(owner!=null)tag.putUUID("Owner",owner);
        if(operator!=null)tag.putUUID("Operator",operator);
        tag.putBoolean("Passive",passive);tag.putBoolean("Gems",gems);tag.putBoolean("Bag",backpack);
        tag.putInt("Delay",delay);tag.putInt("UntilSearch",untilSearch);
        var list=new ListTag();for(var stack:pending){var entry=new CompoundTag();entry.put("Stack",stack.copyWithCount(1).save(lookup));entry.putInt("Count",stack.getCount());list.add(entry);}tag.put("Returns",list);
        tag.putDouble("StoredAE", getAECurrentPower());
        tag.putBoolean("AutoExport", autoExport);
        tag.putBoolean("AllowInput", allowInput);
        tag.putInt("OutputSides", outputSides);
        mainNode.saveToNBT(tag);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, lookup);
        owner=tag.hasUUID("Owner")?tag.getUUID("Owner"):null;
        operator=tag.hasUUID("Operator")?tag.getUUID("Operator"):null;
        passive=operator!=null&&tag.getBoolean("Passive");gems=passive&&tag.getBoolean("Gems");backpack=passive&&owner!=null&&tag.getBoolean("Bag");
        untilSearch=Math.clamp(tag.getInt("UntilSearch"),0,20);delay=tag.getInt("Delay");if(delay<1||delay>10)delay=-1;
        networkDirty=true;pending.clear();
        for(var raw:tag.getList("Returns",Tag.TAG_COMPOUND)){var entry=(CompoundTag)raw;var stack=ItemStack.parseOptional(lookup,entry.getCompound("Stack"));if(!stack.isEmpty()&&entry.getInt("Count")>0)pending.add(stack.copyWithCount(entry.getInt("Count")));}
        energy.load(tag.getDouble("StoredAE"));
        autoExport = tag.getBoolean("AutoExport");
        allowInput = !tag.contains("AllowInput") || tag.getBoolean("AllowInput");
        outputSides = tag.getInt("OutputSides") & InfusionOutputSide.ALL_SIDES;
        mainNode.loadFromNBT(tag);
    }
}
