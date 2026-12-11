package com.appliedmoremachines;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import com.appliedmoremachines.dissolution.DissolutionEnergyStorage;
import com.appliedmoremachines.factory.FactoryEnergy;
import com.appliedmoremachines.grower.TimeCrystalGrowerItems;
import com.appliedmoremachines.processing.MachineTime;
import com.appliedmoremachines.production.MachineUpgradeRules;
import java.util.LinkedHashMap;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

public final class ParticleColliderBlockEntity extends BaseContainerBlockEntity
        implements MachineTime.Target, appeng.api.networking.security.IActionHost {
    public static final int OUTPUT=2, UPGRADE=3, SIZE=7, CAPACITY=8_000_000;
    static final String TARGET="ae2mm:ae_particle_collider";
    private static final IGridNodeListener<ParticleColliderBlockEntity> LISTENER = new IGridNodeListener<>() {
        @Override public void onSaveChanges(ParticleColliderBlockEntity host,IGridNode node) { host.setChanged(); }
    };
    private NonNullList<ItemStack> items=NonNullList.withSize(SIZE,ItemStack.EMPTY);
    private final boolean main;
    private final IManagedGridNode node;
    private final IActionSource source=IActionSource.ofMachine(this);
    private final MachineTime.State time=new MachineTime.State();
    private final DissolutionEnergyStorage energy=new DissolutionEnergyStorage(this::setChanged,CAPACITY);
    private final InfusionForgeEnergyStorage forge=new InfusionForgeEnergyStorage(energy);
    private final LinkedHashMap<AEItemKey,Long> waiting=new LinkedHashMap<>();
    private Batch batch;
    private double credit;
    private long started=-1, cooledUntil;
    private boolean online;
    private boolean processingReady;
    private int duration;
    private ItemStack[] models={ItemStack.EMPTY,ItemStack.EMPTY};
    private record Batch(ResourceLocation id, AEItemKey a, AEItemKey b, int count, int laps, int rate) {
        long fee() { return (long)laps*laps*count; }
        boolean fits(ItemStack aStack,ItemStack bStack) {
            return a.matches(aStack) && b.matches(bStack) && aStack.getCount()>=count && bStack.getCount()>=count;
        }
    }

    public ParticleColliderBlockEntity(BlockPos pos,BlockState state) {
        super(ModBlockEntities.AE_PARTICLE_COLLIDER.get(),pos,state);
        main=ParticleColliderBlock.isCore(state);
        node=GridHelper.createManagedNode(this,LISTENER).setInWorldNode(!main).setTagName("Node")
                .setIdlePowerUsage(0).setVisualRepresentation(ModBlocks.AE_PARTICLE_COLLIDER_ITEM.get());
        if (main) node.setFlags(GridFlags.REQUIRE_CHANNEL);
        else node.setExposedOnSides(ParticleColliderBlock.portSides(state));
    }

    @Override public MachineTime.State machineTime() { return time; }
    @Override public boolean acceptsMachineTime() { return false; }
    @Override public IGridNode getActionableNode() { return node.getNode(); }
    public boolean online() { return online; }
    public long started() { return started; }
    public long cooledUntil() { return cooledUntil; }
    public int duration() { return duration; }
    public ItemStack model(int slot) { return models[slot]; }
    public double storedAE() { return energy.getAECurrentPower(); }
    int progress() { return started<0 || level==null || duration<=0 ? 0 : (int)Math.clamp((level.getGameTime()-started)*1000L/duration,0,1000); }
    boolean locked() { return batch!=null; }
    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> stacks) { items=stacks; }
    @Override protected Component getDefaultName() { return Component.translatable("block.ae2mm.ae_particle_collider"); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) { return new ParticleColliderMenu(id,inventory,this); }
    @Override public boolean stillValid(Player player) { return main && !isRemoved() && super.stillValid(player); }

    @Override public boolean canPlaceItem(int slot,ItemStack stack) {
        if (slot==OUTPUT || stack.isEmpty()) return false;
        if (slot>=UPGRADE) return TimeCrystalGrowerItems.speedSteps(stack)>0 && MachineUpgradeRules.allowed(level,TARGET,stack);
        return !locked() && ColliderRecipes.get(level).stream().anyMatch(r->r.first().test(stack)||r.second().test(stack));
    }

    @Override public ItemStack removeItem(int slot,int count) {
        if (locked() && slot<OUTPUT) return ItemStack.EMPTY;
        var result=super.removeItem(slot,Math.min(count,getItem(slot).getMaxStackSize()));
        if (!result.isEmpty()) changed(slot);
        return result;
    }

    @Override public ItemStack removeItemNoUpdate(int slot) {
        if (locked() && slot<OUTPUT) return ItemStack.EMPTY;
        if (slot==OUTPUT) return removeItem(slot,getItem(slot).getMaxStackSize());
        var result=super.removeItemNoUpdate(slot);
        if (!result.isEmpty()) changed(slot);
        return result;
    }

    @Override public void setItem(int slot,ItemStack stack) {
        if (slot<OUTPUT && locked()) return;
        items.set(slot,stack.copyWithCount(Math.min(stack.getCount(),slot==OUTPUT?64:slot>=UPGRADE?1:stack.getMaxStackSize())));
        changed(slot);
    }

    private void changed(int slot) {
        setChanged();
        if (slot<OUTPUT && level instanceof ServerLevel && main) sync();
    }

    void setOwner(Player player) { if (player!=null) node.setOwningPlayer(player); }

    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel) GridHelper.onFirstTick(this,host->{
            if (host.isRemoved() || host.node.isReady()) return;
            if (host.main) {
                host.node.create(host.level,host.worldPosition);
                host.linkPorts();
            } else {
                var core=host.core();
                if (core!=null) host.link(core);
            }
        });
    }

    @Override public void setRemoved() { node.destroy(); super.setRemoved(); }
    @Override public void onChunkUnloaded() { node.destroy(); super.onChunkUnloaded(); }

    ParticleColliderBlockEntity core() {
        if (isRemoved() || level==null) return null;
        if (main) return this;
        var pos=ParticleColliderBlock.center(worldPosition,getBlockState());
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof ParticleColliderBlockEntity core && !core.isRemoved()
                && core.main && core.getBlockState().getValue(ParticleColliderBlock.FACING)==getBlockState().getValue(ParticleColliderBlock.FACING) ? core : null;
    }

    private void linkPorts() {
        for (var off:ParticleColliderBlock.PORT_OFFSETS) {
            var pos=worldPosition.offset(off);
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof ParticleColliderBlockEntity port && port.core()==this) port.link(this);
        }
    }

    private void link(ParticleColliderBlockEntity core) {
        var root=core.node.getNode();
        if (root==null) return;
        if (!node.isReady()) node.create(level,worldPosition);
        var edge=node.getNode();
        if (edge==null) return;
        if (edge.getConnections().stream().noneMatch(c->c.getOtherSide(edge)==root)) {
            GridHelper.createConnection(edge,root);
            level.invalidateCapabilities(worldPosition);
        }
        if (!edge.getConnectedSides().isEmpty()) return;
        var sides=ParticleColliderBlock.portSides(getBlockState());
        for (var side:sides) {
            var neighbor=worldPosition.relative(side);
            if (!level.hasChunkAt(neighbor) || GridHelper.getExposedNode(level,neighbor,side.getOpposite())==null) continue;
            // A cable can finish loading before this in-world node is exposed.
            node.setExposedOnSides(Set.of()).setExposedOnSides(sides);
            break;
        }
    }

    private boolean open(Direction side) { return !main && side!=null && ParticleColliderBlock.portSides(getBlockState()).contains(side); }
    public appeng.api.networking.IInWorldGridNodeHost host() {
        return main ? null : dir->open(dir) && core()!=null ? node.getNode() : null;
    }
    public net.neoforged.neoforge.energy.IEnergyStorage fe(Direction side) {
        var master=open(side)?core():null;
        return master==null?null:master.forge;
    }
    public IItemHandler logistics(Direction side) {
        return open(side) && core()!=null ? new IItemHandler() {
            @Override public int getSlots() { return 3; }
            @Override public ItemStack getStackInSlot(int slot) {
                java.util.Objects.checkIndex(slot,3);
                var be=core();
                if (be==null) return ItemStack.EMPTY;
                var s=be.getItem(slot);
                return s.copyWithCount(Math.min(s.getCount(),s.getMaxStackSize()));
            }
            @Override public int getSlotLimit(int slot) { java.util.Objects.checkIndex(slot,3); return 64; }
            @Override public boolean isItemValid(int slot,ItemStack stack) { var be=core(); return slot>=0 && slot<2 && be!=null && be.canPlaceItem(slot,stack); }
            @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
                var be=core();
                if (be==null || !isItemValid(slot,stack)) return stack;
                var present=be.getItem(slot);
                if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(stack,present)) return stack;
                int count=Math.max(0,Math.min(stack.getCount(),stack.getMaxStackSize()-present.getCount()));
                if (!simulate && count>0) be.setItem(slot,stack.copyWithCount(present.getCount()+count));
                return stack.copyWithCount(stack.getCount()-count);
            }
            @Override public ItemStack extractItem(int slot,int amount,boolean simulate) {
                var be=core();
                if (be==null || slot!=OUTPUT || amount<=0) return ItemStack.EMPTY;
                var s=be.getItem(slot);
                int count=Math.min(amount,Math.min(s.getMaxStackSize(),s.getCount()));
                return simulate?s.copyWithCount(count):be.removeItem(slot,count);
            }
        } : null;
    }

    private IGrid attachedGrid() {
        var root=node.getNode();
        if (root==null) return null;
        for (var link:root.getConnections()) {
            var peer=link.getOtherSide(root);
            if (!ownsNode(peer)) return root.getGrid();
            for (var portLink:peer.getConnections()) {
                if (!ownsNode(portLink.getOtherSide(peer))) return root.getGrid();
            }
        }
        return null;
    }

    private boolean ownsNode(IGridNode candidate) {
        return candidate.getOwner() instanceof ParticleColliderBlockEntity part && (part==this
                || !part.main && part.level==level
                && ParticleColliderBlock.center(part.worldPosition,part.getBlockState()).equals(worldPosition));
    }

    public void serverTick() {
        if (!MachineTime.enter(this) || !(level instanceof ServerLevel world)) return;
        long now=world.getGameTime();
        if (now%20==0 && node.isReady()) linkPorts();
        var attached=attachedGrid();
        boolean flowing=attached!=null && attached.getEnergyService().isNetworkPowered();
        boolean ready=flowing && node.isActive();
        var grid=ready?attached:null;
        if (online!=flowing || processingReady!=ready) {
            online=flowing;
            processingReady=ready;
            if (!ready) started=-1;
            sync();
        }
        if (cooledUntil!=0 && now>=cooledUntil) { cooledUntil=0; sync(); }
        if (grid==null || cooledUntil>now) return;
        if (!waiting.isEmpty()) {
            if (now%10==0) deliver(grid);
            if (!waiting.isEmpty()) return;
        }
        var a=items.get(0); var b=items.get(1);
        if (a.isEmpty() || b.isEmpty()) return;
        var recipe=ColliderRecipes.get(world).stream().filter(r->r.matches(a,b) && (batch==null || r.id().equals(batch.id))).findFirst().orElse(null);
        if (batch!=null && (recipe==null || recipe.laps()!=batch.laps || !batch.fits(a,b))) {
            batch=null; started=-1; duration=0; setChanged(); sync(); return;
        }
        if (recipe==null) return;
        if (batch==null) {
            long per=recipe.fee();
            int max=(int)Math.min(Math.min(64,Math.min(a.getCount(),b.getCount())),(1L<<53)/per);
            if (max<=0) return;
            var network=FactoryEnergy.source(grid,source);
            double available=credit+networkAvailable(network,per*max)+storedAE();
            int count=Math.min(max,(int)(available/per));
            if (count<=0) return;
            var plan=new Batch(recipe.id(),AEItemKey.of(a),AEItemKey.of(b),count,recipe.laps(),lapRate());
            if (!pay(network,plan.fee())) return;
            batch=plan;
            duration=ColliderCycle.duration(batch.laps,batch.rate);
            setChanged();
        }
        if (started<0) { started=now; sync(); return; }
        if (now-started<duration) return;
        int count=batch.count;
        items.get(0).shrink(count); items.get(1).shrink(count);
        for (var stack:recipe.results()) waiting.merge(AEItemKey.of(stack),(long)stack.getCount()*count,Long::sum);
        batch=null; started=-1; duration=0; cooledUntil=now+ColliderCycle.COOLDOWN;
        deliver(grid);
        world.playSound(null,worldPosition,SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS,0.65F,1F);
        setChanged(); sync();
    }

    private int lapRate() {
        int rate=400;
        for (int slot=UPGRADE;slot<SIZE;slot++) {
            var stack=items.get(slot);
            if (!MachineUpgradeRules.allowed(level,TARGET,stack)) continue;
            rate+=switch(TimeCrystalGrowerItems.speedSteps(stack)) {case 1->100;case 2->400;default->0;};
        }
        return rate;
    }

    private static double networkAvailable(FactoryEnergy.Source network,double cost) {
        double ae=network.ae(cost,true), ratio=network.aePerFe();
        return ae+(ratio>0 && Double.isFinite(ratio)?network.fe((long)Math.floor(Math.max(0,cost-ae)/ratio),true)*ratio:0);
    }

    private boolean pay(FactoryEnergy.Source network,long cost) {
        double due=Math.max(0,cost-credit);
        if (networkAvailable(network,due)+storedAE()+1e-6<due) return false;
        if (due>0) {
            double ae=Math.clamp(network.ae(due,false),0,due);
            due-=ae; credit+=ae;
            double ratio=network.aePerFe();
            if (due>0 && Double.isFinite(ratio) && ratio>0) {
                long request=(long)Math.floor(due/ratio);
                double fe=Math.clamp(network.fe(request,false),0,request)*ratio;
                due-=fe; credit+=fe;
            }
            credit+=energy.extractAEPower(due,Actionable.MODULATE,PowerMultiplier.ONE);
            setChanged();
        }
        if (credit+1e-6<cost) return false;
        credit=Math.max(0,credit-cost);
        return true;
    }

    private void deliver(IGrid grid) {
        var it=waiting.entrySet().iterator();
        while (it.hasNext()) {
            var entry=it.next(); var key=entry.getKey(); long prior=entry.getValue(), count=prior;
            count-=Math.clamp(grid.getStorageService().getInventory().insert(key,count,Actionable.MODULATE,source),0,count);
            var stack=items.get(OUTPUT);
            if (count>0 && (stack.isEmpty() || key.matches(stack))) {
                int moved=(int)Math.min(count,64-stack.getCount());
                if (moved>0) { items.set(OUTPUT,key.toStack(stack.getCount()+moved)); count-=moved; }
            }
            if (count==0) it.remove(); else entry.setValue(count);
            if (count!=prior) setChanged();
        }
    }

    void drop(ServerLevel world) {
        if (!main) return;
        for (var stack:items) if (!stack.isEmpty()) dropKey(world,AEItemKey.of(stack),stack.getCount());
        waiting.forEach((key,count)->dropKey(world,key,count));
        items.clear(); waiting.clear();
    }

    private void dropKey(ServerLevel world,AEItemKey key,long count) {
        while (count>0) {
            int size=(int)Math.min(count,key.getMaxStackSize());
            Block.popResource(world,worldPosition,key.toStack(size)); count-=size;
        }
    }

    private void sync() {
        if (!(level instanceof ServerLevel) || !main) return;
        var state=getBlockState();
        level.sendBlockUpdated(worldPosition,state,state,Block.UPDATE_CLIENTS);
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag=new CompoundTag();
        tag.putBoolean("Online",online); tag.putLong("Start",started); tag.putLong("Cool",cooledUntil); tag.putInt("Duration",duration);
        for (int i=0;i<2;i++) if (!items.get(i).isEmpty()) tag.put("Model"+i,items.get(i).copyWithCount(1).save(lookup));
        return tag;
    }
    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider lookup) {
        online=tag.getBoolean("Online"); started=tag.contains("Start")?tag.getLong("Start"):-1;
        cooledUntil=tag.getLong("Cool"); duration=tag.getInt("Duration");
        for (int i=0;i<2;i++) models[i]=ItemStack.parseOptional(lookup,tag.getCompound("Model"+i));
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public void onDataPacket(Connection connection,ClientboundBlockEntityDataPacket packet,HolderLookup.Provider lookup) { handleUpdateTag(packet.getTag(),lookup); }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.saveAdditional(tag,lookup); node.saveToNBT(tag);
        if (!main) return;
        var serial=NonNullList.withSize(SIZE,ItemStack.EMPTY);
        for (int i=0;i<SIZE;i++) serial.set(i,i==OUTPUT?items.get(i).copyWithCount(1):items.get(i));
        ContainerHelper.saveAllItems(tag,serial,lookup);
        tag.putInt("OutputCount",items.get(OUTPUT).getCount());
        tag.putDouble("Energy",storedAE()); tag.putDouble("Credit",credit); tag.putLong("CooldownUntil",cooledUntil);
        var pending=new ListTag();
        waiting.forEach((key,count)->{ var row=new CompoundTag(); row.put("Key",key.toTag(lookup)); row.putLong("Count",count); pending.add(row); });
        tag.put("Waiting",pending);
        if (batch!=null) {
            var paid=new CompoundTag(); paid.putString("ID",batch.id.toString()); paid.put("A",batch.a.toTag(lookup)); paid.put("B",batch.b.toTag(lookup));
            paid.putInt("Count",batch.count); paid.putInt("Laps",batch.laps); paid.putInt("Rate",batch.rate);
            tag.put("Paid",paid);
        }
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.loadAdditional(tag,lookup); node.loadFromNBT(tag);
        if (!main) return;
        items=NonNullList.withSize(SIZE,ItemStack.EMPTY); ContainerHelper.loadAllItems(tag,items,lookup);
        if (tag.contains("OutputCount")) items.get(OUTPUT).setCount(Math.clamp(tag.getInt("OutputCount"),0,64));
        energy.load(tag.getDouble("Energy")); credit=tag.getDouble("Credit");
        if (!Double.isFinite(credit) || credit<0 || credit>(1L<<53)) credit=0;
        online=false; processingReady=false; started=-1; duration=0; batch=null; cooledUntil=tag.getLong("CooldownUntil");
        waiting.clear();
        for (Tag row:tag.getList("Waiting",Tag.TAG_COMPOUND)) {
            var c=(CompoundTag)row; var key=AEItemKey.fromTag(lookup,c.getCompound("Key")); long n=c.getLong("Count");
            if (key!=null && n>0 && n<=64L*Integer.MAX_VALUE) waiting.put(key,n);
        }
        var paid=tag.getCompound("Paid");
        if (!paid.isEmpty()) {
            var id=ResourceLocation.tryParse(paid.getString("ID"));
            var a=AEItemKey.fromTag(lookup,paid.getCompound("A")); var b=AEItemKey.fromTag(lookup,paid.getCompound("B"));
            int count=paid.getInt("Count"), laps=paid.getInt("Laps"), rate=paid.getInt("Rate");
            if (id!=null && a!=null && b!=null && count>=1 && count<=64 && laps>0 && rate>=400 && rate<=2000) {
                var saved=new Batch(id,a,b,count,laps,rate);
                if (saved.fits(items.get(0),items.get(1))) { batch=saved; duration=ColliderCycle.duration(laps,rate); }
            }
        }
    }
}
