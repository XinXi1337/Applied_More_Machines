package com.appliedmoremachines;

import appeng.api.config.*;
import appeng.api.networking.*;
import appeng.api.networking.energy.IAEPowerStorage;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.*;
import appeng.me.helpers.*;
import com.appliedmoremachines.adaptive.*;
import com.appliedmoremachines.factory.FactoryEnergy;
import com.appliedmoremachines.production.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.*;

public final class AdaptiveCompactFactoryBlockEntity extends BaseContainerBlockEntity
        implements IGridConnectedBlockEntity, IAEPowerStorage, WorldlyContainer, MultiplicationHost {
    public static final int OUTPUT=9, MACHINE=10, MATRIX=11, UPGRADE=12, SIZE=16;
    public static final int IDLE=0, BLOCKAGE=1, ENERGY=2, RUNNING=3, RESIDUE=4, LIGHTNING=5, FAKE_LIMIT=6;
    private NonNullList<ItemStack> items=NonNullList.withSize(SIZE,ItemStack.EMPTY);
    private final MultiplicationUpgrade multiplication=new MultiplicationUpgrade(this);
    private final IEnergyStorage forgeEnergy=new InfusionForgeEnergyStorage(this);
    private final IManagedGridNode mainNode=GridHelper.createManagedNode(this,BlockEntityNodeListener.INSTANCE)
            .setInWorldNode(true).setFlags(GridFlags.REQUIRE_CHANNEL).setTagName("MainNode")
            .setIdlePowerUsage(0).setExposedOnSides(EnumSet.allOf(Direction.class))
            .setVisualRepresentation(ModBlocks.AE_ADAPTIVE_COMPACT_FACTORY.get()).addService(IAEPowerStorage.class,this);
    private FluidStack inputFluid=FluidStack.EMPTY,outputFluid=FluidStack.EMPTY;
    private double stored;
    private boolean autoExport;
    private int outputSides,status,displayKind;
    private final ResearchNoteDecoder research = new ResearchNoteDecoder();
    private Work work;
    private CompoundTag unresolvedWork;
    private int lastStatus=-1,lastKind=-1;
    private FluidStack lastInput=FluidStack.EMPTY,lastOutput=FluidStack.EMPTY;
    private final ContainerData settings=new ContainerData() {
        public int get(int i) { return switch(i) { case 0 -> autoExport?1:0; case 1 -> outputSides;
            case 2 -> work==null?0:work.ticks; case 3 -> work==null?0:work.duration;
            case 4 -> machineLocked()?1:0; case 5 -> getAEMaxPower()>0?(int)Math.min(100,stored*100/getAEMaxPower()):0;
            case 6 -> research().ticks(); case 7 -> research().running()?1:0; case 8 -> isNetworkOnline()?1:0; default -> 0; }; }
        public void set(int i,int value) { if(i==0)autoExport=value!=0; else if(i==1)outputSides=value&63; setChanged(); }
        public int getCount() { return 9; }
    };
    public AdaptiveCompactFactoryBlockEntity(BlockPos pos,BlockState state) { super(ModBlockEntities.AE_ADAPTIVE_COMPACT_FACTORY.get(),pos,state); }
    public AdaptiveKind kind() { return AdaptiveKind.of(getItem(MACHINE)); }
    public ResearchNoteDecoder research() { research.bind(getItem(MACHINE)); return research; }
    public static boolean acceptsMachine(ItemStack stack) { return com.appliedmoremachines.items.FakeCoreItem.isCore(stack) || AdaptiveKind.of(stack)!=AdaptiveKind.NONE || !ResearchNotes.read(stack.copyWithCount(1)).isEmpty(); }
    public static int machineLimit(ItemStack stack) { return ResearchNotes.isNote(stack)?1:8; }
    public boolean startResearch() {
        if (!research().start(isNetworkOnline())) return false;
        setChanged(); return true;
    }
    public AdaptiveKind displayKind() { return AdaptiveKind.values()[Math.clamp(displayKind,0,AdaptiveKind.values().length-1)]; }
    public int status() { return status; }
    public int machines() { return Math.min(8,getItem(MACHINE).getCount()); }
    public int capacity() { return kind().fluidCapacity*machines(); }
    public int itemLimit(ItemStack stack) { return kind().itemLimit(stack)*machines(); }
    public ContainerData getSettings() { return settings; }
    @Override public MultiplicationUpgrade multiplicationUpgrade() { return multiplication; }
    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> items) { this.items=items; }
    @Override protected Component getDefaultName() { return Component.translatable("block.ae2mm.ae_adaptive_compact_factory"); }
    @Override protected AbstractContainerMenu createMenu(int id,Inventory inventory) { return new AdaptiveCompactFactoryMenu(id,inventory,this); }
    @Override public int getMaxStackSize() { return (kind()==AdaptiveKind.OVERLOAD?16384:kind().isFake()?512:64)*machines(); }
    @Override public int getMaxStackSize(ItemStack stack) { return ResearchNotes.isNote(stack)?1:itemLimit(stack); }
    @Override public void setItem(int slot,ItemStack stack) { items.set(slot,stack); if(slot==MACHINE){research.reset(stack);stored=Math.min(stored,getAEMaxPower());} setChanged(); }
    @Override public ItemStack removeItem(int slot,int count) { var removed=super.removeItem(slot,count); if(slot==MACHINE){research.reset(getItem(MACHINE));stored=Math.min(stored,getAEMaxPower());} return removed; }
    @Override public ItemStack removeItemNoUpdate(int slot) { var removed=super.removeItemNoUpdate(slot); if(slot==MACHINE){research.reset(getItem(MACHINE));stored=Math.min(stored,getAEMaxPower());} return removed; }
    public static boolean matrix(ItemStack stack) { return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(ResourceLocation.parse("ae2lt:lightning_collapse_matrix")); }
    public static int card(ItemStack stack) {
        if(stack.isEmpty())return 0;
        return switch(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()) { case "ae2:speed_card" -> 10; case "ae2cs:overload_card" -> 20; default -> 0; };
    }
    @Override public boolean canPlaceItem(int slot,ItemStack stack) {
        if(stack.isEmpty())return false;
        if(slot>=0 && slot<kind().inputs)return true;
        if(slot==MACHINE)return acceptsMachine(stack) && (!machineLocked() || ItemStack.isSameItemSameComponents(getItem(MACHINE),stack));
        if(slot==MATRIX)return kind()==AdaptiveKind.OVERLOAD && matrix(stack);
        return slot>=UPGRADE && slot<SIZE && card(stack)>0;
    }
    public int installUpgradeCards(ItemStack stack) {
        if(card(stack)==0)return 0;
        int used=0;
        for(int i=UPGRADE;i<SIZE && used<stack.getCount();i++)if(getItem(i).isEmpty()){setItem(i,stack.copyWithCount(1));used++;}
        return used;
    }
    public boolean machineLocked() {
        if(work!=null || unresolvedWork!=null || multiplication.hasPending() || !inputFluid.isEmpty() || !outputFluid.isEmpty() || !getItem(MATRIX).isEmpty())return true;
        for(int i=0;i<=OUTPUT;i++)if(!getItem(i).isEmpty())return true;
        return false;
    }
    public int duration() { int result=80;for(int i=UPGRADE;i<SIZE;i++)result-=card(getItem(i));return Math.max(1,result); }
    private int parallel() {
        int count=machines();
        if(kind().isFake())count*=kind().fakeTier().parallel;
        if(kind()==AdaptiveKind.OVERLOAD && matrix(getItem(MATRIX)))count=Math.toIntExact(Math.min(Integer.MAX_VALUE,(long)count+Math.max(0,
                ((Number)NativeRecipes.staticCall("com.moakiee.ae2lt.machine.overloadfactory.OverloadProcessingFactoryInventory","getMaxParallelForMatrixCount",Math.min(32,getItem(MATRIX).getCount()))).intValue()-1)));
        return count;
    }
    private boolean outputEnabled(Direction dir) {
        if(dir==null)return outputSides!=0;
        var front=getBlockState().getValue(AdaptiveCompactFactoryBlock.FACING);
        for(var side:InfusionOutputSide.values())if(side.worldDirection(front)==dir)return (outputSides&side.mask())!=0; return false;
    }
    @Override public int[] getSlotsForFace(Direction side) { return java.util.stream.IntStream.concat(java.util.stream.IntStream.range(0,kind().inputs),java.util.stream.IntStream.of(OUTPUT)).toArray(); }
    @Override public boolean canPlaceItemThroughFace(int slot,ItemStack stack,Direction side) { return slot>=0&&slot<kind().inputs&&!stack.isEmpty()&&(getItem(slot).isEmpty()?stack.getCount()<=itemLimit(stack):getItem(slot).getCount()<itemLimit(stack)); }
    @Override public boolean canTakeItemThroughFace(int slot,ItemStack stack,Direction side) { return slot==OUTPUT&&outputEnabled(side); }
    public IItemHandler getAutomationInventory(Direction side) { return new IItemHandler() {
        private void check(int slot){if(slot<0||slot>OUTPUT)throw new IndexOutOfBoundsException(slot);}
        public int getSlots(){return 10;}
        public ItemStack getStackInSlot(int slot){check(slot);return getItem(slot).copy();}
        public int getSlotLimit(int slot){check(slot);return getMaxStackSize();}
        public boolean isItemValid(int slot,ItemStack stack){check(slot);return slot<kind().inputs&&!stack.isEmpty();}
        public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){
            check(slot);if(stack.isEmpty()||!isItemValid(slot,stack))return stack;
            var present=getItem(slot);if(!present.isEmpty()&&!ItemStack.isSameItemSameComponents(present,stack))return stack;
            int count=Math.min(stack.getCount(),Math.max(0,itemLimit(stack)-present.getCount()));
            if(!simulate&&count>0)setItem(slot,stack.copyWithCount(present.getCount()+count));return stack.copyWithCount(stack.getCount()-count);
        }
        public ItemStack extractItem(int slot,int amount,boolean simulate){
            check(slot);if(amount<=0||!canTakeItemThroughFace(slot,getItem(slot),side))return ItemStack.EMPTY;
            int count=Math.min(amount,Math.min(getItem(slot).getCount(),getItem(slot).getMaxStackSize()));return simulate?getItem(slot).copyWithCount(count):removeItem(slot,count);
        }
    }; }
    public FluidStack tankContents(int tank){if(tank<0||tank>1)throw new IndexOutOfBoundsException(tank);return (tank==0?inputFluid:outputFluid).copy();}
    public IFluidHandler getFluidHandler(Direction side){return fluidHandler(side,false);}
    public IFluidHandler getGuiTank(){return fluidHandler(null,true);}
    private IFluidHandler fluidHandler(Direction side,boolean gui){return new IFluidHandler(){
        public int getTanks(){return 2;}
        public FluidStack getFluidInTank(int tank){return tankContents(tank);}
        public int getTankCapacity(int tank){tankContents(tank);return tank==1&&!kind().outputFluid()?0:capacity();}
        public boolean isFluidValid(int tank,FluidStack fluid){return tank==0&&capacity()>0&&!fluid.isEmpty()&&(inputFluid.isEmpty()||FluidStack.isSameFluidSameComponents(inputFluid,fluid));}
        public int fill(FluidStack fluid,FluidAction action){
            if(!isFluidValid(0,fluid))return 0;int accepted=Math.min(fluid.getAmount(),Math.max(0,capacity()-inputFluid.getAmount()));
            if(action.execute()&&accepted>0){inputFluid=fluid.copyWithAmount(inputFluid.getAmount()+accepted);setChanged();}return accepted;
        }
        public FluidStack drain(FluidStack fluid,FluidAction action){return !fluid.isEmpty()&&FluidStack.isSameFluidSameComponents(outputFluid,fluid)?drain(fluid.getAmount(),action):FluidStack.EMPTY;}
        public FluidStack drain(int max,FluidAction action){
            if(gui||max<=0||!outputEnabled(side))return FluidStack.EMPTY;
            int count=Math.min(max,outputFluid.getAmount());var result=outputFluid.copyWithAmount(count);if(action.execute()&&count>0){outputFluid.shrink(count);setChanged();}return result;
        }
    };}
    /** This explicit player action discards all unaccepted fluid, as requested. */
    public void clearTankToNetwork(int tank){
        var fluid=tankContents(tank);var grid=mainNode.getGrid();
        if(!fluid.isEmpty()&&isNetworkOnline()&&grid!=null)grid.getStorageService().getInventory().insert(AEFluidKey.of(fluid),fluid.getAmount(),Actionable.MODULATE,IActionSource.ofMachine(this));
        if(tank==0)inputFluid=FluidStack.EMPTY;else outputFluid=FluidStack.EMPTY;setChanged();syncDisplay();
    }
    private void pushAdjacent(){
        if(!autoExport)return;
        var front=getBlockState().getValue(AdaptiveCompactFactoryBlock.FACING);
        for(var side:InfusionOutputSide.values()){
            var dir=side.worldDirection(front);var pos=worldPosition.relative(dir);if(!outputEnabled(dir)||!level.hasChunkAt(pos))continue;
            var target=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,dir.getOpposite());
            if(target!=null&&!getItem(OUTPUT).isEmpty()){
                var offer=getItem(OUTPUT).copyWithCount(Math.min(getItem(OUTPUT).getMaxStackSize(),getItem(OUTPUT).getCount()));
                var rest=ItemHandlerHelper.insertItemStacked(target,offer.copy(),false);int accepted=Math.clamp(offer.getCount()-rest.getCount(),0,offer.getCount());
                if(accepted>0){getItem(OUTPUT).shrink(accepted);setChanged();}
            }
            var tank=level.getCapability(Capabilities.FluidHandler.BLOCK,pos,dir.getOpposite());
            if(tank!=null&&!outputFluid.isEmpty()) {int accepted=Math.clamp(tank.fill(outputFluid.copy(),IFluidHandler.FluidAction.EXECUTE),0,outputFluid.getAmount());if(accepted>0){outputFluid.shrink(accepted);setChanged();}}
        }
    }
    public boolean isNetworkOnline(){var node=mainNode.getNode();return node!=null&&node.isActive()&&!node.getConnections().isEmpty();}
    public void serverTick(){
        if(level==null||level.isClientSide||isRemoved())return;
        if(!mainNode.isReady())mainNode.create(level,worldPosition);
        boolean online=isNetworkOnline();var state=getBlockState();
        if(state.getValue(AdaptiveCompactFactoryBlock.ONLINE)!=online)level.setBlock(worldPosition,state.setValue(AdaptiveCompactFactoryBlock.ONLINE,online),Block.UPDATE_CLIENTS);
        boolean noteMode=research().valid();
        if(online&&!noteMode)charge();
        if(level.getGameTime()%4==0)pushAdjacent();
        status=IDLE;
        if(noteMode){
            if(research.tick(online)){setChanged();status=RUNNING;}
        }else if(online){
            try {if(!multiplication.tick())status=BLOCKAGE;else process();}
            catch(RuntimeException | LinkageError error){status=ENERGY;NativeRecipes.report(kind().id,error);}
        }
        syncDisplay();
    }
    private void charge(){
        var grid=mainNode.getGrid();if(grid==null)return;
        var source=FactoryEnergy.source(grid,IActionSource.ofMachine(this));double room=Math.max(0,getAEMaxPower()-stored),ratio=source.aePerFe();
        if(room>0&&ratio>0&&Double.isFinite(ratio)){long requested=(long)Math.floor(room/ratio);long accepted=Math.clamp(source.fe(requested,false),0,requested);injectAEPower(accepted*ratio,Actionable.MODULATE);}
        room=Math.max(0,getAEMaxPower()-stored);if(room>0)injectAEPower(Math.clamp(source.ae(room,false),0,room),Actionable.MODULATE);
    }
    private void process(){
        if(unresolvedWork!=null){status=ENERGY;return;}
        if(kind()==AdaptiveKind.NONE)return;
        if(work==null){
            var inputs=items.subList(0,kind().inputs);boolean found=false;
            for(var recipe:NativeRecipes.all(level,kind())){
                if(recipe.match(inputs,inputFluid,1)==null)continue;found=true;
                FakeTier tier=kind().fakeTier();
                FakeQuotaData quotas=tier==null?null:FakeQuotaData.get(level.getServer());
                int remaining=quotas==null?Integer.MAX_VALUE:quotas.remaining(tier,recipe.id());
                if(remaining==0){status=FAKE_LIMIT;return;}
                if(!fits(products(recipe,1),recipe.fluidOutput(),1,false)){status=BLOCKAGE;if(tier!=null)return;continue;}
                int low=1,high=Math.min(parallel(),remaining),best=0;int[] consumed=null;Map<AEKey,Long> lightning=null;
                while(low<=high){int mid=low+(high-low)/2;var used=recipe.match(inputs,inputFluid,mid);
                    Map<AEKey,Long> candidate=used==null?null:lightningPlan(recipe,mid);
                    if(used!=null&&candidate!=null&&fits(products(recipe,mid),recipe.fluidOutput(),mid,false)){best=mid;consumed=used;lightning=candidate;low=mid+1;}else high=mid-1;}
                if(best==0){status=LIGHTNING;continue;}
                Work next=new Work();next.duration=duration();next.total=recipe.energy()*best;next.products=products(recipe,best);
                next.fluid=recipe.fluidOutput().isEmpty()?FluidStack.EMPTY:recipe.fluidOutput().copyWithAmount(Math.toIntExact(MultiplicationUpgrade.amount(this,recipe.fluidOutput().getAmount(),best)));
                next.lightning=lightning;
                if(next.lightning==null){status=LIGHTNING;continue;}
                if(quotas!=null){
                    if(!quotas.reserve(tier,recipe.id(),best)){status=FAKE_LIMIT;continue;}
                    if(tier.limit!=0){next.quotaKey=FakeQuotaData.key(tier,recipe.id());next.quotaCopies=best;}
                }
                for(int i=0;i<consumed.length;i++)if(consumed[i]>0){next.reserved.add(getItem(i).copyWithCount(consumed[i]));getItem(i).shrink(consumed[i]);}
                next.reservedFluid=inputFluid.copyWithAmount(recipe.fluidAmount()*best);inputFluid.shrink(next.reservedFluid.getAmount());
                work=next;setChanged();break;
            }
            if(work==null){if(!found){status=inputFluid.isEmpty()&&inputs.stream().allMatch(ItemStack::isEmpty)?IDLE:RESIDUE;}return;}
        }
        if(!fits(work.products,work.fluid,1,true)){status=BLOCKAGE;return;}
        if(!payLightning(work)){status=LIGHTNING;return;}
        double target=work.total*Math.min(work.duration,work.ticks+1)/work.duration;
        double needed=Math.max(0,target-work.paid);
        double payment=extractAEPower(needed,Actionable.MODULATE,PowerMultiplier.ONE);work.paid+=payment;
        if(payment>0)setChanged();
        if(work.paid+1e-7<target){status=ENERGY;return;}
        work.ticks++;status=RUNNING;setChanged();
        if(work.ticks>=work.duration){
            for(var product:work.products)insertProduct(product);
            if(!work.fluid.isEmpty()){
                int accepted=Math.min(work.fluid.getAmount(),Math.max(0,capacity()-outputFluid.getAmount()));
                if(accepted>0)outputFluid=work.fluid.copyWithAmount(outputFluid.getAmount()+accepted);
                if(accepted<work.fluid.getAmount())multiplication.retain(AEFluidKey.of(work.fluid),work.fluid.getAmount()-accepted);
            }
            work=null;setChanged();
        }
    }
    private List<ItemStack> products(NativeRecipes.Entry recipe,int copies){return recipe.outputs().stream().filter(s->!s.isEmpty()).map(s->MultiplicationUpgrade.product(this,s,copies)).toList();}
    private boolean fits(List<ItemStack> products,FluidStack fluid,int copies,boolean alreadyScaled){
        ItemStack present=getItem(OUTPUT).copy();
        boolean boosted=work==null?MultiplicationUpgrade.active(this):work.boosted;
        for(var product:products){
            if(product.isEmpty())continue;
            if(!present.isEmpty()&&!ItemStack.isSameItemSameComponents(present,product))return false;
            long total=(long)present.getCount()+product.getCount();
            if(total>itemLimit(product)&&!boosted)return false;
            present=product.copyWithCount((int)Math.min(Integer.MAX_VALUE,total));
        }
        if(!fluid.isEmpty()){
            if(!outputFluid.isEmpty()&&!FluidStack.isSameFluidSameComponents(outputFluid,fluid))return false;
            long amount=alreadyScaled?fluid.getAmount():MultiplicationUpgrade.amount(this,fluid.getAmount(),copies);
            if(outputFluid.getAmount()+amount>capacity()&&!boosted)return false;
        }
        return true;
    }
    private void insertProduct(ItemStack product){
        int accepted=Math.min(product.getCount(),Math.max(0,itemLimit(product)-getItem(OUTPUT).getCount()));
        if(accepted>0)setItem(OUTPUT,product.copyWithCount(getItem(OUTPUT).getCount()+accepted));
        if(accepted<product.getCount())multiplication.retain(AEItemKey.of(product),product.getCount()-accepted);
    }
    private Map<AEKey,Long> lightningPlan(NativeRecipes.Entry recipe,int copies){
        if(recipe.lightning()<=0)return new LinkedHashMap<>();
        Object inventory=NativeRecipes.construct("com.moakiee.ae2lt.machine.overloadfactory.OverloadProcessingFactoryInventory",(Runnable)()->{});
        NativeRecipes.call(inventory,"setStackInSlot",9,getItem(MATRIX).copy());
        try {
            Class<?> key=Class.forName("com.moakiee.ae2lt.me.key.LightningKey");
            AEKey hv=(AEKey)key.getField("HIGH_VOLTAGE").get(null),ehv=(AEKey)key.getField("EXTREME_HIGH_VOLTAGE").get(null);
            var storage=mainNode.getGrid().getStorageService().getInventory();var source=IActionSource.ofMachine(this);
            Optional<?> plan=(Optional<?>)NativeRecipes.staticCall("com.moakiee.ae2lt.machine.overloadfactory.recipe.OverloadProcessingRecipeService","resolveLightningConsumption",inventory,recipe.tier(),Math.multiplyExact((long)recipe.lightning(),copies),
                storage.extract(hv,Long.MAX_VALUE,Actionable.SIMULATE,source),storage.extract(ehv,Long.MAX_VALUE,Actionable.SIMULATE,source));
            if(plan.isEmpty())return null;
            var result=new LinkedHashMap<AEKey,Long>();var p=plan.get();result.put((AEKey)NativeRecipes.call(p,"primaryKey"),((Number)NativeRecipes.call(p,"primaryAmount")).longValue());
            if((boolean)NativeRecipes.call(p,"hasSecondary"))result.put((AEKey)NativeRecipes.call(p,"secondaryKey"),((Number)NativeRecipes.call(p,"secondaryAmount")).longValue());return result;
        }catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
    }
    private boolean payLightning(Work w){
        var grid=mainNode.getGrid();if(grid==null)return w.lightning.isEmpty();
        var storage=grid.getStorageService().getInventory();var source=IActionSource.ofMachine(this);
        for(var it=w.lightning.entrySet().iterator();it.hasNext();){var entry=it.next();long paid=Math.clamp(storage.extract(entry.getKey(),entry.getValue(),Actionable.MODULATE,source),0,entry.getValue());
            if(paid>0){w.lightningPaid.merge(entry.getKey(),paid,Math::addExact);setChanged();}if(paid==entry.getValue())it.remove();else entry.setValue(entry.getValue()-paid);}
        return w.lightning.isEmpty();
    }
    public List<ItemStack> takeExtraDrops(){
        var result=new ArrayList<>(multiplication.takeDrops());
        if(work!=null){
            result.addAll(work.reserved);
            releaseQuota(work.quotaKey,work.quotaCopies);
            work=null;
        }
        if(unresolvedWork!=null){
            for(var entry:unresolvedWork.getList("Reserved",Tag.TAG_COMPOUND))result.add(loadStack((CompoundTag)entry,level.registryAccess()));
            releaseQuota(unresolvedWork.getString("QuotaKey"),unresolvedWork.getInt("QuotaCopies"));
            unresolvedWork=null;
        }
        return result;
    }
    private void releaseQuota(String key,int copies){
        if(!key.isEmpty()&&level!=null&&!level.isClientSide)FakeQuotaData.get(level.getServer()).release(key,copies);
    }
    @Override public IManagedGridNode getMainNode(){return mainNode;}
    @Override public void saveChanges(){setChanged();}
    @Override public void setRemoved(){mainNode.destroy();super.setRemoved();}
    @Override public void onChunkUnloaded(){mainNode.destroy();super.onChunkUnloaded();}
    public IEnergyStorage getForgeEnergyStorage(){return forgeEnergy;}
    @Override public double getAECurrentPower(){return stored;}
    @Override public double getAEMaxPower(){return kind().energyCapacity()*machines();}
    @Override public boolean isAEPublicPowerStorage(){return false;}
    @Override public AccessRestriction getPowerFlow(){return AccessRestriction.READ_WRITE;}
    @Override public double injectAEPower(double amount,Actionable mode){if(!Double.isFinite(amount)||amount<=0)return amount;double accepted=Math.min(amount,Math.max(0,getAEMaxPower()-stored));if(mode==Actionable.MODULATE&&accepted>0){stored+=accepted;setChanged();}return amount-accepted;}
    @Override public double extractAEPower(double amount,Actionable mode,PowerMultiplier multiplier){if(!Double.isFinite(amount)||amount<=0)return 0;double extracted=Math.min(stored,multiplier.multiply(amount));if(mode==Actionable.MODULATE&&extracted>0){stored-=extracted;setChanged();}return multiplier.divide(extracted);}
    private void syncDisplay(){
        displayKind=kind().ordinal();
        if(lastStatus!=status||lastKind!=displayKind||!FluidStack.matches(lastInput,inputFluid)||!FluidStack.matches(lastOutput,outputFluid)){
            lastStatus=status;lastKind=displayKind;lastInput=inputFluid.copy();lastOutput=outputFluid.copy();
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
        }
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){var tag=new CompoundTag();tag.putInt("DisplayKind",displayKind);tag.putInt("Status",status);tag.put("InputFluid",inputFluid.saveOptional(lookup));tag.put("OutputFluid",outputFluid.saveOptional(lookup));return tag;}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    // Live display packets must not use loadAdditional: inventory is synchronized by the menu.
    @Override public void onDataPacket(net.minecraft.network.Connection connection,ClientboundBlockEntityDataPacket packet,HolderLookup.Provider lookup){handleUpdateTag(packet.getTag(),lookup);}
    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider lookup){displayKind=tag.getInt("DisplayKind");status=tag.getInt("Status");inputFluid=FluidStack.parseOptional(lookup,tag.getCompound("InputFluid"));outputFluid=FluidStack.parseOptional(lookup,tag.getCompound("OutputFluid"));}
    public static CompoundTag saveStack(ItemStack stack,HolderLookup.Provider lookup){var tag=new CompoundTag();if(!stack.isEmpty()){tag.put("Stack",stack.copyWithCount(1).save(lookup));tag.putInt("Count",stack.getCount());}return tag;}
    public static ItemStack loadStack(CompoundTag tag,HolderLookup.Provider lookup){var stack=ItemStack.parseOptional(lookup,tag.getCompound("Stack"));return stack.copyWithCount(Math.max(0,tag.getInt("Count")));}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){
        super.saveAdditional(tag,lookup);var list=new ListTag();for(var stack:items)list.add(saveStack(stack,lookup));tag.put("AdaptiveItems",list);
        tag.put("InputFluid",inputFluid.saveOptional(lookup));tag.put("OutputFluid",outputFluid.saveOptional(lookup));
        tag.put("ResearchDecode",research().save(lookup));
        tag.putBoolean("AutoExport",autoExport);tag.putInt("OutputSides",outputSides);tag.putDouble("StoredAE",stored);
        if(work!=null)tag.put("AdaptiveWork",work.save(lookup));else if(unresolvedWork!=null)tag.put("AdaptiveWork",unresolvedWork.copy());multiplication.save(tag,lookup);mainNode.saveToNBT(tag);
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){
        super.loadAdditional(tag,lookup);items=NonNullList.withSize(SIZE,ItemStack.EMPTY);var list=tag.getList("AdaptiveItems",Tag.TAG_COMPOUND);
        for(int i=0;i<Math.min(SIZE,list.size());i++)items.set(i,loadStack(list.getCompound(i),lookup));
        inputFluid=FluidStack.parseOptional(lookup,tag.getCompound("InputFluid"));outputFluid=FluidStack.parseOptional(lookup,tag.getCompound("OutputFluid"));
        autoExport=tag.getBoolean("AutoExport");outputSides=tag.getInt("OutputSides")&63;stored=tag.getDouble("StoredAE");if(!Double.isFinite(stored)||stored<0)stored=0;
        work=null;unresolvedWork=null;
        if(tag.contains("AdaptiveWork"))try{work=new Work(tag.getCompound("AdaptiveWork"),lookup);}catch(RuntimeException error){unresolvedWork=tag.getCompound("AdaptiveWork").copy();NativeRecipes.report("saved work",error);}
        research.load(tag.getCompound("ResearchDecode"),getItem(MACHINE),lookup);
        multiplication.load(tag,lookup);mainNode.loadFromNBT(tag);displayKind=kind().ordinal();
    }
    private final class Work {
        int ticks,duration;double paid,total;boolean boosted=MultiplicationUpgrade.active(AdaptiveCompactFactoryBlockEntity.this);
        String quotaKey="";int quotaCopies;
        List<ItemStack> reserved=new ArrayList<>(),products=new ArrayList<>();FluidStack reservedFluid=FluidStack.EMPTY,fluid=FluidStack.EMPTY;
        Map<AEKey,Long> lightning=new LinkedHashMap<>(),lightningPaid=new LinkedHashMap<>();
        Work(){}
        Work(CompoundTag tag,HolderLookup.Provider lookup){
            ticks=tag.getInt("Ticks");duration=Math.max(1,tag.getInt("Duration"));paid=tag.getDouble("Paid");total=tag.getDouble("Total");boosted=tag.getBoolean("Boosted");
            quotaKey=tag.getString("QuotaKey");quotaCopies=Math.max(0,tag.getInt("QuotaCopies"));
            for(var entry:tag.getList("Reserved",Tag.TAG_COMPOUND))reserved.add(loadStack((CompoundTag)entry,lookup));
            for(var entry:tag.getList("Products",Tag.TAG_COMPOUND))products.add(loadStack((CompoundTag)entry,lookup));
            reservedFluid=FluidStack.parseOptional(lookup,tag.getCompound("ReservedFluid"));fluid=FluidStack.parseOptional(lookup,tag.getCompound("Fluid"));
            lightning=com.appliedmoremachines.factory.FactoryAmounts.load(tag.getList("Lightning",Tag.TAG_COMPOUND),lookup);
            lightningPaid=com.appliedmoremachines.factory.FactoryAmounts.load(tag.getList("LightningPaid",Tag.TAG_COMPOUND),lookup);
            if(lightning==null||lightningPaid==null)throw new IllegalStateException("Missing native lightning key for saved adaptive work");
            lightning=new LinkedHashMap<>(lightning);lightningPaid=new LinkedHashMap<>(lightningPaid);
        }
        CompoundTag save(HolderLookup.Provider lookup){var tag=new CompoundTag();tag.putInt("Ticks",ticks);tag.putInt("Duration",duration);tag.putDouble("Paid",paid);tag.putDouble("Total",total);tag.putBoolean("Boosted",boosted);
            tag.putString("QuotaKey",quotaKey);tag.putInt("QuotaCopies",quotaCopies);
            var r=new ListTag();for(var stack:reserved)r.add(saveStack(stack,lookup));tag.put("Reserved",r);var p=new ListTag();for(var stack:products)p.add(saveStack(stack,lookup));tag.put("Products",p);
            tag.put("ReservedFluid",reservedFluid.saveOptional(lookup));tag.put("Fluid",fluid.saveOptional(lookup));
            tag.put("Lightning",com.appliedmoremachines.factory.FactoryAmounts.save(lightning,lookup));tag.put("LightningPaid",com.appliedmoremachines.factory.FactoryAmounts.save(lightningPaid,lookup));return tag;}
    }
}
