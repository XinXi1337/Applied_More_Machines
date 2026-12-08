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
import com.appliedmoremachines.automation.BulkItemExport;
import com.appliedmoremachines.dissolution.DissolutionCharging;
import com.appliedmoremachines.dissolution.DissolutionEnergyStorage;
import com.appliedmoremachines.factory.FactoryEnergy;
import com.appliedmoremachines.grower.TimeCrystalGrowerItems;
import com.appliedmoremachines.reconstructor.ReconstructorBatch;
import com.appliedmoremachines.reconstructor.ReconstructorRecipes;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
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

public final class ReconstructorBlockEntity extends BaseContainerBlockEntity
        implements IGridConnectedBlockEntity, IAEPowerStorage, WorldlyContainer, MachineTime.Target {
    private final MachineTime.State machineTime = new MachineTime.State();
    @Override public MachineTime.State machineTime() { return machineTime; }
    public static final String ID = "ae_atomic_reconstructor";
    public static final int INPUT = 0, OUTPUT = 1, UPGRADE = 2, SIZE = 6, BEAM_TICKS = 10;
    public static final int CAPACITY_AE = 1_000_000;
    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private final DissolutionEnergyStorage energy = new DissolutionEnergyStorage(this::setChanged, CAPACITY_AE);
    private final IEnergyStorage forgeEnergy = new InfusionForgeEnergyStorage(energy);
    private final IManagedGridNode mainNode = GridHelper.createManagedNode(this, BlockEntityNodeListener.INSTANCE)
            .setInWorldNode(true).setFlags(GridFlags.REQUIRE_CHANNEL).setTagName("MainNode")
            .setIdlePowerUsage(0).setExposedOnSides(EnumSet.allOf(Direction.class))
            .setVisualRepresentation(ModBlocks.AE_ATOMIC_RECONSTRUCTOR.get()).addService(IAEPowerStorage.class, this);
    private boolean autoExport, effectsDisabled;
    private int outputSides, progress;
    private ReconstructorBatch batch;
    private ItemStack displayed = ItemStack.EMPTY;
    private long beamUntil;
    private final ContainerData settings = new ContainerData() {
        @Override public int get(int index) {
            return switch (index) {
                case 0 -> autoExport ? 1 : 0;
                case 1 -> outputSides;
                case 2 -> progress;
                case 3 -> batch == null ? 0 : batch.duration();
                case 4 -> effectsDisabled ? 1 : 0;
                default -> 0;
            };
        }

        @Override public void set(int index, int value) {
            if (index == 0) autoExport = value != 0;
            else if (index == 1) outputSides = value & InfusionOutputSide.ALL_SIDES;
            else if (index == 4) {
                effectsDisabled = value != 0;
                if (effectsDisabled) beamUntil = 0;
                if (level != null && !level.isClientSide) updateDisplay(true);
            } else return;
            setChanged();
        }

        @Override public int getCount() { return ReconstructorMenu.DATA_COUNT; }
    };

    public ReconstructorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AE_ATOMIC_RECONSTRUCTOR.get(), pos, state);
    }

    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> value) { items = value; }
    @Override protected Component getDefaultName() { return Component.translatable("block.ae2mm." + ID); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) { return new ReconstructorMenu(id, inventory, this); }
    public ContainerData getSettings() { return settings; }
    public boolean effectsDisabled() { return effectsDisabled; }
    public long beamUntil() { return beamUntil; }
    public ItemStack displayedMaterial() { return displayed; }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == INPUT ? ReconstructorRecipes.find(level, stack) != null
                : slot >= UPGRADE && slot < SIZE && TimeCrystalGrowerItems.speedSteps(stack) > 0 && MachineUpgradeRules.allowed(this, stack);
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
        var front = getBlockState().getValue(ReconstructorBlock.FACING);
        for (var side : InfusionOutputSide.values()) {
            if (side.worldDirection(front) == direction) return (outputSides & side.mask()) != 0;
        }
        return false;
    }

    @Override public int[] getSlotsForFace(Direction direction) { return new int[]{INPUT, OUTPUT}; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction direction) {
        return slot == INPUT && stack.getCount() <= Math.min(getMaxStackSize(), stack.getMaxStackSize()) && canPlaceItem(slot, stack);
    }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction direction) {
        return slot == OUTPUT && outputAllowed(direction);
    }

    public IItemHandler getAutomationInventory(Direction side) {
        return new IItemHandler() {
            @Override public int getSlots() { return 2; }
            private void check(int slot) { if (slot < 0 || slot >= 2) throw new IndexOutOfBoundsException(slot); }
            @Override public ItemStack getStackInSlot(int slot) { check(slot); return getItem(slot).copy(); }
            @Override public int getSlotLimit(int slot) { check(slot); return getMaxStackSize(); }
            @Override public boolean isItemValid(int slot, ItemStack stack) { check(slot); return slot == INPUT && canPlaceItem(slot, stack); }

            @Override public ItemStack insertItem(int slot, ItemStack offered, boolean simulate) {
                if (!isItemValid(slot, offered)) return offered;
                var present = getItem(INPUT);
                if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, offered)) return offered;
                int room = Math.min(getSlotLimit(slot), offered.getMaxStackSize()) - present.getCount();
                int count = Math.max(0, Math.min(room, offered.getCount()));
                if (!simulate && count > 0) setItem(INPUT, offered.copyWithCount(present.getCount() + count));
                return offered.copyWithCount(offered.getCount() - count);
            }

            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                check(slot);
                if (slot != OUTPUT || amount <= 0 || !outputAllowed(side)) return ItemStack.EMPTY;
                var present = getItem(OUTPUT);
                int count = Math.min(Math.min(amount, present.getMaxStackSize()), present.getCount());
                return simulate ? present.copyWithCount(count) : removeItem(OUTPUT, count);
            }
        };
    }

    private void pushAdjacent() {
        if (!autoExport || outputSides == 0) return;
        var front = getBlockState().getValue(ReconstructorBlock.FACING);
        for (var side : InfusionOutputSide.values()) {
            if (getItem(OUTPUT).isEmpty()) return;
            if ((outputSides & side.mask()) == 0) continue;
            var direction = side.worldDirection(front);
            var pos = worldPosition.relative(direction);
            if (!level.hasChunkAt(pos)) continue;
            var target = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, direction.getOpposite());
            if (target == null) continue;
            var present = getItem(OUTPUT);
            var rejected = BulkItemExport.insert(target, present);
            int accepted = present.getCount() - rejected.getCount();
            if (accepted > 0) removeItem(OUTPUT, accepted);
        }
    }

    public void serverTick() {
        if (!MachineTime.enter(this)) return;
        if (level == null || level.isClientSide || isRemoved()) return;
        boolean active = mainNode.isActive();
        if (active && getAECurrentPower() < CAPACITY_AE) mainNode.ifPresent(grid ->
                DissolutionCharging.charge(energy, FactoryEnergy.source(grid, IActionSource.ofMachine(this))));
        if (level.getGameTime() % 4 == 0) pushAdjacent();
        boolean completed = processTick(active);
        if (completed && !effectsDisabled) {
            beamUntil = level.getGameTime() + BEAM_TICKS;
            updateDisplay(true);
            ReconstructorRecipes.playLaser(level, worldPosition);
        } else updateDisplay(false);
    }

    boolean processTick(boolean active) {
        if (!active) return false;
        var input = getItem(INPUT);
        var match = ReconstructorRecipes.find(level, input);
        if (batch != null && !batch.matches(input, match)) {
            batch = null;
            progress = 0;
            setChanged();
        }
        if (match == null) return false;
        var output = getItem(OUTPUT);
        if (batch == null) {
            int speedSteps = 0;
            for (int slot = UPGRADE; slot < SIZE; slot++) speedSteps += TimeCrystalGrowerItems.speedSteps(getItem(slot));
            int duration = ReconstructorBatch.duration(speedSteps);
            int limit = MachineTime.parallel(match.id(), ReconstructorBatch.MAX_PARALLEL, duration);
            int count = ReconstructorBatch.fit(input, output, match, getAECurrentPower(), limit);
            if (count <= 0) return false;
            batch = new ReconstructorBatch(match.id(), input.copyWithCount(1), match.output().copy(),
                    match.energyFe(), count, duration);
        }
        int produced = batch.count() * batch.output().getCount();
        double cost = batch.count() * match.energyAe();
        if (getAECurrentPower() < cost || ReconstructorBatch.outputRoom(output, batch.output()) < produced) return false;
        progress = MachineTime.advance(batch.recipe(), progress, batch.duration());
        if (progress < batch.duration()) {
            setChanged();
            return false;
        }
        if (cost > 0) extractAEPower(cost, Actionable.MODULATE, PowerMultiplier.ONE);
        removeItem(INPUT, batch.count());
        setItem(OUTPUT, batch.output().copyWithCount(output.getCount() + produced));
        MachineTime.completed(batch.count());
        batch = null;
        progress = 0;
        setChanged();
        return true;
    }

    private void updateDisplay(boolean force) {
        if (beamUntil != 0 && beamUntil <= level.getGameTime()) beamUntil = 0;
        var material = effectsDisabled || beamUntil != 0 ? ItemStack.EMPTY : getItem(INPUT);
        if (!force && ItemStack.isSameItemSameComponents(displayed, material)) return;
        displayed = material.isEmpty() ? ItemStack.EMPTY : material.copyWithCount(1);
        var state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        if (!displayed.isEmpty()) tag.put("Display", displayed.save(lookup));
        tag.putLong("BeamUntil", beamUntil);
        tag.putBoolean("EffectsDisabled", effectsDisabled);
        return tag;
    }

    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider lookup) {
        displayed = ItemStack.parseOptional(lookup, tag.getCompound("Display"));
        beamUntil = tag.getLong("BeamUntil");
        effectsDisabled = tag.getBoolean("EffectsDisabled");
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider lookup) {
        handleUpdateTag(packet.getTag(), lookup);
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
        tag.putBoolean("EffectsDisabled", effectsDisabled);
        if (batch != null) {
            var work = new CompoundTag();
            work.putString("Recipe", batch.recipe().toString());
            work.put("Input", batch.input().save(lookup));
            work.put("Output", batch.output().save(lookup));
            work.putInt("EnergyFE", batch.energyFe());
            work.putInt("Count", batch.count());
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
        effectsDisabled = tag.getBoolean("EffectsDisabled");
        beamUntil = 0;
        displayed = ItemStack.EMPTY;
        batch = null;
        progress = 0;
        var work = tag.getCompound("Batch");
        var recipe = ResourceLocation.tryParse(work.getString("Recipe"));
        var input = ItemStack.parseOptional(lookup, work.getCompound("Input"));
        var output = ItemStack.parseOptional(lookup, work.getCompound("Output"));
        int count = work.getInt("Count"), duration = work.getInt("Duration"), fee = work.getInt("EnergyFE");
        if (recipe != null && !input.isEmpty() && !output.isEmpty() && count > 0 && count <= ReconstructorBatch.MAX_PARALLEL
                && duration >= 4 && duration <= ReconstructorBatch.BASE_TICKS && fee >= 0) {
            batch = new ReconstructorBatch(recipe, input.copyWithCount(1), output, fee, count, duration);
            progress = Math.clamp(work.getInt("Progress"), 0, duration - 1);
        }
        mainNode.loadFromNBT(tag);
    }
}
