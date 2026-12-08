package com.appliedmoremachines;

import com.appliedmoremachines.processing.MachineTime;

import appeng.api.config.*;
import appeng.api.networking.*;
import appeng.api.networking.energy.IAEPowerStorage;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.*;
import appeng.api.storage.MEStorage;
import appeng.me.helpers.*;
import com.appliedmoremachines.adaptive.*;
import com.appliedmoremachines.automation.BulkItemExport;
import appeng.api.AECapabilities;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.helpers.patternprovider.PatternProviderLogic;
import com.appliedmoremachines.mixin.ProviderReturnAccess;
import com.appliedmoremachines.factory.FactoryEnergy;
import com.appliedmoremachines.integration.FakeDataFlow;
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
        implements IGridConnectedBlockEntity, IAEPowerStorage, WorldlyContainer, MultiplicationHost, MachineTime.Target, MaterialOrderHost {
    private final MachineTime.State machineTime = new MachineTime.State();
    @Override public MachineTime.State machineTime() { return machineTime; }
    public static final int OUTPUT=9, MACHINE=10, MATRIX=11, UPGRADE=12, SIZE=16;
    public static final int IDLE=0, BLOCKAGE=1, ENERGY=2, RUNNING=3, RESIDUE=4, LIGHTNING=5, FAKE_LIMIT=6, LIGHTNING_STORAGE=7;
    public static final int CATALYZER_STORAGE=8;
    private NonNullList<ItemStack> items=NonNullList.withSize(SIZE,ItemStack.EMPTY);
    private final MultiplicationUpgrade multiplication=new MultiplicationUpgrade(this);
    private final AdaptiveFusion fusion = new AdaptiveFusion(this);
    private final IEnergyStorage forgeEnergy=new InfusionForgeEnergyStorage(this);
    private final IManagedGridNode mainNode=GridHelper.createManagedNode(this,BlockEntityNodeListener.INSTANCE)
            .setInWorldNode(true).setFlags(GridFlags.REQUIRE_CHANNEL).setTagName("MainNode")
            .setIdlePowerUsage(0).setExposedOnSides(EnumSet.allOf(Direction.class))
            .setVisualRepresentation(ModBlocks.AE_ADAPTIVE_COMPACT_FACTORY.get()).addService(IAEPowerStorage.class,this);
    private FluidStack inputFluid=FluidStack.EMPTY,outputFluid=FluidStack.EMPTY;
    private double stored;
    private boolean autoExport,autoPullTeslaDust;
    private boolean catalyzerDust, catalyzerDirect, catalyzerReplacing;
    private ItemStack catalyzerSelection = ItemStack.EMPTY;
    private int outputSides,status,displayKind;
    private final ResearchNoteDecoder research = new ResearchNoteDecoder();
    private Work work;
    private final AdaptiveRecipeMatches recipeMatches = new AdaptiveRecipeMatches();
    private CompoundTag unresolvedWork;
    private int lastStatus=-1,lastKind=-1;
    private boolean displayTeslaExtreme,lastTeslaExtreme,runningTeslaExtreme;
    private FluidStack lastInput=FluidStack.EMPTY,lastOutput=FluidStack.EMPTY;
    private final ContainerData settings=new ContainerData() {
        public int get(int i) { return switch(i) { case 0 -> autoExport?1:0; case 1 -> outputSides;
            case 2 -> work==null?0:work.ticks; case 3 -> work==null?0:work.duration;
            case 4 -> machineLocked()?1:0; case 5 -> getAEMaxPower()>0?(int)Math.min(100,stored*100/getAEMaxPower()):0;
            case 6 -> research().ticks(); case 7 -> research().running()?1:0; case 8 -> isNetworkOnline()?1:0;
            case 9 -> autoPullTeslaDust?1:0; case 10 -> matrixLocked()?1:0; default -> 0; }; }
        public void set(int i,int value) { if(i==0)autoExport=value!=0; else if(i==1)outputSides=value&63; else if(i==9)autoPullTeslaDust=value!=0; setChanged(); }
        public int getCount() { return 11; }
    };
    public AdaptiveCompactFactoryBlockEntity(BlockPos pos,BlockState state) { super(ModBlockEntities.AE_ADAPTIVE_COMPACT_FACTORY.get(),pos,state); }
    public appeng.api.implementations.blockentities.PatternContainerGroup installedMachineGroup() {
        var stack = getItem(MACHINE);
        var kind = AdaptiveKind.of(stack);
        if (kind == AdaptiveKind.NONE || kind.isSelf() || !kind.isFake() && !(stack.getItem() instanceof net.minecraft.world.item.BlockItem)) return null;
        var item = new ItemStack(stack.getItem());
        return new appeng.api.implementations.blockentities.PatternContainerGroup(AEItemKey.of(item), item.getHoverName(), java.util.List.of());
    }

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
    public boolean teslaAutoPull() { return autoPullTeslaDust; }
    public boolean displayTeslaExtreme() { return displayTeslaExtreme; }
    public boolean teslaExtremeMode() { return kind()==AdaptiveKind.TESLA && matrix(getItem(MATRIX)); }
    public boolean matrixLocked() { return kind()==AdaptiveKind.OVERLOAD && (work!=null || unresolvedWork!=null); }
    public record TeslaTelemetry(long highVoltage,long extremeHighVoltage,long storedFe) {}
    public TeslaTelemetry teslaTelemetry() {
        long fe=(long)Math.max(0,PowerUnit.AE.convertTo(PowerUnit.FE,stored));
        var grid=isNetworkOnline()?mainNode.getGrid():null;
        try {
            if(grid!=null&&TeslaCoilNative.available()){
                var stacks=grid.getStorageService().getCachedInventory();
                return new TeslaTelemetry(Math.max(0,stacks.get(TeslaCoilNative.outputKey(false))),
                        Math.max(0,stacks.get(TeslaCoilNative.outputKey(true))),fe);
            }
        }catch(RuntimeException | LinkageError error){NativeRecipes.report("tesla telemetry",error);}
        return new TeslaTelemetry(0,0,fe);
    }
    public int itemLimit(ItemStack stack) {
        if (kind().isCatalyzer()) return CrystalCatalyzerRecipes.CATALYST_LIMIT;
        if(kind()==AdaptiveKind.TESLA) return teslaMaterialLimit();
        return kind().itemLimit(stack)*machines();
    }
    public int slotLimit(int slot, ItemStack stack) {
        if (kind().isFake()) {
            var custom = com.appliedmoremachines.processing.MachineProcessingRecipes.forMachine(level, kind().fakeTier().id);
            if (slot == OUTPUT) return custom.outputLimit() == 0 ? Math.min(64, stack.getMaxStackSize()) : custom.outputLimit();
            if (slot >= 0 && slot < kind().inputs && custom.inputLimit() > 0
                    && (kind() != AdaptiveKind.REAL || !FakeDataFlow.isCarrier(stack) && FakeDataFlow.wrappedData(stack) == null))
                return Math.max(itemLimit(stack), custom.inputLimit());
        }
        if (kind() == AdaptiveKind.REAL && slot >= 0 && slot < kind().inputs
                && (FakeDataFlow.isCarrier(stack) || FakeDataFlow.wrappedData(stack) != null)) return 1;
        if (!kind().isCatalyzer()) return itemLimit(stack);
        if (slot == OUTPUT) return CrystalCatalyzerRecipes.OUTPUT_LIMIT * machines();
        return CrystalCatalyzerRecipes.CATALYST_LIMIT;
    }
    public boolean catalyzerDust() { return catalyzerDust; }
    public boolean catalyzerDirect() { return catalyzerDirect; }
    public ItemStack catalyzerSelection() { return catalyzerSelection.copy(); }
    public void toggleCatalyzerMode() {
        catalyzerDust = !catalyzerDust;
        cancelCatalyzerPlan();
        setChanged();
    }
    public void toggleCatalyzerDirect() { catalyzerDirect = !catalyzerDirect; setChanged(); }
    public void selectCatalyzer(ItemStack choice) {
        if (ItemStack.isSameItemSameComponents(catalyzerSelection, choice)) {
            catalyzerSelection = ItemStack.EMPTY;
            catalyzerReplacing = false;
        } else {
            catalyzerReplacing |= !catalyzerSelection.isEmpty() || !getItem(0).isEmpty()
                    && !ItemStack.isSameItemSameComponents(getItem(0), choice);
            catalyzerSelection = choice.copyWithCount(1);
            cancelCatalyzerPlan();
        }
        setChanged();
    }
    @Override public boolean canConfirmMaterialOrder(Player player) {
        return !player.isSpectator() && player.getAbilities().mayBuild && stillValid(player)
                && level.mayInteract(player, worldPosition) && kind().isCatalyzer() && !catalyzerSelection.isEmpty() && isNetworkOnline();
    }
    @Override public void returnToMainMenu(Player player, appeng.menu.ISubMenu menu) {
        if (canConfirmMaterialOrder(player)) openMachineMenu(player);
    }
    @Override public ItemStack getMainMenuIcon() { return new ItemStack(getBlockState().getBlock()); }

    boolean orderCatalyzerFill(net.minecraft.server.level.ServerPlayer player) {
        if (!canConfirmMaterialOrder(player)) return false;
        var grid = mainNode.getGrid();
        if (grid == null) return false;
        var storage = grid.getStorageService().getInventory();
        var source = IActionSource.ofMachine(this);
        if (!pullCatalyzerInputs(storage, source) && catalyzerReplacing) return false;
        var present = getItem(0);
        int current = ItemStack.isSameItemSameComponents(present, catalyzerSelection) ? present.getCount() : 0;
        var key = AEItemKey.of(catalyzerSelection);
        int room = Math.max(0, slotLimit(0, catalyzerSelection) - current);
        long shortage = room - Math.clamp(storage.extract(key, room, Actionable.SIMULATE, source), 0, room);
        return shortage > 0 && EnergyHubCrafting.open(this, player, java.util.Map.of(key, shortage));
    }
    private void cancelCatalyzerPlan() {
        if (work != null && work.catalyzer && work.reservedFluid.isEmpty() && !work.catalyzerProduced) work = null;
    }
    private int teslaMaterialLimit() {
        long multiplier=1L;
        for(int i=UPGRADE;i<SIZE;i++) multiplier+=switch(card(getItem(i))) { case 10 -> 1L; case 20 -> 2L; default -> 0L; };
        return Math.toIntExact(Math.min(Integer.MAX_VALUE,1024L*machines()*multiplier));
    }
    private int teslaParallel() {
        long result=machines();
        for(int i=UPGRADE;i<SIZE;i++) result+=switch(card(getItem(i))) { case 10 -> 1L; case 20 -> 2L; default -> 0L; };
        return Math.toIntExact(Math.min(Integer.MAX_VALUE,result));
    }
    public ContainerData getSettings() { return settings; }
    @Override public MultiplicationUpgrade multiplicationUpgrade() { return multiplication; }
    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> items) { this.items=items; }
    @Override protected Component getDefaultName() { return Component.translatable("block.ae2mm.ae_adaptive_compact_factory"); }
    @Override protected AbstractContainerMenu createMenu(int id,Inventory inventory) {
        return kind().isFusion() ? new CraftingCoreMenu(id, inventory, this) : new AdaptiveCompactFactoryMenu(id,inventory,this);
    }
    public AdaptiveFusion fusion() { return fusion; }
    public void openMachineMenu(Player player) {
        if (kind().isFusion()) player.openMenu(this);
        else player.openMenu(this, worldPosition);
    }
    @Override public int getMaxStackSize() { return kind().isCatalyzer()?CrystalCatalyzerRecipes.CATALYST_LIMIT:kind()==AdaptiveKind.TESLA?teslaMaterialLimit():(kind()==AdaptiveKind.SIMULATION?SimulationRoomNative.SLOT_LIMIT:kind()==AdaptiveKind.OVERLOAD?16384:kind().isFake()?512:64)*machines(); }
    @Override public int getMaxStackSize(ItemStack stack) { return ResearchNotes.isNote(stack)?1:itemLimit(stack); }
    @Override public void setItem(int slot,ItemStack stack) { items.set(slot,stack); if(slot==MACHINE)machineContentsChanged(); setChanged(); }
    @Override public ItemStack removeItem(int slot,int count) { var removed=super.removeItem(slot,count); if(slot==MACHINE)machineContentsChanged(); return removed; }
    @Override public ItemStack removeItemNoUpdate(int slot) { var removed=super.removeItemNoUpdate(slot); if(slot==MACHINE)machineContentsChanged(); return removed; }
    private void machineContentsChanged(){
        research.reset(getItem(MACHINE));stored=Math.min(stored,getAEMaxPower());
        if(kind()!=AdaptiveKind.TESLA)autoPullTeslaDust=false;
        if (!kind().isCatalyzer()) {
            catalyzerSelection = ItemStack.EMPTY;
            catalyzerDust = catalyzerDirect = catalyzerReplacing = false;
        }
        if(level!=null)level.invalidateCapabilities(worldPosition);
    }
    public static boolean matrix(ItemStack stack) { return TeslaCoilNative.isMatrix(stack); }
    public static int card(ItemStack stack) {
        if(stack.isEmpty())return 0;
        return switch(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()) { case "ae2:speed_card" -> 10; case "ae2cs:overload_card" -> 20; default -> 0; };
    }
    @Override public boolean canPlaceItem(int slot,ItemStack stack) {
        if(stack.isEmpty())return false;
        if (slot >= 0 && slot < kind().inputs && FakeDataFlow.wrappedData(stack) != null)
            return kind() == AdaptiveKind.REAL && stack.getCount() == 1;
        if (slot == 0 && kind().isCatalyzer()) return level == null || level.isClientSide || !catalyzerReplacing
                && (catalyzerSelection.isEmpty() || ItemStack.isSameItemSameComponents(catalyzerSelection, stack))
                && CrystalCatalyzerRecipes.known(level, stack);
        if(slot>=0 && slot<kind().inputs)return kind()==AdaptiveKind.TESLA?TeslaCoilNative.isDust(stack):true;
        if(slot==MACHINE)return acceptsMachine(stack) && (!machineLocked() || ItemStack.isSameItemSameComponents(getItem(MACHINE),stack));
        if(slot==MATRIX)return (kind()==AdaptiveKind.OVERLOAD||kind()==AdaptiveKind.TESLA||kind()==AdaptiveKind.SIMULATION||kind().isCatalyzer()) && matrix(stack) && !matrixLocked();
        return slot>=UPGRADE && slot<SIZE && card(stack)>0 && MachineUpgradeRules.allowed(this, stack);
    }
    public int installUpgradeCards(ItemStack stack) {
        if (!MachineUpgradeRules.allowed(this, stack)) return 0;
        if(card(stack)==0)return 0;
        int used=0;
        for(int i=UPGRADE;i<SIZE && used<stack.getCount();i++)if(getItem(i).isEmpty()){setItem(i,stack.copyWithCount(1));used++;}
        return used;
    }
    public boolean machineLocked() {
        if (kind().isFusion() && fusion.hasMaterials()) return true;
        if(work!=null || unresolvedWork!=null || multiplication.hasPending() || !inputFluid.isEmpty() || !outputFluid.isEmpty() || !getItem(MATRIX).isEmpty())return true;
        for(int i=0;i<=OUTPUT;i++)if(!getItem(i).isEmpty())return true;
        return false;
    }
    private record MachineRemovalPlan(Map<AEKey,Long> network, ItemStack matrix) {}
    public boolean canRemoveMachine(Player player) {
        if (player == null || level == null) return false;
        return level.isClientSide || (kind().isFusion() ? fusionRemovalPlan(player) != null : machineRemovalPlan(player) != null);
    }
    public boolean evacuateForMachineRemoval(Player player) {
        if (player != null && level != null && level.isClientSide) return true;
        if (kind().isFusion()) return evacuateFusion(player);
        var plan = machineRemovalPlan(player);
        if (plan == null) return false;
        var grid = mainNode.getGrid();
        var storage = grid == null ? null : grid.getStorageService().getInventory();
        var source = IActionSource.ofMachine(this);
        var fallback = new LinkedHashMap<AEKey,Long>();
        if (storage != null) {
            for (var entry : plan.network().entrySet()) {
                long accepted = storage.insert(entry.getKey(), entry.getValue(), Actionable.MODULATE, source);
                if (accepted < entry.getValue()) {
                    fallback.merge(entry.getKey(), entry.getValue() - Math.max(0, accepted), Math::addExact);
                }
            }
        }
        var matrix = removeItemNoUpdate(MATRIX);
        if (!matrix.isEmpty()) {
            insertPlayerInventory(player, matrix, false);
        }
        for (int slot = 0; slot <= OUTPUT; slot++) removeItemNoUpdate(slot);
        inputFluid = FluidStack.EMPTY;
        outputFluid = FluidStack.EMPTY;
        if (work != null) {
            releaseQuota(work.quotaKey, work.quotaCopies);
            work = null;
        }
        unresolvedWork = null;
        multiplication.clearPending();
        multiplication.retain(fallback);
        setChanged();
        syncDisplay();
        return true;
    }

    private Map<AEKey, Long> fusionRemovalPlan(Player player) {
        if (level == null || player == null || multiplication.hasUnresolvedPending()) return null;
        var network = new LinkedHashMap<AEKey, Long>(multiplication.pendingSnapshot());
        for (int slot = 0; slot <= CraftingCoreBlockEntity.CENTER_SLOT; slot++) {
            var stack = fusion.getItem(slot);
            if (slot == CraftingCoreBlockEntity.INJECTOR_SLOT) stack = placeFusionInjectors(copyPlayerBag(player), stack);
            if (!stack.isEmpty()) addNetwork(network, AEItemKey.of(stack), stack.getCount());
        }
        if (network.isEmpty()) return network;
        var grid = isNetworkOnline() ? mainNode.getGrid() : null;
        if (grid == null) return null;
        var storage = grid.getStorageService().getInventory();
        var source = IActionSource.ofMachine(this);
        for (var entry : network.entrySet()) {
            if (storage.insert(entry.getKey(), entry.getValue(), Actionable.SIMULATE, source) < entry.getValue()) return null;
        }
        return network;
    }

    private boolean evacuateFusion(Player player) {
        var plan = fusionRemovalPlan(player);
        if (plan == null) return false;
        var storage = plan.isEmpty() ? null : mainNode.getGrid().getStorageService().getInventory();
        var source = IActionSource.ofMachine(this);
        if (!multiplication.tick()) return false;
        for (int slot = 0; slot <= CraftingCoreBlockEntity.CENTER_SLOT; slot++) {
            if (slot == CraftingCoreBlockEntity.INJECTOR_SLOT) continue;
            var stack = fusion.getItem(slot);
            if (stack.isEmpty()) continue;
            int accepted = (int) Math.clamp(storage.insert(AEItemKey.of(stack), stack.getCount(), Actionable.MODULATE, source), 0, stack.getCount());
            fusion.removeItem(slot, accepted);
            if (!fusion.getItem(slot).isEmpty()) return false;
        }
        int injectorSlot = CraftingCoreBlockEntity.INJECTOR_SLOT;
        var bag = player.getInventory();
        var remainder = placeFusionInjectors(bag.items, fusion.getItem(injectorSlot));
        bag.setChanged();
        if (!remainder.isEmpty() && storage != null) {
            int accepted = (int) Math.clamp(storage.insert(AEItemKey.of(remainder), remainder.getCount(), Actionable.MODULATE, source), 0, remainder.getCount());
            remainder.shrink(accepted);
        }
        fusion.setItem(injectorSlot, remainder);
        if (remainder.isEmpty()) fusion.resetWork();
        return remainder.isEmpty();
    }

    public boolean canFitFusionMachineAfterEvacuation(Player player) {
        var bag = copyPlayerBag(player);
        placeFusionInjectors(bag, fusion.getItem(CraftingCoreBlockEntity.INJECTOR_SLOT));
        var machine = getItem(MACHINE);
        return bag.stream().anyMatch(slot -> slot.isEmpty() || ItemStack.isSameItemSameComponents(slot, machine)
                && slot.getCount() < slot.getMaxStackSize());
    }

    private static List<ItemStack> copyPlayerBag(Player player) {
        return new ArrayList<>(player.getInventory().items.stream().map(ItemStack::copy).toList());
    }

    private static ItemStack placeFusionInjectors(List<ItemStack> bag, ItemStack stack) {
        var remaining = stack.copy();
        for (int pass = 0; pass < 2; pass++) for (int slot = 0; slot < bag.size() && !remaining.isEmpty(); slot++) {
            var existing = bag.get(slot);
            if (pass == 0 ? existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, remaining) : !existing.isEmpty()) continue;
            int moved = Math.max(0, Math.min(remaining.getCount(), remaining.getMaxStackSize() - existing.getCount()));
            if (moved == 0) continue;
            bag.set(slot, remaining.copyWithCount(existing.getCount() + moved));
            remaining.shrink(moved);
        }
        return remaining;
    }
    private MachineRemovalPlan machineRemovalPlan(Player player) {
        if (level == null || level.isClientSide || player == null || unresolvedWork != null) return null;
        var network = new LinkedHashMap<AEKey,Long>();
        for (int slot = 0; slot <= OUTPUT; slot++) addNetwork(network, getItem(slot));
        for (var entry : multiplication.pendingSnapshot().entrySet()) addNetwork(network, entry.getKey(), entry.getValue());
        if (work != null) {
            for (var stack : work.reserved) addNetwork(network, stack);
            if (work.catalyzerProduced || work.ticks >= work.duration) for (var stack : work.products) addNetwork(network, stack);
            for (var entry : work.lightningOutput.entrySet()) addNetwork(network, entry.getKey(), entry.getValue());
            addNetwork(network, work.reservedFluid);
            if (work.ticks >= work.duration) addNetwork(network, work.fluid);
        }
        addNetwork(network, inputFluid);
        addNetwork(network, outputFluid);
        var matrix = getItem(MATRIX).copy();
        if (!matrix.isEmpty()) {
            var remainder = insertPlayerInventory(player, matrix, true);
            if (!remainder.isEmpty()) addNetwork(network, remainder);
        }
        if (network.isEmpty()) return new MachineRemovalPlan(network, matrix);
        if (!isNetworkOnline() || mainNode.getGrid() == null) return null;
        var storage = mainNode.getGrid().getStorageService().getInventory();
        var source = IActionSource.ofMachine(this);
        for (var entry : network.entrySet()) {
            if (storage.insert(entry.getKey(), entry.getValue(), Actionable.SIMULATE, source) < entry.getValue()) return null;
        }
        return new MachineRemovalPlan(network, matrix);
    }
    private static void addNetwork(Map<AEKey,Long> network, ItemStack stack) {
        if (stack.isEmpty()) return;
        var data = FakeDataFlow.wrappedData(stack);
        if (data != null && stack.getCount() == 1) addNetwork(network, data.what(), data.amount());
        else addNetwork(network, AEItemKey.of(stack), stack.getCount());
    }
    private static void addNetwork(Map<AEKey,Long> network, FluidStack fluid) {
        if (!fluid.isEmpty()) addNetwork(network, AEFluidKey.of(fluid), fluid.getAmount());
    }
    private static void addNetwork(Map<AEKey,Long> network, AEKey key, long amount) {
        if (amount > 0) network.merge(key, amount, Math::addExact);
    }
    private static ItemStack insertPlayerInventory(Player player, ItemStack stack, boolean simulate) {
        var remaining = stack.copy();
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize() && !remaining.isEmpty(); i++) {
            var present = inventory.getItem(i);
            if (present.isEmpty() || !ItemStack.isSameItemSameComponents(present, remaining)) continue;
            int limit = Math.min(inventory.getMaxStackSize(), present.getMaxStackSize());
            int amount = Math.min(remaining.getCount(), Math.max(0, limit - present.getCount()));
            if (amount <= 0) continue;
            if (!simulate) present.grow(amount);
            remaining.shrink(amount);
        }
        for (int i = 0; i < inventory.getContainerSize() && !remaining.isEmpty(); i++) {
            if (!inventory.getItem(i).isEmpty()) continue;
            int amount = Math.min(remaining.getCount(), Math.min(inventory.getMaxStackSize(), remaining.getMaxStackSize()));
            if (amount <= 0) continue;
            if (!simulate) inventory.setItem(i, remaining.copyWithCount(amount));
            remaining.shrink(amount);
        }
        return remaining;
    }
    public int duration() { if(kind()==AdaptiveKind.TESLA)return TeslaCoilNative.processTicks();int result=80;for(int i=UPGRADE;i<SIZE;i++)result-=card(getItem(i));return Math.max(1,result); }
    private int parallel() {
        if(kind()==AdaptiveKind.TESLA)return teslaParallel();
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
    @Override public int[] getSlotsForFace(Direction side) {
        if (kind().isFusion() || kind().isSelf()) return new int[0];
        return kind()==AdaptiveKind.TESLA ? java.util.stream.IntStream.range(0,kind().inputs).toArray()
                : java.util.stream.IntStream.concat(java.util.stream.IntStream.range(0,kind().inputs),java.util.stream.IntStream.of(OUTPUT)).toArray();
    }
    @Override public boolean canPlaceItemThroughFace(int slot,ItemStack stack,Direction side) {
        return slot>=0&&slot<kind().inputs&&canPlaceItem(slot,stack)&&
                (getItem(slot).isEmpty()?stack.getCount()<=slotLimit(slot,stack):getItem(slot).getCount()<slotLimit(slot,stack));
    }
    @Override public boolean canTakeItemThroughFace(int slot,ItemStack stack,Direction side) { return kind()!=AdaptiveKind.TESLA&&!kind().isSelf()&&slot==OUTPUT&&outputEnabled(side); }
    public IItemHandler getAutomationInventory(Direction side) {
        if (kind().isFusion()) return fusion.automation();
        return new IItemHandler() {
        public int getSlots(){return kind().isSelf()?0:kind()==AdaptiveKind.TESLA?1:10;}
        private void check(int slot){if(slot<0||slot>=getSlots())throw new IndexOutOfBoundsException(slot);}
        public ItemStack getStackInSlot(int slot){check(slot);return getItem(slot).copy();}
        public int getSlotLimit(int slot){check(slot);return kind().isCatalyzer()||kind().isFake()?slotLimit(slot,getItem(slot)):getMaxStackSize();}
        public boolean isItemValid(int slot,ItemStack stack){check(slot);return slot<kind().inputs&&canPlaceItem(slot,stack);}
        public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){
            check(slot);if(stack.isEmpty()||!isItemValid(slot,stack))return stack;
            var present=getItem(slot);if(!present.isEmpty()&&!ItemStack.isSameItemSameComponents(present,stack))return stack;
            int count=Math.min(stack.getCount(),Math.max(0,slotLimit(slot,stack)-present.getCount()));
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
        public boolean isFluidValid(int tank,FluidStack fluid){return tank==0&&capacity()>0&&!fluid.isEmpty()
                && (!kind().isCatalyzer() || !catalyzerReplacing)
                && (inputFluid.isEmpty()||FluidStack.isSameFluidSameComponents(inputFluid,fluid));}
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
        if (kind().isCatalyzer()) {
            if (grid != null && isNetworkOnline() && tank == 0) {
                returnCatalyzerFluid(grid.getStorageService().getInventory(), IActionSource.ofMachine(this));
                syncDisplay();
            }
            return;
        }
        if(!fluid.isEmpty()&&isNetworkOnline()&&grid!=null)grid.getStorageService().getInventory().insert(AEFluidKey.of(fluid),fluid.getAmount(),Actionable.MODULATE,IActionSource.ofMachine(this));
        if(tank==0)inputFluid=FluidStack.EMPTY;else outputFluid=FluidStack.EMPTY;setChanged();syncDisplay();
    }
    private void pushAdjacent(){
        if(!autoExport||outputSides==0||getItem(OUTPUT).isEmpty()&&outputFluid.isEmpty()
                ||kind()==AdaptiveKind.TESLA||kind().isCatalyzer()&&catalyzerDirect)return;
        var front=getBlockState().getValue(AdaptiveCompactFactoryBlock.FACING);
        for(var side:InfusionOutputSide.values()){
            var dir=side.worldDirection(front);var pos=worldPosition.relative(dir);if(!outputEnabled(dir)||!level.hasChunkAt(pos))continue;
            var target=getItem(OUTPUT).isEmpty()?null:level.getCapability(Capabilities.ItemHandler.BLOCK,pos,dir.getOpposite());
            PatternProviderLogic provider = null;
            if ((!getItem(OUTPUT).isEmpty() || !outputFluid.isEmpty())
                    && level.getBlockEntity(pos) instanceof PatternProviderBlockEntity adjacent
                    && level.getCapability(AECapabilities.GENERIC_INTERNAL_INV, pos, dir.getOpposite()) == adjacent.getLogic().getReturnInv()) {
                provider = adjacent.getLogic();
            }
            if(target!=null&&!getItem(OUTPUT).isEmpty()){
                pushItems(target, provider);
            }
            if (provider != null && kind() == AdaptiveKind.REAL && !outputFluid.isEmpty()
                    && FakeDataFlow.CORROSION_FLUID.equals(BuiltInRegistries.FLUID.getKey(outputFluid.getFluid()))) {
                pushCorrosion(provider);
                continue;
            }
            var tank=outputFluid.isEmpty()?null:level.getCapability(Capabilities.FluidHandler.BLOCK,pos,dir.getOpposite());
            if(tank!=null&&!outputFluid.isEmpty()) {int accepted=Math.clamp(tank.fill(outputFluid.copy(),IFluidHandler.FluidAction.EXECUTE),0,outputFluid.getAmount());if(accepted>0){outputFluid.shrink(accepted);setChanged();}}
        }
    }
    private void pushCorrosion(PatternProviderLogic provider) {
        var key = AEFluidKey.of(outputFluid);
        int offered = outputFluid.getAmount();
        int received = (int) Math.clamp(provider.getReturnInv().insert(key, offered, Actionable.MODULATE,
                IActionSource.ofMachine(this)), 0, offered);
        if (received > 0) {
            outputFluid.shrink(received);
            setChanged();
        }
    }
    private void pushItems(IItemHandler target, PatternProviderLogic provider) {
        while (!getItem(OUTPUT).isEmpty()) {
            var product = getItem(OUTPUT);
            int before = product.getCount();
            var remainder = BulkItemExport.insert(target, product);
            if (remainder.getCount() < before) setItem(OUTPUT, remainder);
            if (remainder.isEmpty() || provider == null || !flushProviderReturns(provider)) return;
        }
    }
    private static boolean flushProviderReturns(PatternProviderLogic provider) {
        var access = (ProviderReturnAccess) provider;
        var node = access.amm$returnNode();
        var grid = node.getGrid();
        var buffer = provider.getReturnInv();
        return node.isActive() && grid != null && buffer.canInsert()
                && buffer.injectIntoNetwork(grid.getStorageService().getInventory(), access.amm$returnSource(), access::amm$returned);
    }
    public boolean isNetworkOnline(){var node=mainNode.getNode();return node!=null&&node.isActive()&&!node.getConnections().isEmpty();}
    public void serverTick(){
        if (!MachineTime.enter(this)) return;
        if(level==null||level.isClientSide||isRemoved())return;
        if(!mainNode.isReady())mainNode.create(level,worldPosition);
        boolean online=isNetworkOnline();var state=getBlockState();
        if(state.getValue(AdaptiveCompactFactoryBlock.ONLINE)!=online)level.setBlock(worldPosition,state.setValue(AdaptiveCompactFactoryBlock.ONLINE,online),Block.UPDATE_CLIENTS);
        if (kind().isSelf()) {
            status = IDLE;
            syncDisplay();
            return;
        }
        if (kind().isFusion()) {
            tickFusion();
            syncDisplay();
            return;
        }
        boolean noteMode=research().valid();
        if(online&&!noteMode&&!usesDirectNetworkPower())charge();
        if(online&&!noteMode&&kind()==AdaptiveKind.TESLA)pullTeslaDust();
        int previousOutput = getItem(OUTPUT).getCount();
        status=IDLE;
        if(noteMode){
            if(research.tick(online)){setChanged();status=RUNNING;}
        }else if(online){
            try {if(!multiplication.tick())status=BLOCKAGE;else process();}
            catch(RuntimeException | LinkageError error){status=ENERGY;NativeRecipes.report(kind().id,error);}
        }
        if (level.getGameTime() % 4 == 0 || getItem(OUTPUT).getCount() > previousOutput) pushAdjacent();
        syncDisplay();
    }
    private void tickFusion() {
        status = IDLE;
        if (!multiplication.tick()) { status = BLOCKAGE; return; }
        double demand = getAEMaxPower() - stored;
        if (demand > 0 && mainNode.isActive()) mainNode.ifPresent(grid -> injectAEPower(
                grid.getEnergyService().extractAEPower(demand, Actionable.MODULATE, PowerMultiplier.ONE), Actionable.MODULATE));
        fusion.tick();
        if (fusion.isWorking()) status = RUNNING;
        if (!multiplication.tick()) status = BLOCKAGE;
        if (fusion.isResult() && autoExport && outputSides != 0) {
            var front = getBlockState().getValue(AdaptiveCompactFactoryBlock.FACING);
            for (var side : InfusionOutputSide.values()) {
                if (!fusion.isResult() || (outputSides & side.mask()) == 0) continue;
                var direction = side.worldDirection(front);
                var targetPos = worldPosition.relative(direction);
                var target = level.hasChunkAt(targetPos)
                        ? level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, targetPos, direction.getOpposite()) : null;
                if (target != null) fusion.setItem(CraftingCoreBlockEntity.CENTER_SLOT,
                        com.appliedmoremachines.automation.BulkItemExport.insert(target, fusion.getItem(CraftingCoreBlockEntity.CENTER_SLOT)));
            }
        }
    }
    private void charge(){
        double room=Math.max(0,getAEMaxPower()-stored);
        if(room<=0)return;
        var grid=mainNode.getGrid();if(grid==null)return;
        var source=FactoryEnergy.source(grid,IActionSource.ofMachine(this));double ratio=source.aePerFe();
        if(room>0&&ratio>0&&Double.isFinite(ratio)){long requested=(long)Math.floor(room/ratio);long accepted=Math.clamp(source.fe(requested,false),0,requested);injectAEPower(accepted*ratio,Actionable.MODULATE);}
        room=Math.max(0,getAEMaxPower()-stored);if(room>0)injectAEPower(Math.clamp(source.ae(room,false),0,room),Actionable.MODULATE);
    }
    private boolean usesDirectNetworkPower() {
        if (kind() != AdaptiveKind.REAL || unresolvedWork != null) return false;
        if (work != null) return work.directNetworkPower;
        var inputs = items.subList(0, kind().inputs);
        for (var recipe : recipeMatches.candidates(NativeRecipes.all(level, kind()), inputs, inputFluid, getItem(OUTPUT))) {
            if (recipeMatches.match(recipe, inputs, inputFluid, 1) != null) return usesDirectNetworkPower(recipe);
        }
        return false;
    }
    private static boolean usesDirectNetworkPower(NativeRecipes.Entry recipe) {
        return recipe.nativeRecipe() instanceof FakeRecipes.Entry entry && entry.directNetworkPower();
    }
    private FactoryEnergy.Source networkPowerSource() {
        var grid = mainNode.getGrid();
        return grid == null ? null : FactoryEnergy.source(grid, IActionSource.ofMachine(this));
    }
    private void process(){
        if(unresolvedWork!=null){status=ENERGY;return;}
        var mode=kind();
        if(mode==AdaptiveKind.NONE)return;
        if(mode==AdaptiveKind.TESLA){processTesla();return;}
        if(mode.isCatalyzer()){processCatalyzer();return;}
        int startedCopies=0;
        FactoryEnergy.Source directPower = null;
        if(work==null){
            var inputs=items.subList(0,mode.inputs);boolean found=false;
            var lightningSearch = new LightningSearch();
            var recipes=recipeMatches.candidates(NativeRecipes.all(level,mode),inputs,inputFluid,
                    mode.isFake()?getItem(OUTPUT):ItemStack.EMPTY);
            for(var recipe:recipes){
                if(recipeMatches.match(recipe,inputs,inputFluid,1)==null)continue;found=true;
                FakeTier tier=mode.fakeTier();
                FakeQuotaData quotas=tier==null?null:FakeQuotaData.get(level.getServer());
                int remaining=quotas==null?Integer.MAX_VALUE:quotas.remaining(tier,recipe.id());
                if(remaining==0){status=FAKE_LIMIT;return;}
                if(!fits(products(recipe,1),recipe.fluidOutput(),1,false)){status=BLOCKAGE;if(tier!=null)return;continue;}
                boolean direct = usesDirectNetworkPower(recipe);
                if (direct) {
                    directPower = networkPowerSource();
                    if (directPower == null || !FactoryEnergy.canPay(directPower, 0, recipe.energy())) { status = ENERGY; return; }
                }
                int duration=duration();
                int base=parallel();
                int low=1,high=Math.min(MachineTime.parallel(recipe.id(),base,duration),remaining),best=0;int[] consumed=null;Map<AEKey,Long> lightning=null;
                int dataFlow = recipe.nativeRecipe() instanceof FakeRecipes.Entry entry ? entry.dataFlow() : 0;
                if (dataFlow > 0) {
                    high = (int) (FakeDataFlow.available(inputs, (long) high * dataFlow) / dataFlow);
                    if (high == 0) { status = RESIDUE; continue; }
                }
                while(low<=high){int mid=low+(high-low)/2;var used=recipeMatches.match(recipe,inputs,inputFluid,mid);
                    Map<AEKey,Long> candidate=used==null?null:lightningPlan(recipe,mid,mode,lightningSearch);
                    if(used!=null&&candidate!=null&&(direct ? mid == 1 || FactoryEnergy.canPay(directPower, 0, recipe.energy()*mid)
                            : mid<=base||getAECurrentPower()>=recipe.energy()*mid)
                            &&fits(products(recipe,mid),recipe.fluidOutput(),mid,false)){best=mid;consumed=used;lightning=candidate;low=mid+1;}else high=mid-1;}
                if(best==0){status=LIGHTNING;continue;}
                Work next=new Work();next.duration=duration;next.total=recipe.energy()*best;next.products=products(recipe,best);
                next.directNetworkPower = direct;
                next.dataFlow = (long) dataFlow * best;
                next.fluid=recipe.fluidOutput().isEmpty()?FluidStack.EMPTY:recipe.fluidOutput().copyWithAmount(Math.toIntExact(MultiplicationUpgrade.amount(this,recipe.fluidOutput().getAmount(),best)));
                next.lightning=lightning;
                if(next.lightning==null){status=LIGHTNING;continue;}
                if(quotas!=null){
                    if(!quotas.reserve(tier,recipe.id(),best)){status=FAKE_LIMIT;continue;}
                    if(tier.limit!=0){next.quotaKey=FakeQuotaData.key(tier,recipe.id());next.quotaCopies=best;}
                }
                for(int i=0;i<consumed.length;i++)if(consumed[i]>0){next.reserved.add(getItem(i).copyWithCount(consumed[i]));getItem(i).shrink(consumed[i]);}
                next.reservedFluid=inputFluid.copyWithAmount(recipe.fluidAmount()*best);inputFluid.shrink(next.reservedFluid.getAmount());
                work=next;work.timeRecipe=recipe.id();startedCopies=best;setChanged();break;
            }
            if(work==null){if(!found){status=inputFluid.isEmpty()&&inputs.stream().allMatch(ItemStack::isEmpty)?IDLE:RESIDUE;}return;}
        }
        if(!fits(work.products,work.fluid,1,true)){status=BLOCKAGE;return;}
        if(!payLightning(work)){status=LIGHTNING;return;}
        int nextTick=MachineTime.advance(work.timeRecipe,work.ticks,work.duration);
        Map<Integer, ItemStack> drainedCarriers = null;
        if (work.dataFlow > 0) {
            var inputs = items.subList(0, mode.inputs);
            if (nextTick >= work.duration) {
                drainedCarriers = FakeDataFlow.planDebit(inputs, work.dataFlow);
                if (drainedCarriers == null) { status = RESIDUE; return; }
            } else if (FakeDataFlow.available(inputs, work.dataFlow) < work.dataFlow) {
                status = RESIDUE;
                return;
            }
        }
        double target=work.directNetworkPower ? work.total : work.total*nextTick/work.duration;
        if (work.paid < target) {
            double before = work.paid;
            if (work.directNetworkPower) {
                var source = directPower == null ? networkPowerSource() : directPower;
                if (source != null) work.paid = FactoryEnergy.pay(source, work.paid, target);
            } else work.paid += extractAEPower(target - work.paid,Actionable.MODULATE,PowerMultiplier.ONE);
            if (work.paid > before) setChanged();
        }
        if(work.paid+1e-7<target){status=ENERGY;return;}
        work.ticks=nextTick;status=RUNNING;setChanged();
        if(work.ticks>=work.duration){
            if (drainedCarriers != null) drainedCarriers.forEach(this::setItem);
            for(var product:work.products)insertProduct(product);
            if(!work.fluid.isEmpty()){
                int accepted=Math.min(work.fluid.getAmount(),Math.max(0,capacity()-outputFluid.getAmount()));
                if(accepted>0)outputFluid=work.fluid.copyWithAmount(outputFluid.getAmount()+accepted);
                if(accepted<work.fluid.getAmount())multiplication.retain(AEFluidKey.of(work.fluid),work.fluid.getAmount()-accepted);
            }
            MachineTime.completed(startedCopies);
            work=null;setChanged();
        }
    }
    private void processCatalyzer() {
        var grid = mainNode.getGrid();
        if (grid == null) return;
        var storage = grid.getStorageService().getInventory();
        var source = IActionSource.ofMachine(this);
        boolean outputWaiting = catalyzerDirect && !returnCatalyzerItem(OUTPUT, storage, source);
        processCatalyzerBatch(storage, source);
        if (outputWaiting && !getItem(OUTPUT).isEmpty()) status = CATALYZER_STORAGE;
    }

    private void processCatalyzerBatch(MEStorage storage, IActionSource source) {
        if (work != null && work.catalyzerProduced) { deliverCatalyzer(storage, source); return; }
        if (work != null && !work.reservedFluid.isEmpty()) { commitCatalyzer(storage, source); return; }
        if (!pullCatalyzerInputs(storage, source)) return;
        var input = getItem(0);
        if (work != null && !work.catalyzerCatalyst.isEmpty() && !input.isEmpty()
                && !ItemStack.isSameItemSameComponents(input, work.catalyzerCatalyst)) work = null;
        if (work == null) {
            var recipe = CrystalCatalyzerRecipes.matching(level, input, catalyzerDust, inputFluid);
            if (recipe == null || input.getCount() < recipe.perCatalyst()) {
                if ((!input.isEmpty() || !inputFluid.isEmpty()) && CrystalCatalyzerRecipes.find(level, input, catalyzerDust, inputFluid) == null) status = RESIDUE;
                return;
            }
            if (inputFluid.getAmount() < recipe.fluid().getAmount()) return;
            var output = recipe.output();
            int perCopy = Math.multiplyExact(output.getCount(), matrix(getItem(MATRIX)) ? CrystalCatalyzerRecipes.MATRIX_MULTIPLIER : 1);
            long room = catalyzerOutputRoom(output, storage, source);
            int maxParticipants = Math.min(machines(), inputFluid.getAmount() / recipe.fluid().getAmount());
            long available = recipe.lightning() <= 0 ? Long.MAX_VALUE : storage.extract(recipe.lightningKey(),
                    (long) recipe.lightning() * maxParticipants, Actionable.SIMULATE, source) / recipe.lightning();
            int participants = 0, copies = 0;
            for (int p = 1; p <= maxParticipants && p <= available; p++) {
                int next = CrystalCatalyzerRecipes.copies(p, input.getCount(), recipe.perCatalyst(), perCopy, room);
                if (next > copies) { copies = next; participants = p; }
            }
            if (copies == 0) {
                status = room < perCopy && catalyzerDirect ? CATALYZER_STORAGE : room < perCopy ? BLOCKAGE : LIGHTNING;
                return;
            }
            var next = new Work();
            next.catalyzer = true;
            next.catalyzerCatalyst = input.copyWithCount(recipe.perCatalyst());
            next.catalyzerFluid = recipe.fluid().copyWithAmount(recipe.fluid().getAmount() * participants);
            next.products = List.of(output.copyWithCount(copies * perCopy));
            int reduction = 0;
            for (int i = UPGRADE; i < SIZE; i++) reduction += card(getItem(i));
            next.duration = CrystalCatalyzerRecipes.duration(recipe.ticks(), reduction);
            next.total = PowerUnit.FE.convertTo(PowerUnit.AE, (long) recipe.energyFe() * participants);
            next.catalyzerRate = PowerUnit.FE.convertTo(PowerUnit.AE, CrystalCatalyzerRecipes.MAX_FE_PER_TICK * participants);
            if (recipe.lightning() > 0) next.lightning.put(recipe.lightningKey(), (long) recipe.lightning() * participants);
            work = next;
            setChanged();
        }
        if (input.getCount() < work.catalyzerCatalyst.getCount()
                || !FluidStack.isSameFluidSameComponents(inputFluid, work.catalyzerFluid)
                || inputFluid.getAmount() < work.catalyzerFluid.getAmount()) return;
        var product = work.products.getFirst();
        if (catalyzerOutputRoom(product, storage, source) < product.getCount()) {
            status = catalyzerDirect ? CATALYZER_STORAGE : BLOCKAGE;
            return;
        }
        for (var entry : work.lightning.entrySet()) {
            if (storage.extract(entry.getKey(), entry.getValue(), Actionable.SIMULATE, source) < entry.getValue()) {
                status = LIGHTNING;
                return;
            }
        }
        double target = work.total * Math.min(work.duration, work.ticks + 1) / work.duration;
        work.paid += extractAEPower(Math.min(work.catalyzerRate, Math.max(0, target - work.paid)), Actionable.MODULATE, PowerMultiplier.ONE);
        if (work.paid + 1e-7 < target) { status = ENERGY; return; }
        work.ticks++;
        status = RUNNING;
        setChanged();
        if (work.ticks >= work.duration) {
            work.reservedFluid = work.catalyzerFluid.copy();
            inputFluid.shrink(work.reservedFluid.getAmount());
            commitCatalyzer(storage, source);
        }
    }

    private void commitCatalyzer(MEStorage storage, IActionSource source) {
        if (!payLightning(work)) { status = LIGHTNING; return; }
        work.catalyzerProduced = true;
        work.reservedFluid = FluidStack.EMPTY;
        setChanged();
        deliverCatalyzer(storage, source);
    }

    private long catalyzerOutputRoom(ItemStack product, MEStorage storage, IActionSource source) {
        int limit = slotLimit(OUTPUT, product);
        long networkRoom = catalyzerDirect ? Math.clamp(storage.insert(AEItemKey.of(product), limit, Actionable.SIMULATE, source), 0, limit) : 0;
        return networkRoom + catalyzerLocalRoom(product);
    }

    private int catalyzerLocalRoom(ItemStack product) {
        var present = getItem(OUTPUT);
        return present.isEmpty() || ItemStack.isSameItemSameComponents(present, product)
                ? Math.max(0, slotLimit(OUTPUT, product) - present.getCount()) : 0;
    }

    private void deliverCatalyzer(MEStorage storage, IActionSource source) {
        var product = work.products.getFirst();
        int sent = catalyzerDirect ? (int) Math.clamp(storage.insert(AEItemKey.of(product), product.getCount(),
                Actionable.MODULATE, source), 0, product.getCount()) : 0;
        int local = Math.min(product.getCount() - sent, catalyzerLocalRoom(product));
        if (local > 0) setItem(OUTPUT, product.copyWithCount(getItem(OUTPUT).getCount() + local));
        int remaining = product.getCount() - sent - local;
        if (remaining == 0) work = null;
        else work.products = List.of(product.copyWithCount(remaining));
        status = catalyzerDirect && sent < product.getCount() ? CATALYZER_STORAGE : remaining > 0 ? BLOCKAGE : RUNNING;
        if (sent > 0 || local > 0 || remaining == 0) setChanged();
    }

    private boolean pullCatalyzerInputs(MEStorage storage, IActionSource source) {
        if (catalyzerSelection.isEmpty()) return true;
        var present = getItem(0);
        var recipe = CrystalCatalyzerRecipes.find(level, catalyzerSelection, catalyzerDust, inputFluid);
        if (recipe == null) recipe = CrystalCatalyzerRecipes.find(level, catalyzerSelection, catalyzerDust, FluidStack.EMPTY);
        if (catalyzerReplacing || !present.isEmpty() && !ItemStack.isSameItemSameComponents(present, catalyzerSelection)) {
            boolean itemsReturned = returnCatalyzerItem(0, storage, source);
            boolean fluidReturned = returnCatalyzerFluid(storage, source);
            if (!itemsReturned || !fluidReturned) { status = CATALYZER_STORAGE; return false; }
            catalyzerReplacing = false;
            setChanged();
        }
        var template = recipe == null ? FluidStack.EMPTY : recipe.fluid();
        if (!template.isEmpty() && !inputFluid.isEmpty() && !FluidStack.isSameFluidSameComponents(inputFluid, template)) {
            if (!returnCatalyzerFluid(storage, source)) { status = CATALYZER_STORAGE; return false; }
        }
        int current = getItem(0).getCount();
        int room = Math.max(0, slotLimit(0, catalyzerSelection) - current);
        if (room > 0) {
            int got = (int) Math.clamp(storage.extract(AEItemKey.of(catalyzerSelection), room, Actionable.MODULATE, source), 0, room);
            if (got > 0) setItem(0, catalyzerSelection.copyWithCount(current + got));
        }
        if (!template.isEmpty()) {
            int fluidRoom = Math.max(0, capacity() - inputFluid.getAmount());
            if (fluidRoom > 0) {
                int got = (int) Math.clamp(storage.extract(AEFluidKey.of(template), fluidRoom, Actionable.MODULATE, source), 0, fluidRoom);
                if (got > 0) { inputFluid = template.copyWithAmount(inputFluid.getAmount() + got); setChanged(); }
            }
        }
        if (recipe == null) { status = RESIDUE; return false; }
        return true;
    }

    private boolean returnCatalyzerItem(int slot, MEStorage storage, IActionSource source) {
        var stack = getItem(slot);
        if (stack.isEmpty()) return true;
        int sent = (int) Math.clamp(storage.insert(AEItemKey.of(stack), stack.getCount(), Actionable.MODULATE, source), 0, stack.getCount());
        if (sent > 0) setItem(slot, stack.copyWithCount(stack.getCount() - sent));
        return sent == stack.getCount();
    }

    private boolean returnCatalyzerFluid(MEStorage storage, IActionSource source) {
        if (inputFluid.isEmpty()) return true;
        int sent = (int) Math.clamp(storage.insert(AEFluidKey.of(inputFluid), inputFluid.getAmount(), Actionable.MODULATE, source), 0, inputFluid.getAmount());
        if (sent > 0) { inputFluid.shrink(sent); setChanged(); }
        return inputFluid.isEmpty();
    }
    private void pullTeslaDust(){
        if(!autoPullTeslaDust||kind()!=AdaptiveKind.TESLA||teslaExtremeMode()||!TeslaCoilNative.available())return;
        ItemStack present=getItem(0);
        if(!present.isEmpty()&&!TeslaCoilNative.isDust(present))return;
        ItemStack prototype=present.isEmpty()?new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("ae2lt:overload_crystal_dust"))):present.copyWithCount(1);
        int room=Math.max(0,itemLimit(prototype)-present.getCount());
        if(room<=0)return;
        var grid=mainNode.getGrid();if(grid==null)return;
        AEKey dust=AEItemKey.of(prototype);
        var inventory=grid.getStorageService().getInventory();var source=IActionSource.ofMachine(this);
        long available=Math.clamp(inventory.extract(dust,room,Actionable.SIMULATE,source),0L,(long)room);
        if(available<=0)return;
        long accepted=Math.clamp(inventory.extract(dust,available,Actionable.MODULATE,source),0L,available);
        if(accepted>0)setItem(0,prototype.copyWithCount(Math.toIntExact(present.getCount()+accepted)));
    }
    private void processTesla(){
        if(!TeslaCoilNative.available()){status=ENERGY;return;}
        // A plan that never transferred resources can be reconsidered in the selected mode.
        if(work!=null&&work.tesla&&work.teslaExtreme&&work.ticks==0&&work.paid==0&&work.lightningPaid.isEmpty()
                &&work.reserved.isEmpty()){
            work=null;setChanged();
        }
        if(work==null){
            boolean extreme=teslaExtremeMode();
            var operation = net.minecraft.resources.ResourceLocation.parse(extreme ? "ae2mm:tesla/extreme" : "ae2mm:tesla/high");
            var rules = com.appliedmoremachines.processing.MachineProcessingRecipes.forMachine(level, "adaptive/tesla");
            if (!rules.allows(operation)) { status = IDLE; return; }
            AEKey highVoltage=TeslaCoilNative.outputKey(false);
            long highVoltagePer=0;int dustPer=0,best;
            if(extreme){
                highVoltagePer=TeslaCoilNative.requiredHighVoltage();
                if(highVoltagePer<=0){status=LIGHTNING;return;}
                int limit=teslaParallel();
                long available=availableLightning(highVoltage,Math.multiplyExact(highVoltagePer,limit));
                best=(int)Math.min(limit,available/highVoltagePer);
            }else{
                dustPer=TeslaCoilNative.requiredDust();
                if(dustPer<=0){status=ENERGY;return;}
                var dust=getItem(0);
                // The native high-voltage round converts a batch of dust, not one copy per coil.
                best=TeslaCoilNative.isDust(dust)?Math.min(dust.getCount(),teslaMaterialLimit())/dustPer:0;
            }
            if(best<=0){status=extreme?LIGHTNING:getItem(0).isEmpty()?IDLE:RESIDUE;return;}
            AEKey output=extreme?TeslaCoilNative.outputKey(true):highVoltage;
            best=(int)Math.clamp(simulateLightning(output,best),0L,(long)best);
            if(best<=0){status=LIGHTNING_STORAGE;return;}
            double costPer=rules.energy(operation, TeslaCoilNative.totalEnergyAE(extreme));
            if(!Double.isFinite(costPer)||costPer<0){status=ENERGY;return;}
            int funded=costPer == 0 ? best : (int)Math.min(best,Math.floor((stored+1e-7)/costPer));
            // A configured unit cost can exceed the whole buffer. Allow one to accumulate payment.
            if(funded==0&&stored>0&&costPer>getAEMaxPower())funded=1;
            if(funded<=0){status=ENERGY;return;}
            Work next=new Work();next.tesla=true;next.teslaExtreme=extreme;next.duration=duration();
            next.total=costPer*funded;next.lightningOutput.put(output,(long)funded);
            if(extreme)next.lightning.put(highVoltage,Math.multiplyExact(highVoltagePer,funded));
            else {int reserved=Math.multiplyExact(dustPer,funded);next.reserved.add(getItem(0).copyWithCount(reserved));getItem(0).shrink(reserved);}
            work=next;setChanged();
        }
        if(work.ticks<work.duration){
            if(!payLightning(work)){status=LIGHTNING;return;}
            double target=work.total*(work.ticks+1)/work.duration;
            double payment=extractAEPower(Math.max(0,target-work.paid),Actionable.MODULATE,PowerMultiplier.ONE);
            work.paid+=payment;
            if(payment>0)setChanged();
            if(work.paid+1e-7<target){status=ENERGY;return;}
            work.ticks++;setChanged();
        }
        status=RUNNING;runningTeslaExtreme=work.teslaExtreme;
        if(work.ticks>=work.duration){
            // A completed round owns its output even if the network can only accept part of it.
            if(!work.reserved.isEmpty()){work.reserved.clear();setChanged();}
            if(!deliverLightning(work)){status=LIGHTNING_STORAGE;return;}
            work=null;setChanged();
        }
    }
    private boolean deliverLightning(Work current){
        var grid=mainNode.getGrid();if(grid==null)return false;
        var storage=grid.getStorageService().getInventory();var source=IActionSource.ofMachine(this);
        for(var it=current.lightningOutput.entrySet().iterator();it.hasNext();){
            var entry=it.next();long inserted=Math.clamp(storage.insert(entry.getKey(),entry.getValue(),Actionable.MODULATE,source),0L,entry.getValue());
            if(inserted>0)setChanged();
            if(inserted==entry.getValue())it.remove();else if(inserted>0)entry.setValue(entry.getValue()-inserted);
        }
        return current.lightningOutput.isEmpty();
    }
    private long simulateLightning(AEKey key,long amount){
        if(amount<=0)return 0;var grid=mainNode.getGrid();return grid==null?0:grid.getStorageService().getInventory().insert(key,amount,Actionable.SIMULATE,IActionSource.ofMachine(this));
    }
    private long availableLightning(AEKey key,long amount){
        if(amount<=0)return 0;var grid=mainNode.getGrid();return grid==null?0:Math.clamp(grid.getStorageService().getInventory().extract(key,amount,Actionable.SIMULATE,IActionSource.ofMachine(this)),0L,amount);
    }
    private List<ItemStack> products(NativeRecipes.Entry recipe,int copies){return recipe.outputs().stream().filter(s->!s.isEmpty()).map(s->MultiplicationUpgrade.product(this,s,copies)).toList();}
    private boolean fits(List<ItemStack> products,FluidStack fluid,int copies,boolean alreadyScaled){
        if (kind().isFake()) {
            var grid = mainNode.getGrid();
            if (grid == null) return false;
            var storage = grid.getStorageService().getInventory();
            var source = IActionSource.ofMachine(this);
            for (var product : products) if (!product.isEmpty()
                    && storage.insert(AEItemKey.of(product), product.getCount(), Actionable.SIMULATE, source) < product.getCount()) return false;
            return fluid.isEmpty() || outputFluid.isEmpty() && fluid.getAmount() <= capacity()
                    || FluidStack.isSameFluidSameComponents(outputFluid, fluid)
                    && outputFluid.getAmount() + fluid.getAmount() <= capacity();
        }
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
        if (kind().isFake()) {
            var grid = mainNode.getGrid();
            if (grid == null) { multiplication.retain(AEItemKey.of(product), product.getCount()); return; }
            var storage = grid.getStorageService().getInventory();
            long accepted = storage.insert(AEItemKey.of(product), product.getCount(), Actionable.MODULATE, IActionSource.ofMachine(this));
            if (accepted < product.getCount()) multiplication.retain(AEItemKey.of(product), product.getCount() - Math.max(0, accepted));
            return;
        }
        int accepted=Math.min(product.getCount(),Math.max(0,itemLimit(product)-getItem(OUTPUT).getCount()));
        if(accepted>0)setItem(OUTPUT,product.copyWithCount(getItem(OUTPUT).getCount()+accepted));
        if(accepted<product.getCount())multiplication.retain(AEItemKey.of(product),product.getCount()-accepted);
    }
    private final class LightningSearch {
        private Object inventory;
        private long high, extreme;

        void prepare() throws ReflectiveOperationException {
            if (inventory != null) return;
            var key = Class.forName("com.moakiee.ae2lt.me.key.LightningKey");
            var hv = (AEKey) key.getField("HIGH_VOLTAGE").get(null);
            var ehv = (AEKey) key.getField("EXTREME_HIGH_VOLTAGE").get(null);
            var storage = mainNode.getGrid().getStorageService().getInventory();
            var source = IActionSource.ofMachine(AdaptiveCompactFactoryBlockEntity.this);
            high = storage.extract(hv, Long.MAX_VALUE, Actionable.SIMULATE, source);
            extreme = storage.extract(ehv, Long.MAX_VALUE, Actionable.SIMULATE, source);
            inventory = NativeRecipes.construct("com.moakiee.ae2lt.machine.overloadfactory.OverloadProcessingFactoryInventory", (Runnable) () -> {});
            NativeRecipes.call(inventory,"setStackInSlot",9,getItem(MATRIX).copy());
        }
    }
    private Map<AEKey,Long> lightningPlan(NativeRecipes.Entry recipe,int copies,AdaptiveKind mode,LightningSearch search){
        if(recipe.lightning()<=0)return new LinkedHashMap<>();
        if (mode == AdaptiveKind.SIMULATION) {
            var storage = mainNode.getGrid().getStorageService().getInventory();
            var source = IActionSource.ofMachine(this);
            return SimulationRoomNative.lightning(recipe, getItem(MATRIX), copies, storage, source);
        }
        try {
            search.prepare();
            Optional<?> plan=(Optional<?>)NativeRecipes.staticCall("com.moakiee.ae2lt.machine.overloadfactory.recipe.OverloadProcessingRecipeService","resolveLightningConsumption",search.inventory,recipe.tier(),Math.multiplyExact((long)recipe.lightning(),copies),search.high,search.extreme);
            if(plan.isEmpty())return null;
            var result=new LinkedHashMap<AEKey,Long>();var p=plan.get();result.put((AEKey)NativeRecipes.call(p,"primaryKey"),((Number)NativeRecipes.call(p,"primaryAmount")).longValue());
            if((boolean)NativeRecipes.call(p,"hasSecondary"))result.put((AEKey)NativeRecipes.call(p,"secondaryKey"),((Number)NativeRecipes.call(p,"secondaryAmount")).longValue());return result;
        }catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
    }
    private boolean payLightning(Work w){
        if(w.lightning.isEmpty())return true;
        var grid=mainNode.getGrid();if(grid==null)return w.lightning.isEmpty();
        var storage=grid.getStorageService().getInventory();var source=IActionSource.ofMachine(this);
        for(var it=w.lightning.entrySet().iterator();it.hasNext();){var entry=it.next();long paid=Math.clamp(storage.extract(entry.getKey(),entry.getValue(),Actionable.MODULATE,source),0,entry.getValue());
            if(paid>0){w.lightningPaid.merge(entry.getKey(),paid,Math::addExact);setChanged();}if(paid==entry.getValue())it.remove();else entry.setValue(entry.getValue()-paid);}
        return w.lightning.isEmpty();
    }
    public List<ItemStack> takeExtraDrops(){
        var result=new ArrayList<>(multiplication.takeDrops());
        for (int slot = 0; slot <= CraftingCoreBlockEntity.CENTER_SLOT; slot++) {
            var stack = fusion.removeItemNoUpdate(slot);
            if (!stack.isEmpty()) result.add(stack);
        }
        fusion.resetWork();
        if(work!=null){
            result.addAll(work.reserved);
            if (work.catalyzerProduced) result.addAll(work.products);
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
    @Override public double getAEMaxPower(){return kind().baseEnergyCapacity() * (kind().isFusion() ? 1 : machines());}
    @Override public boolean isAEPublicPowerStorage(){return false;}
    @Override public AccessRestriction getPowerFlow(){return AccessRestriction.READ_WRITE;}
    @Override public double injectAEPower(double amount,Actionable mode){if(!Double.isFinite(amount)||amount<=0)return amount;double accepted=Math.min(amount,Math.max(0,getAEMaxPower()-stored));if(mode==Actionable.MODULATE&&accepted>0){stored+=accepted;setChanged();}return amount-accepted;}
    @Override public double extractAEPower(double amount,Actionable mode,PowerMultiplier multiplier){if(!Double.isFinite(amount)||amount<=0)return 0;double extracted=Math.min(stored,multiplier.multiply(amount));if(mode==Actionable.MODULATE&&extracted>0){stored-=extracted;setChanged();}return multiplier.divide(extracted);}
    private void syncDisplay(){
        displayKind=kind().ordinal();
        displayTeslaExtreme=teslaScreenExtreme();
        if(lastStatus!=status||lastKind!=displayKind||lastTeslaExtreme!=displayTeslaExtreme||!FluidStack.matches(lastInput,inputFluid)||!FluidStack.matches(lastOutput,outputFluid)){
            lastStatus=status;lastKind=displayKind;lastTeslaExtreme=displayTeslaExtreme;lastInput=inputFluid.copy();lastOutput=outputFluid.copy();
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
        }
    }
    private boolean teslaScreenExtreme(){return kind().isTesla()&&(status==RUNNING?runningTeslaExtreme:teslaExtremeMode());}
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){var tag=new CompoundTag();tag.putInt("DisplayKind",displayKind);tag.putInt("Status",status);tag.putBoolean("TeslaExtreme",teslaScreenExtreme());tag.put("InputFluid",inputFluid.saveOptional(lookup));tag.put("OutputFluid",outputFluid.saveOptional(lookup));return tag;}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    // Live display packets must not use loadAdditional: inventory is synchronized by the menu.
    @Override public void onDataPacket(net.minecraft.network.Connection connection,ClientboundBlockEntityDataPacket packet,HolderLookup.Provider lookup){handleUpdateTag(packet.getTag(),lookup);}
    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider lookup){displayKind=tag.getInt("DisplayKind");status=tag.getInt("Status");displayTeslaExtreme=tag.getBoolean("TeslaExtreme");inputFluid=FluidStack.parseOptional(lookup,tag.getCompound("InputFluid"));outputFluid=FluidStack.parseOptional(lookup,tag.getCompound("OutputFluid"));}
    public static CompoundTag saveStack(ItemStack stack,HolderLookup.Provider lookup){var tag=new CompoundTag();if(!stack.isEmpty()){tag.put("Stack",stack.copyWithCount(1).save(lookup));tag.putInt("Count",stack.getCount());}return tag;}
    public static ItemStack loadStack(CompoundTag tag,HolderLookup.Provider lookup){var stack=ItemStack.parseOptional(lookup,tag.getCompound("Stack"));return stack.copyWithCount(Math.max(0,tag.getInt("Count")));}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){
        super.saveAdditional(tag,lookup);var list=new ListTag();for(var stack:items)list.add(saveStack(stack,lookup));tag.put("AdaptiveItems",list);
        if (kind().isFusion() || fusion.hasMaterials()) tag.put("AdaptiveFusion", fusion.save(lookup));
        tag.put("InputFluid",inputFluid.saveOptional(lookup));tag.put("OutputFluid",outputFluid.saveOptional(lookup));
        tag.put("ResearchDecode",research().save(lookup));
        if (kind().isCatalyzer()) {
            tag.putBoolean("CatalyzerDust", catalyzerDust);
            tag.putBoolean("CatalyzerDirect", catalyzerDirect);
            tag.putBoolean("CatalyzerReplacing", catalyzerReplacing);
            tag.put("CatalyzerSelection", catalyzerSelection.saveOptional(lookup));
        }
        tag.putBoolean("AutoExport",autoExport);tag.putBoolean("TeslaAutoPull",autoPullTeslaDust);tag.putInt("OutputSides",outputSides);tag.putDouble("StoredAE",stored);
        if(work!=null)tag.put("AdaptiveWork",work.save(lookup));else if(unresolvedWork!=null)tag.put("AdaptiveWork",unresolvedWork.copy());multiplication.save(tag,lookup);mainNode.saveToNBT(tag);
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){
        super.loadAdditional(tag,lookup);items=NonNullList.withSize(SIZE,ItemStack.EMPTY);var list=tag.getList("AdaptiveItems",Tag.TAG_COMPOUND);
        for(int i=0;i<Math.min(SIZE,list.size());i++)items.set(i,loadStack(list.getCompound(i),lookup));
        fusion.load(tag.getCompound("AdaptiveFusion"), lookup);
        inputFluid=FluidStack.parseOptional(lookup,tag.getCompound("InputFluid"));outputFluid=FluidStack.parseOptional(lookup,tag.getCompound("OutputFluid"));
        autoExport=tag.getBoolean("AutoExport");autoPullTeslaDust=tag.getBoolean("TeslaAutoPull");outputSides=tag.getInt("OutputSides")&63;stored=tag.getDouble("StoredAE");if(!Double.isFinite(stored)||stored<0)stored=0;
        catalyzerDust = tag.getBoolean("CatalyzerDust");
        catalyzerDirect = tag.getBoolean("CatalyzerDirect");
        catalyzerReplacing = tag.getBoolean("CatalyzerReplacing");
        catalyzerSelection = ItemStack.parseOptional(lookup, tag.getCompound("CatalyzerSelection"));
        work=null;unresolvedWork=null;
        if(tag.contains("AdaptiveWork"))try{work=new Work(tag.getCompound("AdaptiveWork"),lookup);}catch(RuntimeException error){unresolvedWork=tag.getCompound("AdaptiveWork").copy();NativeRecipes.report("saved work",error);}
        research.load(tag.getCompound("ResearchDecode"),getItem(MACHINE),lookup);
        multiplication.load(tag,lookup);mainNode.loadFromNBT(tag);displayKind=kind().ordinal();
    }
    private final class Work {
        net.minecraft.resources.ResourceLocation timeRecipe;
        int ticks,duration;double paid,total;boolean boosted=MultiplicationUpgrade.active(AdaptiveCompactFactoryBlockEntity.this),tesla,teslaExtreme;
        boolean catalyzer,catalyzerProduced;
        boolean directNetworkPower;
        ItemStack catalyzerCatalyst = ItemStack.EMPTY;
        FluidStack catalyzerFluid = FluidStack.EMPTY;
        double catalyzerRate;
        long dataFlow;
        String quotaKey="";int quotaCopies;
        List<ItemStack> reserved=new ArrayList<>(),products=new ArrayList<>();FluidStack reservedFluid=FluidStack.EMPTY,fluid=FluidStack.EMPTY;
        Map<AEKey,Long> lightning=new LinkedHashMap<>(),lightningPaid=new LinkedHashMap<>(),lightningOutput=new LinkedHashMap<>();
        Work(){}
        Work(CompoundTag tag,HolderLookup.Provider lookup){
            ticks=tag.getInt("Ticks");duration=Math.max(1,tag.getInt("Duration"));paid=tag.getDouble("Paid");total=tag.getDouble("Total");boosted=tag.getBoolean("Boosted");tesla=tag.getBoolean("Tesla");teslaExtreme=tag.getBoolean("TeslaExtreme");
            catalyzer = tag.getBoolean("Catalyzer");
            if (catalyzer) {
                catalyzerProduced = tag.getBoolean("CatalyzerProduced");
                catalyzerCatalyst = loadStack(tag.getCompound("CatalyzerCatalyst"), lookup);
                catalyzerFluid = FluidStack.parseOptional(lookup, tag.getCompound("CatalyzerFluid"));
                catalyzerRate = tag.getDouble("CatalyzerRate");
            }
            quotaKey=tag.getString("QuotaKey");quotaCopies=Math.max(0,tag.getInt("QuotaCopies"));
            dataFlow = Math.max(0L, tag.getLong("DataFlow"));
            if (dataFlow > 0) timeRecipe = FakeDataFlow.RECIPE;
            for(var entry:tag.getList("Reserved",Tag.TAG_COMPOUND))reserved.add(loadStack((CompoundTag)entry,lookup));
            for(var entry:tag.getList("Products",Tag.TAG_COMPOUND))products.add(loadStack((CompoundTag)entry,lookup));
            directNetworkPower = tag.getBoolean("DirectNetworkPower");
            if (directNetworkPower) timeRecipe = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("DirectPowerRecipe"));
            else if (!tag.contains("DirectNetworkPower") && kind() == AdaptiveKind.REAL) {
                timeRecipe = FakeRecipes.legacyNetworkPowerRecipe(products, reserved, total, boosted);
                directNetworkPower = timeRecipe != null;
            }
            reservedFluid=FluidStack.parseOptional(lookup,tag.getCompound("ReservedFluid"));fluid=FluidStack.parseOptional(lookup,tag.getCompound("Fluid"));
            lightning=com.appliedmoremachines.factory.FactoryAmounts.load(tag.getList("Lightning",Tag.TAG_COMPOUND),lookup);
            lightningPaid=com.appliedmoremachines.factory.FactoryAmounts.load(tag.getList("LightningPaid",Tag.TAG_COMPOUND),lookup);
            lightningOutput=com.appliedmoremachines.factory.FactoryAmounts.load(tag.getList("LightningOutput",Tag.TAG_COMPOUND),lookup);
            if(lightning==null||lightningPaid==null||lightningOutput==null)throw new IllegalStateException("Missing native lightning key for saved adaptive work");
            lightning=new LinkedHashMap<>(lightning);lightningPaid=new LinkedHashMap<>(lightningPaid);lightningOutput=new LinkedHashMap<>(lightningOutput);
        }
        CompoundTag save(HolderLookup.Provider lookup){var tag=new CompoundTag();tag.putInt("Ticks",ticks);tag.putInt("Duration",duration);tag.putDouble("Paid",paid);tag.putDouble("Total",total);tag.putBoolean("Boosted",boosted);tag.putBoolean("Tesla",tesla);tag.putBoolean("TeslaExtreme",teslaExtreme);
            tag.putBoolean("DirectNetworkPower", directNetworkPower);
            if (directNetworkPower && timeRecipe != null) tag.putString("DirectPowerRecipe", timeRecipe.toString());
            if (catalyzer) {
                tag.putBoolean("Catalyzer", true);
                tag.putBoolean("CatalyzerProduced", catalyzerProduced);
                tag.put("CatalyzerCatalyst", saveStack(catalyzerCatalyst, lookup));
                tag.put("CatalyzerFluid", catalyzerFluid.saveOptional(lookup));
                tag.putDouble("CatalyzerRate", catalyzerRate);
            }
            tag.putString("QuotaKey",quotaKey);tag.putInt("QuotaCopies",quotaCopies);
            if (dataFlow > 0) tag.putLong("DataFlow", dataFlow);
            var r=new ListTag();for(var stack:reserved)r.add(saveStack(stack,lookup));tag.put("Reserved",r);var p=new ListTag();for(var stack:products)p.add(saveStack(stack,lookup));tag.put("Products",p);
            tag.put("ReservedFluid",reservedFluid.saveOptional(lookup));tag.put("Fluid",fluid.saveOptional(lookup));
            tag.put("Lightning",com.appliedmoremachines.factory.FactoryAmounts.save(lightning,lookup));tag.put("LightningPaid",com.appliedmoremachines.factory.FactoryAmounts.save(lightningPaid,lookup));tag.put("LightningOutput",com.appliedmoremachines.factory.FactoryAmounts.save(lightningOutput,lookup));return tag;}
    }
}
