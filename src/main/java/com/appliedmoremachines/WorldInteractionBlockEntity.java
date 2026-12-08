package com.appliedmoremachines;

import com.appliedmoremachines.production.MachineUpgradeRules;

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
import com.appliedmoremachines.world.WorldInteractionItems;
import java.util.*;
import com.appliedmoremachines.world.WorldRecipes;
import com.appliedmoremachines.world.WorldRecipes.Kind;
import com.appliedmoremachines.world.WorldGravity;
import com.appliedmoremachines.world.WorldGravity.Operation;
import com.appliedmoremachines.adaptive.TeslaCoilNative;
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

import static com.appliedmoremachines.world.WorldInteractionItems.*;

public final class WorldInteractionBlockEntity extends BaseContainerBlockEntity
        implements IGridConnectedBlockEntity, IAEPowerStorage, WorldlyContainer, MachineTime.Target {
    private final MachineTime.State machineTime = new MachineTime.State();
    @Override public MachineTime.State machineTime() { return machineTime; }
    private static final int FLUX_EFFECT_COOLDOWN_TICKS = 80;
    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private java.util.List<ItemStack> pending = new java.util.ArrayList<>(), reserved = new java.util.ArrayList<>();
    private com.appliedmoremachines.world.WorldRecipes.Kind kind;
    private long displayTime;
    private List<WorldRecipes.Entry> cachedEntries;
    private List<ItemStack> cachedInputs = List.of();
    private List<Plan> cachedPlans = List.of();
    private ItemStack beeEgg = ItemStack.EMPTY;
    private static java.util.function.Consumer<WorldInteractionBlockEntity> clientEffects = machine -> {};
    private final List<ItemStack> activeDisplay = new ArrayList<>();
    private int fireToolSlot = -1;
    private Kind lastEffect;
    private Operation gravity = Operation.NONE, gravityEffect = Operation.NONE;
    private int gravityUpgrades, gravityBatchCount, gravityOwed;
    private boolean gravityOwedWhite;
    private long completedAt;
    private long paradoxAt = -1;
    private long fluxReadyAt;
    private boolean animating;
    private long lastStart = Long.MIN_VALUE;
    private final java.util.List<ItemStack> display = new java.util.ArrayList<>();
    public java.util.List<ItemStack> displayItems() { return display; }
    public ItemStack beeEgg() { return beeEgg; }
    public List<ItemStack> activeItems() { return activeDisplay; }
    public boolean animating() { return animating; }
    public boolean effectsDisabled() { return effectsDisabled; }
    public Kind lastEffect() { return lastEffect; }
    public Operation gravityOperation() { return gravity; }
    public Operation gravityEffect() { return gravityEffect; }
    public float paradoxAge(float partialTick) {
        return paradoxAt < 0 || level == null ? Float.MAX_VALUE : Math.max(0, level.getGameTime() - paradoxAt) + partialTick;
    }
    public boolean hasGravitonCollector() { return (gravityUpgrades & WorldGravity.COLLECTOR) != 0; }
    public boolean showsGravitonCollector() { return hasGravitonCollector() && animating && !effectsDisabled; }
    public boolean hasGravityUpgradeData() { return gravityUpgrades != 0 || gravityOwed > 0; }
    public boolean installGravityUpgrade(int bit) {
        if (level == null || level.isClientSide || !WorldGravity.loaded() || Integer.bitCount(bit) != 1
                || (bit & WorldGravity.ALL) == 0 || (gravityUpgrades & bit) != 0) return false;
        gravityUpgrades |= bit;
        setChanged();
        syncDisplay();
        return true;
    }
    public void saveGravityUpgradeData(CompoundTag tag) {
        tag.putInt("GravityUpgrades", gravityUpgrades);
        tag.putInt("GravityOwed", gravityOwed);
        tag.putBoolean("GravityOwedWhite", gravityOwedWhite);
    }
    public void loadGravityUpgradeData(CompoundTag tag) {
        gravityUpgrades = tag.getInt("GravityUpgrades") & WorldGravity.ALL;
        gravityOwed = Math.clamp(tag.getInt("GravityOwed"), 0, 128);
        gravityOwedWhite = tag.getBoolean("GravityOwedWhite");
    }
    public float effectAge(float partialTick) {
        return lastEffect == null || level == null ? Float.MAX_VALUE : Math.max(0, level.getGameTime() - completedAt) + partialTick;
    }
    public static void setClientEffects(java.util.function.Consumer<WorldInteractionBlockEntity> effects) { clientEffects = effects; }
    public void clientTick() { clientEffects.accept(this); }
    public com.appliedmoremachines.world.WorldRecipes.Kind displayKind() { return kind; }
    public float animationProgress(float partialTick) {
        if (duration <= 0) return 0;
        return Math.clamp((ticks + (animating && level != null ? Math.max(0, level.getGameTime() - displayTime) + partialTick : 0)) / duration, 0, 1);
    }

    private int ticks, duration, outputSides;
    private boolean autoExport, effectsDisabled;
    private final DissolutionEnergyStorage energy = new DissolutionEnergyStorage(this::setChanged, 8_000_000);
    private final IEnergyStorage forgeEnergy = new InfusionForgeEnergyStorage(energy);
    private final IManagedGridNode mainNode = GridHelper.createManagedNode(this, BlockEntityNodeListener.INSTANCE)
            .setInWorldNode(true).setFlags(GridFlags.REQUIRE_CHANNEL).setTagName("MainNode")
            .setIdlePowerUsage(0).setExposedOnSides(EnumSet.allOf(Direction.class))
            .setVisualRepresentation(ModBlocks.AE_WORLD_INTERACTION_MACHINE.get()).addService(IAEPowerStorage.class, this);
    private final ContainerData settings = new ContainerData() {
        @Override public int get(int index) {
            return switch (index) {
                case 0 -> autoExport ? 1 : 0;
                case 1 -> outputSides;
                case 2 -> ticks;
                case 3 -> duration;
                case 4 -> fireToolSlot + 1;
                case WorldInteractionMenu.EFFECTS_DISABLED_DATA -> effectsDisabled ? 1 : 0;
                case 6 -> customLimit(false) & 65535;
                case 7 -> customLimit(false) >>> 16;
                case 8 -> customLimit(true) & 65535;
                case 9 -> customLimit(true) >>> 16;
                default -> 0;
            };
        }

        @Override public void set(int index, int value) {
            if (index == 0) autoExport = value != 0;
            else if (index == 1) outputSides = value & InfusionOutputSide.ALL_SIDES;
            else if (index == WorldInteractionMenu.EFFECTS_DISABLED_DATA) {
                setEffectsDisabled(value != 0);
                return;
            } else return;
            setChanged();
        }

        @Override public int getCount() { return WorldInteractionMenu.DATA_COUNT; }
    };

    public WorldInteractionBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AE_WORLD_INTERACTION_MACHINE.get(), pos, state);
    }

    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> value) { items = value; }
    @Override protected Component getDefaultName() { return Component.translatable("block.ae2mm." + ID); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) { return new WorldInteractionMenu(id, inventory, this); }
    public ContainerData getSettings() { return settings; }

    private void setEffectsDisabled(boolean disabled) {
        if (effectsDisabled == disabled) return;
        effectsDisabled = disabled;
        if (disabled) {
            lastEffect = null;
            gravityEffect = Operation.NONE;
            paradoxAt = -1;
            completedAt = 0;
            var state = getBlockState();
            if (level != null && !level.isClientSide && state.getValue(WorldInteractionBlock.WINDOW) == WorldInteractionBlock.Window.GHOST) {
                level.setBlock(worldPosition, state.setValue(WorldInteractionBlock.WINDOW, WorldInteractionBlock.Window.PANEL), Block.UPDATE_ALL);
            }
        }
        setChanged();
        syncDisplay();
    }

    private int customLimit(boolean output) {
        var catalog = com.appliedmoremachines.processing.MachineProcessingRecipes.forMachine(level, "world");
        int limit = output ? catalog.outputLimit() : catalog.inputLimit();
        if (output && kind == Kind.CUSTOM) for (var stack : pending)
            if (stack.getCount() > stack.getMaxStackSize()) limit = Math.max(limit, (int) ((stack.getCount() + 63L) / 64 * 64));
        return limit;
    }

    public int slotLimit(int slot, ItemStack stack) {
        if (slot >= UPGRADE) return 1;
        int custom = customLimit(slot >= OUTPUT);
        return custom == 0 ? Math.min(64, stack.getMaxStackSize()) : custom;
    }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot >= 0 && slot < OUTPUT ? slot != fireToolSlot && !stack.isEmpty()
                : slot >= UPGRADE && slot < SIZE && speedSteps(stack) != 0 && MachineUpgradeRules.allowed(this, stack);
    }

    @Override public boolean canTakeItem(Container target, int slot, ItemStack stack) { return slot >= OUTPUT && slot < UPGRADE; }

    public void dropContents() {
        if (level == null) return;
        for (var stack : items) dropSplit(stack);
        for (var stack : reserved) dropSplit(stack);
        items.clear();
        reserved.clear();
    }

    private void dropSplit(ItemStack original) {
        var stack = original.copy();
        while (!stack.isEmpty()) net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(),
                worldPosition.getY(), worldPosition.getZ(), stack.split(Math.min(stack.getCount(), stack.getMaxStackSize())));
    }

    public int installUpgradeCards(ItemStack offered) {
        if (!MachineUpgradeRules.allowed(this, offered)) return 0;
        if (level == null || level.isClientSide || speedSteps(offered) == 0) return 0;
        int installed = 0;
        for (int slot = UPGRADE; slot < SIZE && installed < offered.getCount(); slot++) {
            if (getItem(slot).isEmpty()) {
                setItem(slot, offered.copyWithCount(1));
                installed++;
            }
        }
        return installed;
    }

    private boolean outputAllowed(Direction direction) {
        if (direction == null || outputSides == 0) return false;
        var front = getBlockState().getValue(WorldInteractionBlock.FACING);
        for (var side : InfusionOutputSide.values()) {
            if (side.worldDirection(front) == direction) return (outputSides & side.mask()) != 0;
        }
        return false;
    }

    @Override public int[] getSlotsForFace(Direction side) { return java.util.stream.IntStream.range(0,UPGRADE).toArray(); }

    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        return slot >= 0 && slot < OUTPUT && canPlaceItem(slot, stack) && stack.getCount() <= slotLimit(slot, stack);
    }

    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return slot >= OUTPUT && slot < UPGRADE && outputAllowed(side);
    }

    public IItemHandler getAutomationInventory(Direction side) {
        return new IItemHandler() {
            @Override public int getSlots() { return UPGRADE; }

            private void check(int slot) {
                if (slot < 0 || slot >= getSlots()) throw new IndexOutOfBoundsException(slot);
            }

            @Override public ItemStack getStackInSlot(int slot) { check(slot); return getItem(slot).copy(); }
            @Override public int getSlotLimit(int slot) { check(slot); return slotLimit(slot, ItemStack.EMPTY); }
            @Override public boolean isItemValid(int slot, ItemStack stack) { check(slot); return slot < OUTPUT && canPlaceItem(slot, stack); }

            @Override public ItemStack insertItem(int slot, ItemStack offered, boolean simulate) {
                if (!isItemValid(slot, offered)) return offered;
                var present = getItem(slot);
                if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, offered)) return offered;
                int limit = slotLimit(slot, offered);
                int count = Math.max(0, Math.min(offered.getCount(), limit - present.getCount()));
                if (!simulate && count > 0) setItem(slot, offered.copyWithCount(present.getCount() + count));
                return offered.copyWithCount(offered.getCount() - count);
            }

            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                check(slot);
                if (slot < OUTPUT || !outputAllowed(side) || amount <= 0) return ItemStack.EMPTY;
                var present = getItem(slot);
                int count = Math.min(Math.min(amount, present.getCount()), present.getMaxStackSize());
                return simulate ? present.copyWithCount(count) : removeItem(slot, count);
            }
        };
    }

    private void pushAdjacent(int slot) {
        if (!autoExport || outputSides == 0 || getItem(slot).isEmpty()) return;
        var front = getBlockState().getValue(WorldInteractionBlock.FACING);
        for (var side : InfusionOutputSide.values()) {
            if ((outputSides & side.mask()) == 0) continue;
            var direction = side.worldDirection(front);
            var pos = worldPosition.relative(direction);
            if (!level.hasChunkAt(pos)) continue;
            var target = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, direction.getOpposite());
            if (target == null) continue;
            var present = getItem(slot);
            int offered = present.getCount();
            var remainder = BulkItemExport.insert(target, present);
            int accepted = Math.clamp(offered - remainder.getCount(), 0, offered);
            if (accepted > 0) removeItem(slot, accepted);
            if (getItem(slot).isEmpty()) return;
        }
    }

    public void serverTick() {
        if (!MachineTime.enter(this)) return;
        if (level == null || level.isClientSide || isRemoved()) return;
        boolean online = mainNode.isActive();
        if (online && getAECurrentPower() < getAEMaxPower()) mainNode.ifPresent(grid ->
                DissolutionCharging.charge(energy, FactoryEnergy.source(grid, IActionSource.ofMachine(this))));
        if (online && gravityOwed > 0 && level.getGameTime() % 20 == 0) flushGravity();
        if (!effectsDisabled && paradoxAge(0) == WorldGravity.BREAK_TICKS) {
            WorldGravity.block("almost_flawless_budding_paradox").ifPresent(block -> {
                var sound = block.defaultBlockState().getSoundType();
                level.playSound(null, worldPosition, sound.getBreakSound(), SoundSource.BLOCKS,
                        (sound.getVolume() + 1) / 2, sound.getPitch() * .8f);
            });
        }
        if (autoExport && level.getGameTime()%4==0) for(int i=OUTPUT;i<UPGRADE;i++)pushAdjacent(i);
        boolean running=false, blocked=false, shortPower=false, residue=false;
        if(online) {
            if(kind==null && lastStart!=level.getGameTime()) {
                var plans = matchingPlans();
                residue = plans.isEmpty() && items.subList(0, OUTPUT).stream().anyMatch(stack -> !stack.isEmpty());
                for (Plan plan : plans) {
                    if (!canStartGravity(plan.entry)) { blocked = true; continue; }
                    if (!fits(plan.entry.results())) { blocked = true; continue; }
                    if (getAECurrentPower() < plan.entry.cost()) { shortPower = true; continue; }
                    if (start(plan, false)) { blocked = shortPower = false; break; }
                }
            }
            if(kind!=null){
                if(!fits(pendingProducts()) || !canFinishFire() || gravity != Operation.NONE && !WorldGravity.loaded()) blocked=true;
                else {
                    running=true; if(ticks<duration)ticks=MachineTime.advance(ticks,duration);
                    if (ticks >= duration && !(gravity == Operation.PARADOX && showingParadox())) {
                        deliver();
                        running = false;
                        // Completion animation is presentation-only and never delays a ready batch.
                        if (kind == null) {
                            for (Plan plan : matchingPlans()) {
                                if (!canStartGravity(plan.entry)) { blocked = true; continue; }
                                if (!fits(plan.entry.results())) { blocked = true; continue; }
                                if (getAECurrentPower() < plan.entry.cost()) { shortPower = true; continue; }
                                if (start(plan, false)) {
                                    running = true;
                                    blocked = shortPower = false;
                                    break;
                                }
                            }
                        }
                    }
                    setChanged();
                }
            }
        }
        boolean play = running && kind != Kind.CUSTOM;
        boolean changedAnimation = animating != play;
        animating = play;
        var state=getBlockState();var lamp=!online?WorldInteractionBlock.Lamp.BLACK:blocked || residue?WorldInteractionBlock.Lamp.YELLOW:
                shortPower || getAECurrentPower()==0 && kind==null?WorldInteractionBlock.Lamp.RED:WorldInteractionBlock.Lamp.GREEN;
        boolean finishing = lastEffect == Kind.FLUX && effectAge(0) < (kind == null ? 80 : 20)
                || lastEffect == Kind.EXPLOSION && effectAge(0) < 10 || showingParadox();
        boolean restoredParadox = kind == null && paradoxAge(0) < WorldGravity.BREAK_TICKS + WorldGravity.RESET_TICKS + WorldGravity.RESTORED_TICKS;
        var next=state.setValue(WorldInteractionBlock.LAMP,lamp).setValue(WorldInteractionBlock.WINDOW,
                !effectsDisabled && (restoredParadox || showingParadox() || (kind != Kind.CUSTOM && (play || finishing || kind == Kind.FIRE || kind == Kind.BEE)))
                        ? WorldInteractionBlock.Window.GHOST : WorldInteractionBlock.Window.PANEL);
        if (state != next) level.setBlock(worldPosition,next,Block.UPDATE_ALL);
        if (state != next || changedAnimation) syncDisplay();
    }
    private boolean showingParadox() {
        return paradoxAge(0) < WorldGravity.BREAK_TICKS + WorldGravity.RESET_TICKS;
    }
    private boolean canStartGravity(WorldRecipes.Entry entry) {
        var operation = entry.gravity();
        return operation.unlocked(gravityUpgrades) && (operation.produced(gravityUpgrades) == 0 || gravityOwed == 0);
    }
    private void flushGravity() {
        var key = WorldGravity.key(gravityOwedWhite);
        var grid = mainNode.getGrid();
        if (gravityOwed <= 0 || key == null || grid == null) return;
        var storage = grid.getStorageService().getInventory();
        long inserted = storage.insert(key, gravityOwed, Actionable.MODULATE, IActionSource.ofMachine(this));
        if (inserted > 0) {
            gravityOwed -= (int) Math.min(inserted, gravityOwed);
            setChanged();
        }
    }
    private record Plan(WorldRecipes.Entry entry, WorldRecipes.Allocation allocation) {}
    private List<Plan> matchingPlans() {
        List<ItemStack> inputs = items.subList(0, OUTPUT);
        if (inputs.stream().allMatch(ItemStack::isEmpty)) return List.of();
        var entries = WorldRecipes.all(level);
        boolean same = entries == cachedEntries && cachedInputs.size() == inputs.size();
        for (int i = 0; same && i < inputs.size(); i++) same = ItemStack.matches(inputs.get(i), cachedInputs.get(i));
        if (same) return cachedPlans;
        var plans = new ArrayList<Plan>();
        for (var entry : entries) {
            var allocation = WorldRecipes.allocate(entry.needs(),inputs);
            if (allocation != null) plans.add(new Plan(entry,allocation));
        }
        cachedEntries = entries;
        cachedInputs = inputs.stream().map(ItemStack::copy).toList();
        return cachedPlans = List.copyOf(plans);
    }
    public void onRodStrike() {
        if (kind != null || !mainNode.isActive() || lastStart == level.getGameTime()) return;
        for (var plan : matchingPlans()) {
            if (plan.entry.kind() == Kind.LIGHTNING && fits(plan.entry.results()) && start(plan, true)) return;
        }
    }
    private boolean takeLightning(){
        var grid=mainNode.getGrid();if(grid==null || !TeslaCoilNative.available())return false;
        var inventory=grid.getStorageService().getInventory();var source=IActionSource.ofMachine(this);
        return inventory.extract(TeslaCoilNative.outputKey(false),1,Actionable.MODULATE,source)==1;
    }
    private boolean start(Plan plan, boolean struck){
        var entry=plan.entry;
        if (!canStartGravity(entry) || getAECurrentPower() < entry.cost()) return false;
        var result=new ArrayList<>(entry.assemble(level,items.subList(0,OUTPUT)));
        int toolSlot = -1;
        var usedSlots=new ArrayList<Integer>();var held=new ArrayList<ItemStack>();
        for (int i = 0; i < OUTPUT; i++) {
            if (plan.allocation.taken()[i] <= 0) continue;
            if (entry.kind() == Kind.FIRE) toolSlot = i;
            else {
                usedSlots.add(i);
                held.add(getItem(i).copyWithCount(plan.allocation.taken()[i]));
            }
        }
        if (!fits(result) || entry.kind() == Kind.LIGHTNING && !struck && !takeLightning()) return false;
        kind=entry.kind();fireToolSlot=toolSlot;reserved=held;pending=result;
        gravity=entry.gravity();gravityBatchCount=gravity.produced(gravityUpgrades);
        if (kind == Kind.CUSTOM) { lastEffect = null; gravityEffect = Operation.NONE; completedAt = 0; animating = false; }
        int[] sourceSlots=usedSlots.stream().mapToInt(Integer::intValue).toArray();
        for(int j=0;j<sourceSlots.length;j++)removeItem(sourceSlots[j],reserved.get(j).getCount());
        beeEgg=kind==Kind.BEE?entry.needs().getFirst().exact().copy():ItemStack.EMPTY;
        extractAEPower(entry.cost(),Actionable.MODULATE,PowerMultiplier.ONE);int speed=0;for(int i=UPGRADE;i<SIZE;i++)speed+=speedSteps(getItem(i));
        duration=entry.duration(speed);ticks=0;lastStart=level.getGameTime();syncDisplay();setChanged();return true;
    }
    private boolean fits(List<ItemStack> products){return layout(products)!=null;}
    private List<ItemStack> layout(List<ItemStack> products){
        var slots=new ArrayList<ItemStack>();for(int i=OUTPUT;i<UPGRADE;i++)slots.add(getItem(i).copy());
        for(var stack:products){int left=stack.getCount();for(int pass=0;pass<2;pass++)for(int i=0;i<slots.size() && left>0;i++){
            var old=slots.get(i);if(pass==0?(old.isEmpty()||!ItemStack.isSameItemSameComponents(old,stack)):!old.isEmpty())continue;
            int accepted=Math.min(left,slotLimit(OUTPUT+i,stack)-old.getCount());if(accepted>0){slots.set(i,stack.copyWithCount(old.getCount()+accepted));left-=accepted;}}
            if(left>0)return null;}
        return slots;
    }
    private int emptyInput() {
        for (int i = 0; i < OUTPUT; i++) if (getItem(i).isEmpty()) return i;
        return -1;
    }
    private ItemStack legacyFireTool() {
        if (kind == Kind.FIRE && fireToolSlot < 0) for (var stack : pending)
            if (stack.is(net.minecraft.world.item.Items.FLINT_AND_STEEL)) return stack;
        return ItemStack.EMPTY;
    }
    private List<ItemStack> pendingProducts() {
        var legacyTool = legacyFireTool();
        return legacyTool.isEmpty() ? pending : pending.stream().filter(s -> s != legacyTool).toList();
    }
    private boolean canFinishFire() {
        return kind != Kind.FIRE || (fireToolSlot >= 0 ? getItem(fireToolSlot).is(net.minecraft.world.item.Items.FLINT_AND_STEEL)
                : legacyFireTool().isEmpty() || emptyInput() >= 0);
    }
    private void deliver() {
        var after = layout(pendingProducts());
        if (after == null || !canFinishFire()) return;
        var legacyTool = legacyFireTool();
        if (!legacyTool.isEmpty()) items.set(emptyInput(), legacyTool);
        if (kind == Kind.FIRE && fireToolSlot >= 0) {
            var tool = getItem(fireToolSlot);
            if (!tool.has(net.minecraft.core.component.DataComponents.UNBREAKABLE)) {
                int damage = tool.getDamageValue() + 8;
                if (damage >= tool.getMaxDamage()) {
                    items.set(fireToolSlot, ItemStack.EMPTY);
                    if (!effectsDisabled) level.playSound(null, worldPosition, SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 1f, 1f);
                } else tool.setDamageValue(damage);
            }
        }
        for (int i = 0; i < after.size(); i++) items.set(OUTPUT + i, after.get(i));
        long now = level.getGameTime();
        if (!effectsDisabled && gravity == Operation.PARADOX) paradoxAt = now;
        if (!effectsDisabled && kind != Kind.CUSTOM && (kind != Kind.FLUX || now >= fluxReadyAt)) {
            completedAt = now;
            lastEffect = kind;
            gravityEffect = gravity;
            if (kind == Kind.FLUX) fluxReadyAt = now + FLUX_EFFECT_COOLDOWN_TICKS;
            playCompletionSound();
        }
        if (gravityBatchCount > 0) {
            gravityOwed = gravityBatchCount;
            gravityOwedWhite = gravity.white();
            flushGravity();
        }
        gravity = Operation.NONE;
        gravityBatchCount = 0;
        reserved.clear(); pending.clear(); kind = null; beeEgg = ItemStack.EMPTY;
        duration = ticks = 0; fireToolSlot = -1; animating = false; syncDisplay();
    }
    private void playCompletionSound() {
        var sound = switch (lastEffect) {
            case WATER -> SoundEvents.GENERIC_SPLASH;
            case LAVA -> SoundEvents.LAVA_POP;
            case ANVIL -> SoundEvents.ANVIL_LAND;
            case FIRE -> SoundEvents.FIREWORK_ROCKET_LARGE_BLAST;
            case EXPLOSION -> SoundEvents.GENERIC_EXPLODE.value();
            case FLUX -> SoundEvents.DRAGON_FIREBALL_EXPLODE;
            case BEE, LIGHTNING, TIME, CUSTOM, GRAVITY -> null;
        };
        float pitch = lastEffect == Kind.FIRE ? 0.8f + 0.4f * level.random.nextFloat() : 1f;
        if (sound != null) level.playSound(null, worldPosition, sound, SoundSource.BLOCKS,
                lastEffect == Kind.FIRE || lastEffect == Kind.FLUX ? 1f : .65f, pitch);
    }
    private static void saveList(CompoundTag tag,String key,List<ItemStack> stacks,HolderLookup.Provider lookup){var list=new net.minecraft.nbt.ListTag();for(var stack:stacks)if(!stack.isEmpty())list.add(stack.save(lookup));tag.put(key,list);}
    private static List<ItemStack> readList(CompoundTag tag,String key,HolderLookup.Provider lookup){var result=new ArrayList<ItemStack>();for(var el:tag.getList(key,10))ItemStack.parse(lookup,el).ifPresent(result::add);return result;}
    private static void saveWorkStacks(CompoundTag tag, String key, List<ItemStack> stacks, HolderLookup.Provider lookup) {
        var stored = new net.minecraft.nbt.ListTag();
        for (var stack : stacks) stored.add(AdaptiveCompactFactoryBlockEntity.saveStack(stack, lookup));
        tag.put(key, stored);
    }
    private static List<ItemStack> loadWorkStacks(CompoundTag tag, String key, HolderLookup.Provider lookup) {
        if (!tag.contains(key + "Stacks")) return readList(tag, key, lookup);
        var result = new ArrayList<ItemStack>();
        var stored = tag.getList(key + "Stacks", 10);
        for (int i = 0; i < stored.size(); i++) {
            var stack = AdaptiveCompactFactoryBlockEntity.loadStack(stored.getCompound(i), lookup);
            if (!stack.isEmpty()) result.add(stack);
        }
        return result;
    }
    private static Kind readKind(CompoundTag tag){try{return Kind.valueOf(tag.getString("Operation"));}catch(IllegalArgumentException ex){return null;}}
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        var shown = new ArrayList<ItemStack>();
        for (var s : items.subList(0, OUTPUT)) if (!s.isEmpty()) shown.add(s.copyWithCount(1));
        if (kind != null && kind != Kind.CUSTOM) {
            var active = reserved.stream().map(s -> s.copyWithCount(1)).toList();
            for (var s : active) if (shown.stream().noneMatch(x -> ItemStack.isSameItemSameComponents(x,s))) shown.add(s);
            saveList(tag, "ActiveDisplay", active, lookup);
            tag.putString("Operation", kind.name());
        }
        saveList(tag, "Display", shown, lookup);
        if (!beeEgg.isEmpty()) tag.put("Bee", beeEgg.save(lookup));
        tag.putInt("Ticks", ticks);
        tag.putInt("Duration", duration);
        tag.putBoolean("Animating", animating);
        tag.putBoolean("EffectsDisabled", effectsDisabled);
        tag.putInt("GravityUpgrades", gravityUpgrades);
        tag.putString("GravityOperation", gravity.name());
        tag.putString("GravityEffect", gravityEffect.name());
        if (paradoxAt >= 0) tag.putLong("GravityParadoxAt", paradoxAt);
        if (lastEffect != null) tag.putString("Effect", lastEffect.name());
        tag.putLong("CompletedAt", completedAt);
        return tag;
    }
    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider lookup) {
        display.clear(); display.addAll(readList(tag, "Display", lookup));
        activeDisplay.clear(); activeDisplay.addAll(readList(tag, "ActiveDisplay", lookup));
        kind = readKind(tag);
        gravityUpgrades = tag.getInt("GravityUpgrades") & WorldGravity.ALL;
        gravity = Operation.read(tag.getString("GravityOperation"));
        loadEffect(tag);
        beeEgg = ItemStack.parseOptional(lookup, tag.getCompound("Bee"));
        ticks = tag.getInt("Ticks"); duration = tag.getInt("Duration"); animating = tag.getBoolean("Animating");
        displayTime = level == null ? 0 : level.getGameTime();
    }
    private void loadEffect(CompoundTag tag) {
        effectsDisabled = tag.getBoolean("EffectsDisabled");
        gravityEffect = Operation.read(tag.getString("GravityEffect"));
        paradoxAt = tag.contains("GravityParadoxAt") ? tag.getLong("GravityParadoxAt") : -1;
        try { lastEffect = Kind.valueOf(tag.getString("Effect")); }
        catch (IllegalArgumentException ignored) { lastEffect = null; }
        completedAt = tag.getLong("CompletedAt");
    }
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);}
    @Override public void onDataPacket(net.minecraft.network.Connection connection,net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet,HolderLookup.Provider lookup){handleUpdateTag(packet.getTag(),lookup);}
    private void syncDisplay(){if(level!=null && !level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);}
    @Override public void setItem(int i, ItemStack stack) {
        int limit = slotLimit(i, stack);
        var previous = items.get(i);
        if (ItemStack.isSameItemSameComponents(previous, stack)) limit = Math.max(limit, previous.getCount());
        items.set(i, stack.getCount() > limit ? stack.copyWithCount(limit) : stack);
        setChanged();
        if (i < OUTPUT) syncDisplay();
    }
    @Override public ItemStack removeItem(int i,int n){var result=super.removeItem(i,n);if(i<OUTPUT && !result.isEmpty())syncDisplay();return result;}
    @Override public IManagedGridNode getMainNode() { return mainNode; }
    @Override public void saveChanges() { setChanged(); }
    public void setOwner(Player player) { mainNode.setOwningPlayer(player); }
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
        var stored = new net.minecraft.nbt.ListTag();
        for (var stack : items) stored.add(AdaptiveCompactFactoryBlockEntity.saveStack(stack, lookup));
        tag.put("WorldItems", stored);
        saveWorkStacks(tag, "ReservedStacks", reserved, lookup);
        saveWorkStacks(tag, "PendingStacks", pending, lookup);
        if (fireToolSlot >= 0) tag.putInt("FireToolSlot", fireToolSlot);
        tag.putLong("FluxReadyAt", fluxReadyAt);
        saveGravityUpgradeData(tag);
        tag.putString("GravityOperation", gravity.name());
        tag.putString("GravityEffect", gravityEffect.name());
        if (paradoxAt >= 0) tag.putLong("GravityParadoxAt", paradoxAt);
        tag.putInt("GravityBatchCount", gravityBatchCount);
        if (lastEffect != null) {
            tag.putString("Effect", lastEffect.name());
            tag.putLong("CompletedAt", completedAt);
        }
        if(kind!=null)tag.putString("Operation",kind.name()); if(!beeEgg.isEmpty())tag.put("Bee",beeEgg.save(lookup));
        tag.putInt("Ticks", ticks);
        tag.putInt("Duration", duration);
        tag.putDouble("StoredAE", getAECurrentPower());
        tag.putBoolean("AutoExport", autoExport);
        tag.putBoolean("EffectsDisabled", effectsDisabled);
        tag.putInt("OutputSides", outputSides);
        mainNode.saveToNBT(tag);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        if (tag.contains("WorldItems")) {
            var stored = tag.getList("WorldItems", 10);
            for (int i = 0; i < Math.min(stored.size(), items.size()); i++)
                items.set(i, AdaptiveCompactFactoryBlockEntity.loadStack(stored.getCompound(i), lookup));
        } else ContainerHelper.loadAllItems(tag, items, lookup);
        pending=loadWorkStacks(tag, "Pending", lookup); reserved=loadWorkStacks(tag, "Reserved", lookup);
        kind=readKind(tag); beeEgg=ItemStack.parseOptional(lookup,tag.getCompound("Bee"));
        loadGravityUpgradeData(tag);
        gravity = kind == null ? Operation.NONE : Operation.read(tag.getString("GravityOperation"));
        gravityBatchCount = Math.clamp(tag.getInt("GravityBatchCount"), 0, gravity.particles);
        fireToolSlot = kind == Kind.FIRE && tag.contains("FireToolSlot") ? Math.clamp(tag.getInt("FireToolSlot"), -1, OUTPUT - 1) : -1;
        fluxReadyAt = tag.getLong("FluxReadyAt");
        loadEffect(tag);
        duration=kind==null?0:Math.clamp(tag.getInt("Duration"),1,4800); ticks=Math.clamp(tag.getInt("Ticks"),0,duration);
        energy.load(tag.getDouble("StoredAE"));
        autoExport = tag.getBoolean("AutoExport");
        outputSides = tag.getInt("OutputSides") & InfusionOutputSide.ALL_SIDES;
        mainNode.loadFromNBT(tag);
    }
}
