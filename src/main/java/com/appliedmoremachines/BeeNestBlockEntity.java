package com.appliedmoremachines;

import com.appliedmoremachines.production.MachineUpgradeRules;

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
import com.appliedmoremachines.automation.BulkItemExport;
import com.appliedmoremachines.beenest.BeeNestRecipes;
import com.appliedmoremachines.dissolution.DissolutionCharging;
import com.appliedmoremachines.dissolution.DissolutionEnergyStorage;
import com.appliedmoremachines.factory.FactoryEnergy;
import com.appliedmoremachines.grower.TimeCrystalGrowerItems;
import com.appliedmoremachines.processing.MachineTime;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;

public final class BeeNestBlockEntity extends BaseContainerBlockEntity
        implements IGridConnectedBlockEntity, IAEPowerStorage, WorldlyContainer, MachineTime.Target {
    public static final String ID = "ae_bee_nest";
    public static final int INPUT_COUNT = 3, OUTPUT = INPUT_COUNT, UPGRADE = OUTPUT + 1, SIZE = UPGRADE + 4;
    public static final int CAPACITY_AE = 256_000;
    private final MachineTime.State machineTime = new MachineTime.State();
    private final DissolutionEnergyStorage energy = new DissolutionEnergyStorage(this::setChanged, CAPACITY_AE);
    private final IEnergyStorage forgeEnergy = new InfusionForgeEnergyStorage(energy);
    private final IManagedGridNode mainNode = GridHelper.createManagedNode(this, BlockEntityNodeListener.INSTANCE)
            .setInWorldNode(true).setFlags(GridFlags.REQUIRE_CHANNEL).setTagName("MainNode")
            .setIdlePowerUsage(0).setExposedOnSides(EnumSet.allOf(Direction.class))
            .setVisualRepresentation(ModBlocks.AE_BEE_NEST.get()).addService(IAEPowerStorage.class, this);
    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private boolean autoExport;
    private int outputSides, progress;
    private Batch batch;

    private record Batch(ResourceLocation recipe, List<ItemStack> inputs, ItemStack output, double fee, int copies, int duration) {
        boolean matches(BeeNestRecipes.Entry entry, BeeNestBlockEntity host) {
            if (entry == null || !recipe.equals(entry.id()) || fee != entry.fee() || !ItemStack.matches(output, entry.output())
                    || !entry.matches(host::getItem)) return false;
            for (int slot = 0; slot < INPUT_COUNT; slot++) {
                var present = host.getItem(slot);
                var expected = inputs.get(slot);
                if (!ItemStack.isSameItemSameComponents(expected, present) || expected.getCount() != entry.amounts().get(slot)
                        || present.getCount() < expected.getCount() * copies) return false;
            }
            return true;
        }
    }

    private final ContainerData settings = new ContainerData() {
        @Override public int get(int index) {
            return switch (index) {
                case 0 -> autoExport ? 1 : 0;
                case 1 -> outputSides;
                case 2 -> progress;
                case 3 -> batch == null ? 0 : batch.duration();
                default -> 0;
            };
        }
        @Override public void set(int index, int value) {
            if (index == 0) autoExport = value != 0;
            else if (index == 1) outputSides = value & InfusionOutputSide.ALL_SIDES;
            else return;
            setChanged();
        }
        @Override public int getCount() { return BeeNestMenu.DATA_COUNT; }
    };

    public BeeNestBlockEntity(BlockPos pos, BlockState state) { super(ModBlockEntities.AE_BEE_NEST.get(), pos, state); }
    @Override public MachineTime.State machineTime() { return machineTime; }
    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> value) { items = value; }
    @Override protected Component getDefaultName() { return Component.translatable("block.ae2mm." + ID); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) { return new BeeNestMenu(id, inventory, this); }
    public ContainerData getSettings() { return settings; }

    public static boolean acceptsInput(Level level, int slot, ItemStack stack) {
        return slot >= 0 && slot < INPUT_COUNT && !stack.isEmpty()
                && BeeNestRecipes.all(level).stream().anyMatch(entry -> entry.accepts(slot, stack));
    }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot >= UPGRADE && slot < SIZE ? TimeCrystalGrowerItems.speedSteps(stack) > 0 && MachineUpgradeRules.allowed(this, stack) : acceptsInput(level, slot, stack);
    }

    public int installCards(ItemStack stack) {
        if (!MachineUpgradeRules.allowed(this, stack)) return 0;
        if (TimeCrystalGrowerItems.speedSteps(stack) == 0) return 0;
        int moved = 0;
        for (int slot = UPGRADE; slot < SIZE && moved < stack.getCount(); slot++) {
            if (getItem(slot).isEmpty()) {
                setItem(slot, stack.copyWithCount(1));
                moved++;
            }
        }
        return moved;
    }

    private boolean outputAllowed(Direction direction) {
        if (direction == null) return false;
        var front = getBlockState().getValue(BeeNestBlock.FACING);
        for (var side : InfusionOutputSide.values()) {
            if (side.worldDirection(front) == direction) return (outputSides & side.mask()) != 0;
        }
        return false;
    }

    @Override public int[] getSlotsForFace(Direction direction) { return new int[]{0, 1, 2, OUTPUT}; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction direction) {
        return slot >= 0 && slot < INPUT_COUNT && stack.getCount() <= stack.getMaxStackSize() && canPlaceItem(slot, stack);
    }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction direction) {
        return slot == OUTPUT && outputAllowed(direction);
    }

    public IItemHandler getAutomationInventory(Direction side) {
        return new IItemHandler() {
            @Override public int getSlots() { return UPGRADE; }
            private void check(int slot) { java.util.Objects.checkIndex(slot, UPGRADE); }
            @Override public ItemStack getStackInSlot(int slot) { check(slot); return getItem(slot).copy(); }
            @Override public int getSlotLimit(int slot) { check(slot); return getMaxStackSize(); }
            @Override public boolean isItemValid(int slot, ItemStack stack) { check(slot); return slot < INPUT_COUNT && canPlaceItem(slot, stack); }
            @Override public ItemStack insertItem(int slot, ItemStack offered, boolean simulate) {
                if (!isItemValid(slot, offered)) return offered;
                var present = getItem(slot);
                if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, offered)) return offered;
                int count = Math.min(offered.getCount(), Math.min(getSlotLimit(slot), offered.getMaxStackSize()) - present.getCount());
                if (count <= 0) return offered;
                if (!simulate) setItem(slot, offered.copyWithCount(present.getCount() + count));
                return offered.copyWithCount(offered.getCount() - count);
            }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                check(slot);
                if (slot != OUTPUT || amount <= 0 || !outputAllowed(side)) return ItemStack.EMPTY;
                var present = getItem(OUTPUT);
                int count = Math.min(amount, Math.min(present.getCount(), present.getMaxStackSize()));
                return simulate ? present.copyWithCount(count) : removeItem(OUTPUT, count);
            }
        };
    }

    private void pushAdjacent() {
        if (!autoExport || outputSides == 0 || getItem(OUTPUT).isEmpty()) return;
        var front = getBlockState().getValue(BeeNestBlock.FACING);
        for (var side : InfusionOutputSide.values()) {
            var present = getItem(OUTPUT);
            if (present.isEmpty()) return;
            if ((outputSides & side.mask()) == 0) continue;
            var direction = side.worldDirection(front);
            var pos = worldPosition.relative(direction);
            if (!level.hasChunkAt(pos)) continue;
            var target = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, direction.getOpposite());
            if (target == null) continue;
            int accepted = present.getCount() - BulkItemExport.insert(target, present).getCount();
            if (accepted > 0) removeItem(OUTPUT, accepted);
        }
    }

    public void serverTick() {
        if (!MachineTime.enter(this) || level == null || level.isClientSide || isRemoved()) return;
        boolean active = mainNode.isActive();
        if (active && getAECurrentPower() < CAPACITY_AE) mainNode.ifPresent(grid ->
                DissolutionCharging.charge(energy, FactoryEnergy.source(grid, IActionSource.ofMachine(this))));
        boolean completed = processTick(active);
        if (completed || level.getGameTime() % 4 == 0) pushAdjacent();
    }

    static int duration(int speed, int overclock) {
        return Math.max(1, (BeeNestRecipes.BASE_TICKS * (100 - 10 * speed - 25 * overclock) + 99) / 100);
    }

    private int duration() {
        int speed = 0, overclock = 0;
        for (int slot = UPGRADE; slot < SIZE; slot++) {
            int card = TimeCrystalGrowerItems.speedSteps(getItem(slot));
            if (card == 1) speed++;
            else if (card == 2) overclock++;
        }
        return duration(speed, overclock);
    }

    private BeeNestRecipes.Entry match(List<BeeNestRecipes.Entry> entries) {
        for (var entry : entries) if (entry.matches(this::getItem)) return entry;
        return null;
    }

    boolean processTick(boolean active) {
        if (!active) return false;
        for (int slot = 0; slot < INPUT_COUNT; slot++) if (getItem(slot).isEmpty()) {
            resetBatch();
            return false;
        }
        return processTick(BeeNestRecipes.all(level));
    }

    boolean processTick(List<BeeNestRecipes.Entry> entries) {
        var entry = match(entries);
        if (batch != null && !batch.matches(entry, this)) resetBatch();
        if (entry == null) return false;
        var result = entry.output();
        var present = getItem(OUTPUT);
        int room = present.isEmpty() || ItemStack.isSameItemSameComponents(result, present)
                ? Math.max(0, Math.min(getMaxStackSize(), result.getMaxStackSize()) - present.getCount()) : 0;
        double available = getAECurrentPower();
        if (batch == null) {
            int duration = duration();
            int count = MachineTime.parallel(entry.id(), 1, duration);
            count = Math.min(count, room / result.getCount());
            if (entry.fee() > 0) count = Math.min(count, (int) Math.floor(available / entry.fee()));
            for (int slot = 0; slot < INPUT_COUNT; slot++) count = Math.min(count, getItem(slot).getCount() / entry.amounts().get(slot));
            if (count < 1) return false;
            var inputs = new java.util.ArrayList<ItemStack>(INPUT_COUNT);
            for (int slot = 0; slot < INPUT_COUNT; slot++) inputs.add(getItem(slot).copyWithCount(entry.amounts().get(slot)));
            batch = new Batch(entry.id(), List.copyOf(inputs), result, entry.fee(), count, duration);
        }
        int count = batch.copies();
        int produced = count * result.getCount();
        double cost = count * entry.fee();
        if (room < produced || available < cost) return false;
        progress = MachineTime.advance(batch.recipe(), progress, batch.duration());
        if (progress < batch.duration()) {
            setChanged();
            return false;
        }
        if (cost > 0) extractAEPower(cost, Actionable.MODULATE, PowerMultiplier.ONE);
        for (int slot = 0; slot < INPUT_COUNT; slot++) removeItem(slot, count * entry.amounts().get(slot));
        setItem(OUTPUT, result.copyWithCount(present.getCount() + produced));
        MachineTime.completed(count);
        resetBatch();
        return true;
    }

    private void resetBatch() {
        if (batch == null) return;
        batch = null;
        progress = 0;
        setChanged();
    }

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
    @Override public double getAEMaxPower() { return CAPACITY_AE; }
    @Override public boolean isAEPublicPowerStorage() { return false; }
    @Override public AccessRestriction getPowerFlow() { return energy.getPowerFlow(); }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        ContainerHelper.saveAllItems(tag, items, lookup);
        tag.putDouble("StoredAE", getAECurrentPower());
        tag.putBoolean("AutoExport", autoExport);
        tag.putInt("OutputSides", outputSides);
        if (batch != null) {
            var work = new CompoundTag();
            work.putString("Recipe", batch.recipe().toString());
            for (int slot = 0; slot < INPUT_COUNT; slot++) work.put("Input" + slot, batch.inputs().get(slot).save(lookup));
            work.put("Output", batch.output().save(lookup));
            work.putDouble("Fee", batch.fee());
            work.putInt("Copies", batch.copies());
            work.putInt("Duration", batch.duration());
            work.putInt("Progress", progress);
            tag.put("Batch", work);
        }
        mainNode.saveToNBT(tag);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, lookup);
        energy.load(tag.getDouble("StoredAE"));
        autoExport = tag.getBoolean("AutoExport");
        outputSides = tag.getInt("OutputSides") & InfusionOutputSide.ALL_SIDES;
        batch = null;
        progress = 0;
        var work = tag.getCompound("Batch");
        var recipe = ResourceLocation.tryParse(work.getString("Recipe"));
        var inputs = new java.util.ArrayList<ItemStack>(INPUT_COUNT);
        for (int slot = 0; slot < INPUT_COUNT; slot++) inputs.add(ItemStack.parseOptional(lookup, work.getCompound("Input" + slot)));
        var output = ItemStack.parseOptional(lookup, work.getCompound("Output"));
        int copies = work.getInt("Copies"), duration = work.getInt("Duration");
        double fee = work.getDouble("Fee");
        if (recipe != null && !output.isEmpty() && inputs.stream().noneMatch(ItemStack::isEmpty) && copies > 0 && copies <= 256
                && duration >= 1 && duration <= BeeNestRecipes.BASE_TICKS && Double.isFinite(fee) && fee >= 0 && fee <= CAPACITY_AE) {
            batch = new Batch(recipe, List.copyOf(inputs), output, fee, copies, duration);
            progress = Math.clamp(work.getInt("Progress"), 0, duration - 1);
        }
        mainNode.loadFromNBT(tag);
    }
}
