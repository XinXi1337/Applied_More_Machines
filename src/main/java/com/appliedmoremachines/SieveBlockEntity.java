package com.appliedmoremachines;

import com.appliedmoremachines.production.MachineUpgradeRules;

import appeng.api.config.*;
import appeng.api.networking.*;
import appeng.api.networking.energy.IAEPowerStorage;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.MEStorage;
import appeng.me.helpers.BlockEntityNodeListener;
import appeng.me.helpers.IGridConnectedBlockEntity;
import com.appliedmoremachines.automation.BulkItemExport;
import com.appliedmoremachines.dissolution.DissolutionCharging;
import com.appliedmoremachines.dissolution.DissolutionEnergyStorage;
import com.appliedmoremachines.factory.FactoryEnergy;
import com.appliedmoremachines.grower.TimeCrystalGrowerItems;
import com.appliedmoremachines.hammer.HammerRecipes;
import com.appliedmoremachines.processing.MachineTime;
import com.appliedmoremachines.sieve.SieveCompaction;
import com.appliedmoremachines.sieve.SieveRecipes;
import com.appliedmoremachines.sieve.SieveWork;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;

public sealed class SieveBlockEntity extends BaseContainerBlockEntity
        implements IGridConnectedBlockEntity, IAEPowerStorage, WorldlyContainer, MachineTime.Target, SieveWork.Host permits HammerBlockEntity {
    public static final String ID = "ae_sieve";
    public static final int INPUTS = 9, OUTPUT = INPUTS, TOOL = OUTPUT + 16, UPGRADE = TOOL + 1, SIZE = UPGRADE + 4;
    public static final int CAPACITY = 256_000, FEE_FE = 1_000;
    private static final int EMPTY_PULL_INTERVAL = 40, BLOCKED_OUTPUT_INTERVAL = 20;
    private static final int[] AUTOMATION_SLOTS = java.util.stream.IntStream.range(0, TOOL).toArray();
    private final MachineTime.State machineTime = new MachineTime.State();
    private final DissolutionEnergyStorage energy = new DissolutionEnergyStorage(this::setChanged, CAPACITY);
    private final IEnergyStorage forgeEnergy = new InfusionForgeEnergyStorage(energy);
    private final IManagedGridNode mainNode;
    private final boolean hammer;
    private final IActionSource source = IActionSource.ofMachine(this);
    private final SieveWork work;
    private final Map<AEItemKey, Long> compactionRemainders = new LinkedHashMap<>();
    private final Map<AEItemKey, Long> pending = new LinkedHashMap<>();
    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private ItemStack passiveChoice = ItemStack.EMPTY, visualMesh = ItemStack.EMPTY;
    private boolean autoExport, direct, compact, pullOnSelection;
    private long nextEmptyPullAt = Long.MIN_VALUE, nextOutputAttemptAt = Long.MIN_VALUE;
    private int outputSides;

    public SieveBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.AE_SIEVE.get(), ModBlocks.AE_SIEVE.get(), pos, state, false);
    }
    protected SieveBlockEntity(BlockEntityType<?> type, Block visual, BlockPos pos, BlockState state, boolean hammer) {
        super(type, pos, state);
        this.hammer = hammer;
        work = hammer ? null : new SieveWork();
        mainNode = GridHelper.createManagedNode(this, BlockEntityNodeListener.INSTANCE)
                .setInWorldNode(true).setFlags(GridFlags.REQUIRE_CHANNEL).setTagName("MainNode")
                .setIdlePowerUsage(0).setExposedOnSides(EnumSet.allOf(Direction.class))
                .setVisualRepresentation(visual).addService(IAEPowerStorage.class, this);
    }
    public static String id(boolean hammer) { return hammer ? HammerBlockEntity.ID : ID; }
    protected int workProgress() { return work.progress(); }
    protected int workDuration() { return work.duration(); }
    protected CompoundTag saveWork(HolderLookup.Provider lookup) { return work.save(lookup); }
    protected void loadWork(CompoundTag tag, HolderLookup.Provider lookup) { work.load(tag, lookup); }
    public List<ItemStack> availableChoices() { return SieveRecipes.get(level).choices(); }
    protected boolean acceptsMaterial(ItemStack stack) { return SieveRecipes.get(level).accepts(stack); }
    protected boolean acceptsTool(ItemStack stack) { return validTool(hammer, stack); }
    public static boolean validTool(boolean hammer, ItemStack stack) {
        return hammer ? HammerRecipes.tool(stack) != null : SieveRecipes.isMesh(stack);
    }
    @Override public MachineTime.State machineTime() { return machineTime; }
    @Override public IManagedGridNode getMainNode() { return mainNode; }
    @Override public void saveChanges() { setChanged(); }
    public void setOwner(Player player) { mainNode.setOwningPlayer(player); }
    public IEnergyStorage getForgeEnergyStorage() { return forgeEnergy; }
    @Override protected Component getDefaultName() { return Component.translatable("block.ae2mm." + id(hammer)); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) { return new SieveMenu(id, inventory, this, hammer); }
    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> value) { items = value; }

    private final ContainerData settings = new ContainerData() {
        @Override public int get(int index) {
            return switch (index) {
                case 0 -> autoExport ? 1 : 0;
                case 1 -> outputSides;
                case 2 -> workProgress();
                case 3 -> workDuration();
                case 4 -> direct ? 1 : 0;
                case 5 -> passiveChoice.isEmpty() ? 0 : 1;
                case 6 -> !hammer && compact ? 1 : 0;
                default -> 0;
            };
        }
        @Override public void set(int index, int value) {
            if (index == 0) autoExport = value != 0;
            else if (index == 1) outputSides = value & InfusionOutputSide.ALL_SIDES;
            else if (index == 4) direct = value != 0;
            else if (index == 6 && !hammer) {
                compact = value != 0;
                if (!compact) {
                    compactionRemainders.forEach((key, count) -> pending.merge(key, count, Long::sum));
                    compactionRemainders.clear();
                }
            }
            else return;
            setChanged();
        }
        @Override public int getCount() { return SieveMenu.DATA_COUNT; }
    };
    public ContainerData settings() { return settings; }
    public ItemStack passiveChoice() { return passiveChoice.copy(); }
    public boolean select(ItemStack stack) {
        if (!acceptsMaterial(stack)) return false;
        passiveChoice = ItemStack.isSameItemSameComponents(passiveChoice, stack) ? ItemStack.EMPTY : stack.copyWithCount(1);
        pullOnSelection = !passiveChoice.isEmpty();
        nextEmptyPullAt = Long.MIN_VALUE;
        setChanged();
        return true;
    }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot == TOOL) return acceptsTool(stack);
        if (slot >= UPGRADE && slot < SIZE) return TimeCrystalGrowerItems.speedSteps(stack) > 0 && MachineUpgradeRules.allowed(this, stack);
        return slot >= 0 && slot < INPUTS && acceptsMaterial(stack);
    }
    public static boolean validItem(Level level, int slot, ItemStack stack, boolean hammer) {
        if (slot == TOOL) return validTool(hammer, stack);
        if (slot >= UPGRADE && slot < SIZE) return TimeCrystalGrowerItems.speedSteps(stack) > 0;
        return slot >= 0 && slot < INPUTS && (hammer ? HammerRecipes.get(level).accepts(stack) : SieveRecipes.get(level).accepts(stack));
    }
    @Override public void setItem(int slot, ItemStack stack) {
        super.setItem(slot, slot >= TOOL && !stack.isEmpty() ? stack.copyWithCount(1) : stack);
        if (slot == TOOL) meshChanged();
    }
    @Override public ItemStack removeItem(int slot, int count) {
        var removed = super.removeItem(slot, count);
        if (slot == TOOL && !removed.isEmpty()) meshChanged();
        return removed;
    }
    @Override public void clearContent() {
        boolean hadMesh = !getItem(TOOL).isEmpty();
        super.clearContent();
        if (hadMesh) meshChanged();
    }
    @Override public ItemStack removeItemNoUpdate(int slot) {
        var removed = super.removeItemNoUpdate(slot);
        if (slot == TOOL && !removed.isEmpty()) meshChanged();
        return removed;
    }
    private void meshChanged() {
        if (!hammer && level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }
    public ItemStack visualMesh() { return visualMesh; }
    public int installCards(ItemStack stack) {
        if (!MachineUpgradeRules.allowed(this, stack)) return 0;
        if (TimeCrystalGrowerItems.speedSteps(stack) == 0) return 0;
        int moved = 0;
        for (int slot = UPGRADE; slot < SIZE && moved < stack.getCount(); slot++) if (getItem(slot).isEmpty()) {
            setItem(slot, stack.copyWithCount(1));
            moved++;
        }
        return moved;
    }

    @Override public int[] getSlotsForFace(Direction direction) { return AUTOMATION_SLOTS.clone(); }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction direction) {
        return slot >= 0 && slot < INPUTS && stack.getCount() <= stack.getMaxStackSize() && canPlaceItem(slot, stack);
    }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction direction) { return slot >= OUTPUT && slot < TOOL; }
    public IItemHandler getAutomationInventory(Direction side) {
        return new IItemHandler() {
            @Override public int getSlots() { return TOOL; }
            @Override public ItemStack getStackInSlot(int slot) { return getItem(Objects.checkIndex(slot, TOOL)).copy(); }
            @Override public int getSlotLimit(int slot) { Objects.checkIndex(slot, TOOL); return 64; }
            @Override public boolean isItemValid(int slot, ItemStack stack) {
                return Objects.checkIndex(slot, TOOL) < INPUTS && canPlaceItem(slot, stack);
            }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (!isItemValid(slot, stack)) return stack;
                var present = getItem(slot);
                if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, stack)) return stack;
                int count = Math.min(stack.getCount(), Math.min(64, stack.getMaxStackSize()) - present.getCount());
                if (count <= 0) return stack;
                if (!simulate) setItem(slot, stack.copyWithCount(present.getCount() + count));
                return stack.copyWithCount(stack.getCount() - count);
            }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (Objects.checkIndex(slot, TOOL) < OUTPUT || amount <= 0) return ItemStack.EMPTY;
                var present = getItem(slot);
                int count = Math.min(amount, Math.min(present.getMaxStackSize(), present.getCount()));
                return simulate ? present.copyWithCount(count) : removeItem(slot, count);
            }
        };
    }

    public void serverTick() {
        if (!MachineTime.enter(this) || !(level instanceof ServerLevel world) || isRemoved()) return;
        boolean active = mainNode.isActive();
        var grid = active ? mainNode.getGrid() : null;
        var storage = grid == null ? null : grid.getStorageService().getInventory();
        if (grid != null && getAECurrentPower() < CAPACITY)
            DissolutionCharging.charge(energy, FactoryEnergy.source(grid, source));
        long now = world.getGameTime();
        tickPassivePull(storage, now);
        flushIfDue(storage, now);
        var mesh = getItem(TOOL);
        if (active && pending.isEmpty() && (workDuration() > 0 || acceptsTool(mesh) && hasMaterials())) {
            int speed = 0, overclock = 0;
            for (int slot = UPGRADE; slot < SIZE; slot++) {
                int step = TimeCrystalGrowerItems.speedSteps(getItem(slot));
                if (step == 1) speed++;
                else if (step == 2) overclock++;
            }
            if (process(world, mesh, speed, overclock)) {
                flushIfDue(storage, now);
                if (storage != null && !passiveChoice.isEmpty()) attemptPassivePull(storage, now);
            }
        }
        if (autoExport && outputSides != 0 && now % 4 == 0) pushAdjacent();
    }

    protected boolean process(ServerLevel world, ItemStack mesh, int speed, int overclock) {
        int meshParallel = SieveRecipes.meshParallel(mesh);
        return work.tick(this, INPUTS, SieveRecipes.get(world), meshParallel > 0 ? mesh : ItemStack.EMPTY,
                SieveWork.parallel(speed, overclock, meshParallel), SieveWork.duration(speed, overclock, enchant(mesh, Enchantments.EFFICIENCY)),
                enchant(mesh, Enchantments.FORTUNE), PowerUnit.FE.convertTo(PowerUnit.AE, FEE_FE),
                () -> lootContext(world), world.getRandom());
    }
    protected static LootContext lootContext(ServerLevel world) {
        return new LootContext.Builder(new LootParams(world, Map.of(), Map.of(), 0)).create(Optional.empty());
    }

    protected int enchant(ItemStack mesh, ResourceKey<Enchantment> key) {
        return level.registryAccess().lookup(Registries.ENCHANTMENT).flatMap(registry -> registry.get(key))
                .map(mesh::getEnchantmentLevel).orElse(0);
    }
    private boolean hasMaterials() {
        for (int i = 0; i < INPUTS; i++) if (!getItem(i).isEmpty()) return true;
        return false;
    }
    private void tickPassivePull(MEStorage storage, long now) {
        if (passiveChoice.isEmpty()) return;
        if (pullOnSelection && storage != null) {
            pullOnSelection = false;
            attemptPassivePull(storage, now);
            setChanged();
        } else if (hasMaterials()) nextEmptyPullAt = Long.MIN_VALUE;
        else if (nextEmptyPullAt == Long.MIN_VALUE) nextEmptyPullAt = now + EMPTY_PULL_INTERVAL;
        else if (storage != null && now >= nextEmptyPullAt) attemptPassivePull(storage, now);
    }
    private void attemptPassivePull(MEStorage storage, long now) {
        pullMaterials(storage);
        nextEmptyPullAt = hasMaterials() ? Long.MIN_VALUE : now + EMPTY_PULL_INTERVAL;
    }
    private void pullMaterials(MEStorage storage) {
        if (!acceptsMaterial(passiveChoice)) return;
        int limit = Math.min(64, passiveChoice.getMaxStackSize());
        int room = 0;
        boolean foreign = false;
        for (int i = 0; i < INPUTS; i++) {
            var stack = getItem(i);
            if (stack.isEmpty() || ItemStack.isSameItemSameComponents(stack, passiveChoice)) room += Math.max(0, limit - stack.getCount());
            else {
                int count = (int) Math.clamp(storage.insert(AEItemKey.of(stack), stack.getCount(), Actionable.MODULATE, source), 0, stack.getCount());
                if (count > 0) removeItem(i, count);
                if (getItem(i).isEmpty()) room += limit;
                else foreign = true;
            }
        }
        if (room == 0 || foreign) return;
        int taken = (int) Math.clamp(storage.extract(AEItemKey.of(passiveChoice), room, Actionable.MODULATE, source), 0, room);
        for (int i = 0; i < INPUTS && taken > 0; i++) {
            int present = getItem(i).getCount();
            int put = Math.min(taken, Math.max(0, limit - present));
            if (put == 0) continue;
            setItem(i, passiveChoice.copyWithCount(present + put));
            taken -= put;
        }
    }

    @Override public ItemStack input(int slot) { return getItem(slot); }
    @Override public boolean powered(double amount) { return Double.isFinite(amount) && amount > 0 && getAECurrentPower() >= amount; }
    @Override public void dirty() { setChanged(); }
    @Override public void complete(ItemStack input, int copies, double fee, Map<AEItemKey, Long> output) {
        extractAEPower(fee, Actionable.MODULATE, PowerMultiplier.ONE);
        for (int i = 0; i < INPUTS && copies > 0; i++) if (ItemStack.isSameItemSameComponents(input, getItem(i))) {
            int count = Math.min(copies, getItem(i).getCount());
            removeItem(i, count);
            copies -= count;
        }
        if (!hammer && compact) SieveCompaction.pack(level, output, compactionRemainders, pending);
        else output.forEach((key, count) -> pending.merge(key, count, Long::sum));
        setChanged();
    }
    private void flushIfDue(MEStorage storage, long now) {
        if (pending.isEmpty() || now < nextOutputAttemptAt) return;
        flush(storage);
        nextOutputAttemptAt = pending.isEmpty() ? Long.MIN_VALUE : now + BLOCKED_OUTPUT_INTERVAL;
    }
    private void flush(MEStorage storage) {
        var it = pending.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            var key = entry.getKey();
            long before = entry.getValue(), remaining = before;
            if (direct && storage != null) remaining -= Math.clamp(storage.insert(key, remaining, Actionable.MODULATE, source), 0, remaining);
            var stack = key.toStack();
            int limit = Math.min(64, stack.getMaxStackSize());
            for (int pass = 0; pass < 2 && remaining > 0; pass++) for (int slot = OUTPUT; slot < TOOL && remaining > 0; slot++) {
                var present = getItem(slot);
                if (pass == 0 ? !ItemStack.isSameItemSameComponents(present, stack) : !present.isEmpty()) continue;
                int count = (int) Math.min(remaining, limit - present.getCount());
                if (count <= 0) continue;
                setItem(slot, stack.copyWithCount(present.getCount() + count));
                remaining -= count;
            }
            if (remaining == 0) it.remove();
            else entry.setValue(remaining);
            if (remaining != before) setChanged();
        }
    }
    private void pushAdjacent() {
        boolean hasOutput = false;
        for (int slot = OUTPUT; slot < TOOL && !hasOutput; slot++) hasOutput = !getItem(slot).isEmpty();
        if (!hasOutput) return;
        for (var side : InfusionOutputSide.values()) {
            if ((side.mask() & outputSides) == 0) continue;
            var face = side.worldDirection(getBlockState().getValue(SieveBlock.FACING));
            var target = worldPosition.relative(face);
            if (!level.hasChunkAt(target)) continue;
            var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, target, face.getOpposite());
            if (handler == null) continue;
            for (int slot = OUTPUT; slot < TOOL; slot++) {
                var present = getItem(slot);
                if (present.isEmpty()) continue;
                int moved = present.getCount() - BulkItemExport.insert(handler, present).getCount();
                if (moved > 0) removeItem(slot, moved);
            }
        }
    }
    public void dropPending() {
        compactionRemainders.forEach((key, count) -> pending.merge(key, count, Long::sum));
        compactionRemainders.clear();
        pending.forEach((key, total) -> {
            var stack = key.toStack();
            long remaining = total;
            while (remaining > 0) {
                int count = (int) Math.min(remaining, stack.getMaxStackSize());
                Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack.copyWithCount(count));
                remaining -= count;
            }
        });
        pending.clear();
    }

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
    @Override public double extractAEPower(double amount, Actionable mode, PowerMultiplier multiplier) { return energy.extractAEPower(amount, mode, multiplier); }
    @Override public double getAECurrentPower() { return energy.getAECurrentPower(); }
    @Override public double getAEMaxPower() { return CAPACITY; }
    @Override public boolean isAEPublicPowerStorage() { return false; }
    @Override public AccessRestriction getPowerFlow() { return energy.getPowerFlow(); }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        tag.put("Mesh", getItem(TOOL).saveOptional(lookup));
        return tag;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider lookup) {
        visualMesh = ItemStack.parseOptional(lookup, tag.getCompound("Mesh"));
    }
    @Override public void onDataPacket(net.minecraft.network.Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider lookup) {
        handleUpdateTag(packet.getTag(), lookup);
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        ContainerHelper.saveAllItems(tag, items, lookup);
        tag.putDouble("StoredAE", getAECurrentPower());
        tag.putBoolean("AutoExport", autoExport); tag.putBoolean("Direct", direct); tag.putInt("OutputSides", outputSides);
        tag.put("Choice", passiveChoice.saveOptional(lookup)); tag.put("Work", saveWork(lookup));
        if (pullOnSelection) tag.putBoolean("PullOnSelection", true);
        saveOutputs(tag, "Pending", pending, lookup);
        if (!hammer) {
            tag.putBoolean("CompactDrops", compact);
            saveOutputs(tag, "CompactionRemainders", compactionRemainders, lookup);
        }
        mainNode.saveToNBT(tag);
    }
    private static void saveOutputs(CompoundTag tag, String name, Map<AEItemKey, Long> values, HolderLookup.Provider lookup) {
        if (values.isEmpty()) return;
        var list = new ListTag();
        values.forEach((key, count) -> {
            var entry = new CompoundTag();
            entry.put("Item", key.toStack().save(lookup));
            entry.putLong("Count", count);
            list.add(entry);
        });
        tag.put(name, list);
    }
    private static void loadOutputs(CompoundTag tag, String name, Map<AEItemKey, Long> values, HolderLookup.Provider lookup) {
        values.clear();
        for (var value : tag.getList(name, Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag) value;
            var stack = ItemStack.parseOptional(lookup, entry.getCompound("Item"));
            long count = entry.getLong("Count");
            if (!stack.isEmpty() && count > 0) values.put(AEItemKey.of(stack), count);
        }
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, lookup);
        energy.load(tag.getDouble("StoredAE"));
        autoExport = tag.getBoolean("AutoExport"); direct = tag.getBoolean("Direct");
        outputSides = tag.getInt("OutputSides") & InfusionOutputSide.ALL_SIDES;
        passiveChoice = ItemStack.parseOptional(lookup, tag.getCompound("Choice"));
        pullOnSelection = !passiveChoice.isEmpty() && tag.getBoolean("PullOnSelection");
        nextEmptyPullAt = nextOutputAttemptAt = Long.MIN_VALUE;
        loadWork(tag.getCompound("Work"), lookup);
        loadOutputs(tag, "Pending", pending, lookup);
        compact = !hammer && tag.getBoolean("CompactDrops");
        loadOutputs(tag, "CompactionRemainders", compactionRemainders, lookup);
        if (!compact) {
            compactionRemainders.forEach((key, count) -> pending.merge(key, count, Long::sum));
            compactionRemainders.clear();
        }
        mainNode.loadFromNBT(tag);
    }
}