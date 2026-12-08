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
import com.appliedmoremachines.genebank.GeneBankTraits;
import com.appliedmoremachines.genebank.GeneBankData;
import com.appliedmoremachines.genebank.ProductiveGeneBank;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import com.appliedmoremachines.dissolution.DissolutionCharging;
import com.appliedmoremachines.dissolution.DissolutionEnergyStorage;
import com.appliedmoremachines.factory.FactoryEnergy;
import com.appliedmoremachines.grower.TimeCrystalGrowerItems;
import com.appliedmoremachines.processing.MachineTime;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;

public final class BeeGeneBankBlockEntity extends BaseContainerBlockEntity
        implements IGridConnectedBlockEntity, IAEPowerStorage, WorldlyContainer, MachineTime.Target {
    public static final String ID = "ae_bee_gene_bank";
    public static final int SAMPLE = 0, SUBJECT = 1, INPUT_COUNT = 2, OUTPUT = INPUT_COUNT, UPGRADE = OUTPUT + 1, SIZE = UPGRADE + 4;
    public static final int CAPACITY_AE = 8_000_000;
    private final MachineTime.State machineTime = new MachineTime.State();
    private final DissolutionEnergyStorage energy = new DissolutionEnergyStorage(this::setChanged, CAPACITY_AE);
    private final IEnergyStorage forgeEnergy = new InfusionForgeEnergyStorage(energy);
    private final IManagedGridNode mainNode = GridHelper.createManagedNode(this, BlockEntityNodeListener.INSTANCE)
            .setInWorldNode(true).setFlags(GridFlags.REQUIRE_CHANNEL).setTagName("MainNode")
            .setIdlePowerUsage(0).setExposedOnSides(EnumSet.allOf(Direction.class))
            .setVisualRepresentation(ModBlocks.AE_BEE_GENE_BANK.get()).addService(IAEPowerStorage.class, this);
    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);

    public static final int EXTRACT = 1, MODIFY = 2;
    public static final int PRESS_HALF_TICKS = 8, PRESS_TICKS = 2 * PRESS_HALF_TICKS;
    private static final int[] TICKS = {0,80,160}, FEES = {0,1_000,1_000_000};
    private final long[] points = new long[GeneBankTraits.COUNT];
    private java.util.UUID pointOwner;
    private final int[] targets = new int[GeneBankTraits.COUNT];
    private boolean autoExport, effectsDisabled;
    private int outputSides, progress, visualPhase;
    private boolean visualSample;
    private long pressStart = Long.MIN_VALUE;
    private Batch batch;
    private record Batch(int type, ItemStack input, ItemStack output, int[] profile, int copies, int duration) {}

    private final ContainerData settings = new ContainerData() {
        @Override public int get(int index) {
            if (index >= BeeGeneBankMenu.POINTS) {
                int word = index - BeeGeneBankMenu.POINTS;
                return (int) (pointBalance(word / 4) >>> (16 * (word % 4))) & 0xffff;
            }
            if (index >= BeeGeneBankMenu.TARGETS) return targets[index - BeeGeneBankMenu.TARGETS];
            return switch (index) {
                case 0 -> autoExport ? 1 : 0;
                case 1 -> outputSides;
                case 2 -> progress;
                case 3 -> batch == null ? 0 : batch.duration();
                case 4 -> effectsDisabled ? 1 : 0;
                case 5 -> canPlaceItem(SUBJECT, getItem(SUBJECT)) && pointLimit(targets) == 0 ? 1 : 0;
                default -> 0;
            };
        }
        @Override public void set(int index, int value) {
            if (index == 0) autoExport = value != 0;
            else if (index == 1) outputSides = value & InfusionOutputSide.ALL_SIDES;
            else if (index == 4) {
                effectsDisabled = value != 0;
                if (effectsDisabled) pressStart = Long.MIN_VALUE;
                updateVisual(false, false);
            } else return;
            setChanged();
        }
        @Override public int getCount() { return BeeGeneBankMenu.DATA_COUNT; }
    };

    public BeeGeneBankBlockEntity(BlockPos pos, BlockState state) { super(ModBlockEntities.AE_BEE_GENE_BANK.get(), pos, state); }
    @Override public MachineTime.State machineTime() { return machineTime; }
    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> value) { items = value; }
    @Override protected Component getDefaultName() { return Component.translatable("block.ae2mm." + ID); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) { return new BeeGeneBankMenu(id, inventory, this); }
    public ContainerData getSettings() { return settings; }


    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (slot) {
            case SAMPLE -> ProductiveGeneBank.extractionInput(stack);
            case SUBJECT -> ProductiveGeneBank.modificationInput(stack);
            default -> slot >= UPGRADE && slot < SIZE && TimeCrystalGrowerItems.speedSteps(stack) > 0 && MachineUpgradeRules.allowed(this, stack);
        };
    }
    public boolean changeTarget(int index, int step) {
        var trait = GeneBankTraits.at(index);
        int result = trait.clamp(targets[index] + step);
        if (result == targets[index]) return false;
        targets[index] = result;
        setChanged();
        return true;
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
        var front = getBlockState().getValue(BeeGeneBankBlock.FACING);
        for (var side : InfusionOutputSide.values()) {
            if (side.worldDirection(front) == direction) return (outputSides & side.mask()) != 0;
        }
        return false;
    }

    @Override public int[] getSlotsForFace(Direction direction) { return new int[]{SAMPLE, SUBJECT, OUTPUT}; }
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
        var front = getBlockState().getValue(BeeGeneBankBlock.FACING);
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


    static int duration(int base, int speedSteps) { return Math.max(1, (base * (10 - speedSteps) + 9) / 10); }
    private int duration(int type) {
        int steps = 0;
        for (int slot = UPGRADE; slot < SIZE; slot++) steps += TimeCrystalGrowerItems.speedSteps(getItem(slot));
        return duration(TICKS[type], steps);
    }
    private int pointLimit(int[] profile) {
        long limit = Integer.MAX_VALUE;
        for (int i = 0; i < points.length; i++) limit = Math.min(limit, pointBalance(i) / GeneBankTraits.at(i).cost(profile[i]));
        return (int) limit;
    }
    private static int slot(int type) { return type == EXTRACT ? SAMPLE : SUBJECT; }
    private int outputRoom(ItemStack output) {
        var present = getItem(OUTPUT);
        return present.isEmpty() || ItemStack.isSameItemSameComponents(output, present)
                ? Math.max(0, Math.min(getMaxStackSize(), output.getMaxStackSize()) - present.getCount()) : 0;
    }
    private boolean canExtract() {
        return getAECurrentPower() >= FEES[EXTRACT] && ProductiveGeneBank.extractionInput(getItem(SAMPLE));
    }
    private Batch plan() {
        var subject = getItem(SUBJECT);
        if (getAECurrentPower() >= FEES[MODIFY] && !subject.isEmpty() && pointLimit(targets) > 0) {
            var desired = targets.clone();
            var result = ProductiveGeneBank.modify(subject, desired, level.registryAccess());
            if (!result.isEmpty()) {
                int limit = Math.min(subject.getCount(), Math.min(outputRoom(result), pointLimit(desired)));
                limit = Math.min(limit, (int) (getAECurrentPower() / FEES[MODIFY]));
                if (limit > 0) {
                    int duration = duration(MODIFY);
                    int count = Math.min(limit, MachineTime.parallel(MODIFY, 1, duration));
                    return new Batch(MODIFY, subject.copyWithCount(1), result, desired, count, duration);
                }
            }
        }
        var sample = getItem(SAMPLE);
        if (canExtract()) {
            int duration = duration(EXTRACT);
            int limit = Math.min(sample.getCount(), (int) (getAECurrentPower() / FEES[EXTRACT]));
            int count = Math.min(limit, MachineTime.parallel(EXTRACT, 1, duration));
            return new Batch(EXTRACT, sample.copyWithCount(1), ItemStack.EMPTY, new int[0], count, duration);
        }
        return null;
    }

    private GeneBankData pointAccount() {
        if (!(level instanceof ServerLevel server) || server.getServer() == null) return null;
        if (pointOwner == null && mainNode.getNode() != null) {
            pointOwner = mainNode.getNode().getOwningPlayerProfileId();
            if (pointOwner != null) setChanged();
        }
        if (pointOwner == null) return null;
        var data = GeneBankData.get(server, pointOwner);
        boolean moved = false;
        for (int i = 0; i < points.length; i++) if (points[i] > 0) {
            data.add(i, points[i]);
            points[i] = 0;
            moved = true;
        }
        if (moved) setChanged();
        return data;
    }

    private long pointBalance(int index) {
        var data = pointAccount();
        return data == null ? points[index] : data.points(index);
    }
    boolean processTick(boolean active) {
        long previousPress = pressStart;
        advancePressEffects();
        int completed = active ? processActive() : 0;
        boolean sample = active && !effectsDisabled && (batch == null ? completed == EXTRACT && canExtract()
                : batch.type() == EXTRACT && getAECurrentPower() >= (long) FEES[EXTRACT] * batch.copies());
        updateVisual(sample, pressStart != previousPress);
        return completed != 0;
    }
    private int processActive() {
        if (batch != null) {
            int slot = slot(batch.type());
            var input = getItem(slot);
            if (input.getCount() < batch.copies() || !ItemStack.isSameItemSameComponents(input, batch.input())
                    || !canPlaceItem(slot, input)) resetBatch();
        }
        if (batch == null) batch = plan();
        if (batch == null) return 0;
        int type = batch.type(), copies = batch.copies();
        long fee = (long) copies * FEES[type];
        if (getAECurrentPower() < fee || type == MODIFY && (pointLimit(batch.profile()) < copies || outputRoom(batch.output()) < copies)) return 0;
        progress = MachineTime.advance(type, progress, batch.duration());
        if (progress < batch.duration()) { setChanged(); return 0; }
        long[] gains = type == EXTRACT ? ProductiveGeneBank.extract(batch.input(), copies, level.registryAccess()) : null;
        var account = pointAccount();
        extractAEPower(fee, Actionable.MODULATE, PowerMultiplier.ONE);
        removeItem(slot(type), copies);
        if (type == EXTRACT) {
            for (int i = 0; i < points.length; i++) {
                if (account != null) account.add(i, gains[i]);
                else points[i] += Math.min(gains[i], Long.MAX_VALUE - points[i]);
            }
            if (!effectsDisabled && level instanceof ServerLevel world && pressStart == Long.MIN_VALUE)
                pressStart = world.getGameTime();
        } else {
            for (int i = 0; i < points.length; i++) {
                long cost = (long) GeneBankTraits.at(i).cost(batch.profile()[i]) * copies;
                if (account != null) account.spend(i, cost);
                else points[i] -= cost;
            }
            setItem(OUTPUT, batch.output().copyWithCount(getItem(OUTPUT).getCount() + copies));
        }
        MachineTime.completed(copies);
        resetBatch();
        return type;
    }
    private void resetBatch() { batch = null; progress = 0; setChanged(); }
    private void advancePressEffects() {
        if (!(level instanceof ServerLevel world)) return;
        long now = world.getGameTime();
        if (pressStart != Long.MIN_VALUE) {
            long elapsed = now - pressStart;
            if (elapsed == PRESS_HALF_TICKS)
                world.playSound(null, worldPosition, SoundEvents.BEE_DEATH, SoundSource.BLOCKS, .65F, 1F);
            if (elapsed >= PRESS_TICKS) {
                pressStart = Long.MIN_VALUE;
                world.sendParticles(ParticleTypes.POOF, worldPosition.getX()+.5, worldPosition.getY()+.5,
                        worldPosition.getZ()+.5, 1, .02, .02, .02, 0);
            }
        }
    }
    private void updateVisual(boolean sample, boolean pressChanged) {
        if (!(level instanceof ServerLevel world)) return;
        int phase = effectsDisabled ? 0 : pressStart != Long.MIN_VALUE ? 2 : sample ? 1 : 0;
        if (phase == visualPhase && sample == visualSample && !pressChanged) return;
        visualPhase = phase;
        visualSample = sample;
        var state = getBlockState();
        world.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }
    public int visualPhase() { return visualPhase; }
    public boolean visualSample() { return visualSample; }
    public long pressStart() { return pressStart; }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        tag.putInt("Phase", visualPhase);
        tag.putBoolean("Sample", visualSample);
        tag.putLong("PressStart", pressStart);
        return tag;
    }
    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider lookup) {
        visualPhase = tag.getInt("Phase");
        visualSample = tag.getBoolean("Sample");
        pressStart = tag.contains("PressStart") ? tag.getLong("PressStart") : Long.MIN_VALUE;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider lookup) {
        handleUpdateTag(packet.getTag(), lookup);
    }

    @Override public IManagedGridNode getMainNode() { return mainNode; }
    @Override public void saveChanges() { setChanged(); }
    public void setOwner(Player player) {
        mainNode.setOwningPlayer(player);
        pointOwner = player.getUUID();
        setChanged();
    }

    public void preservePoints() { pointAccount(); }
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
        tag.putIntArray("Targets", targets);
        tag.putLongArray("Points", points);
        if (pointOwner != null) tag.putUUID("PointOwner", pointOwner);
        if (batch != null) {
            var work = new CompoundTag();
            work.putInt("Type", batch.type());
            work.put("Input", batch.input().save(lookup));
            if (!batch.output().isEmpty()) work.put("Output", batch.output().save(lookup));
            work.putIntArray("Profile", batch.profile());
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
        effectsDisabled = tag.getBoolean("EffectsDisabled");
        var savedTargets = tag.getIntArray("Targets");
        var savedPoints = tag.getLongArray("Points");
        pointOwner = tag.hasUUID("PointOwner") ? tag.getUUID("PointOwner") : null;
        for (int i = 0; i < points.length; i++) {
            targets[i] = i < savedTargets.length ? GeneBankTraits.at(i).clamp(savedTargets[i]) : 0;
            points[i] = i < savedPoints.length ? Math.max(0, savedPoints[i]) : 0;
        }
        batch = null;
        progress = visualPhase = 0;
        visualSample = false;
        pressStart = Long.MIN_VALUE;
        var work = tag.getCompound("Batch");
        int type = work.getInt("Type"), count = work.getInt("Copies"), duration = work.getInt("Duration");
        var input = ItemStack.parseOptional(lookup, work.getCompound("Input"));
        var output = ItemStack.parseOptional(lookup, work.getCompound("Output"));
        var profile = work.getIntArray("Profile");
        if ((type == EXTRACT || type == MODIFY) && !input.isEmpty() && count > 0 && count <= 256
                && duration > 0 && duration <= TICKS[type] && (type == EXTRACT && output.isEmpty()
                || type == MODIFY && output.getCount() == 1 && profile.length == points.length)) {
            for (int i = 0; i < profile.length && i < points.length; i++) profile[i] = GeneBankTraits.at(i).clamp(profile[i]);
            batch = new Batch(type, input.copyWithCount(1), output, profile, count, duration);
            progress = Math.clamp(work.getInt("Progress"), 0, duration - 1);
        }
        mainNode.loadFromNBT(tag);
    }
}
