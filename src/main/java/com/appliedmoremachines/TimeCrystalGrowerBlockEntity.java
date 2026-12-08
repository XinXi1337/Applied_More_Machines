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
import com.appliedmoremachines.grower.TimeCrystalGrowerItems;
import java.util.EnumSet;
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

import static com.appliedmoremachines.grower.TimeCrystalGrowerItems.*;

public final class TimeCrystalGrowerBlockEntity extends BaseContainerBlockEntity
        implements IGridConnectedBlockEntity, IAEPowerStorage, WorldlyContainer, MachineTime.Target {
    private final MachineTime.State machineTime = new MachineTime.State();
    @Override public MachineTime.State machineTime() { return machineTime; }
    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private ItemStack work = ItemStack.EMPTY;
    private int ticks, duration, outputSides;
    private boolean autoExport;
    private final DissolutionEnergyStorage energy = new DissolutionEnergyStorage(this::setChanged);
    private final IEnergyStorage forgeEnergy = new InfusionForgeEnergyStorage(energy);
    private final IManagedGridNode mainNode = GridHelper.createManagedNode(this, BlockEntityNodeListener.INSTANCE)
            .setInWorldNode(true).setFlags(GridFlags.REQUIRE_CHANNEL).setTagName("MainNode")
            .setIdlePowerUsage(0).setExposedOnSides(EnumSet.allOf(Direction.class))
            .setVisualRepresentation(ModBlocks.AE_TIME_CRYSTAL_GROWER.get()).addService(IAEPowerStorage.class, this);
    private final ContainerData settings = new ContainerData() {
        @Override public int get(int index) {
            return switch (index) {
                case 0 -> autoExport ? 1 : 0;
                case 1 -> outputSides;
                case 2 -> ticks;
                case 3 -> duration;
                case 4 -> Math.max(0, TimeCrystalGrowerItems.stage(work));
                default -> 0;
            };
        }

        @Override public void set(int index, int value) {
            if (index == 0) autoExport = value != 0;
            else if (index == 1) outputSides = value & InfusionOutputSide.ALL_SIDES;
            else return;
            setChanged();
        }

        @Override public int getCount() { return TimeCrystalGrowerMenu.DATA_COUNT; }
    };

    public TimeCrystalGrowerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AE_TIME_CRYSTAL_GROWER.get(), pos, state);
    }

    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> value) { items = value; }
    @Override protected Component getDefaultName() { return Component.translatable("block.ae2mm." + ID); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) { return new TimeCrystalGrowerMenu(id, inventory, this); }
    public ContainerData getSettings() { return settings; }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == INPUT ? isMaterial(stack) : slot >= UPGRADE && slot < SIZE && speedSteps(stack) != 0 && MachineUpgradeRules.allowed(this, stack);
    }

    @Override public boolean canTakeItem(Container target, int slot, ItemStack stack) { return slot == OUTPUT; }

    public ItemStack takeWork() {
        var remaining = work;
        work = ItemStack.EMPTY;
        duration = ticks = 0;
        setChanged();
        return remaining;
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
        var front = getBlockState().getValue(TimeCrystalGrowerBlock.FACING);
        for (var side : InfusionOutputSide.values()) {
            if (side.worldDirection(front) == direction) return (outputSides & side.mask()) != 0;
        }
        return false;
    }

    @Override public int[] getSlotsForFace(Direction side) { return new int[]{INPUT, OUTPUT}; }

    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        return slot == INPUT && isMaterial(stack) && stack.getCount() <= stack.getMaxStackSize();
    }

    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return slot == OUTPUT && outputAllowed(side);
    }

    public IItemHandler getAutomationInventory(Direction side) {
        return new IItemHandler() {
            @Override public int getSlots() { return 2; }

            private void check(int slot) {
                if (slot < 0 || slot >= getSlots()) throw new IndexOutOfBoundsException(slot);
            }

            @Override public ItemStack getStackInSlot(int slot) { check(slot); return getItem(slot).copy(); }
            @Override public int getSlotLimit(int slot) { check(slot); return getMaxStackSize(); }
            @Override public boolean isItemValid(int slot, ItemStack stack) { check(slot); return slot == INPUT && isMaterial(stack); }

            @Override public ItemStack insertItem(int slot, ItemStack offered, boolean simulate) {
                if (!isItemValid(slot, offered)) return offered;
                var present = getItem(INPUT);
                if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, offered)) return offered;
                int limit = Math.min(getSlotLimit(slot), offered.getMaxStackSize());
                int count = Math.max(0, Math.min(offered.getCount(), limit - present.getCount()));
                if (!simulate && count > 0) setItem(INPUT, offered.copyWithCount(present.getCount() + count));
                return offered.copyWithCount(offered.getCount() - count);
            }

            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                check(slot);
                if (slot != OUTPUT || !outputAllowed(side) || amount <= 0) return ItemStack.EMPTY;
                var present = getItem(OUTPUT);
                int count = Math.min(amount, present.getCount());
                return simulate ? present.copyWithCount(count) : removeItem(OUTPUT, count);
            }
        };
    }

    private void pushAdjacent() {
        if (!autoExport || outputSides == 0 || getItem(OUTPUT).isEmpty()) return;
        var front = getBlockState().getValue(TimeCrystalGrowerBlock.FACING);
        for (var side : InfusionOutputSide.values()) {
            if ((outputSides & side.mask()) == 0) continue;
            var direction = side.worldDirection(front);
            var pos = worldPosition.relative(direction);
            if (!level.hasChunkAt(pos)) continue;
            var target = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, direction.getOpposite());
            if (target == null) continue;
            var present = getItem(OUTPUT);
            int offered = present.getCount();
            var remainder = BulkItemExport.insert(target, present);
            int accepted = Math.clamp(offered - remainder.getCount(), 0, offered);
            if (accepted > 0) removeItem(OUTPUT, accepted);
            if (getItem(OUTPUT).isEmpty()) return;
        }
    }

    public void serverTick() {
        if (!MachineTime.enter(this)) return;
        if (level == null || level.isClientSide || isRemoved()) return;
        boolean online = mainNode.isActive();
        if (online && getAECurrentPower() < getAEMaxPower()) mainNode.ifPresent(grid ->
                DissolutionCharging.charge(energy, FactoryEnergy.source(grid, IActionSource.ofMachine(this))));
        if (level.getGameTime() % 4 == 0) pushAdjacent();
        boolean running = processTick(online);
        var state = getBlockState();
        if (state.getValue(TimeCrystalGrowerBlock.RUNNING) != running)
            level.setBlock(worldPosition, state.setValue(TimeCrystalGrowerBlock.RUNNING, running), Block.UPDATE_CLIENTS);
    }

    boolean processTick(boolean online) {
        if (!online) return false;
        var material = work.isEmpty() ? getItem(INPUT) : work;
        int stage = TimeCrystalGrowerItems.stage(material);
        if (stage < 0 || stage >= FINAL_STAGE) return false;
        var operation = net.minecraft.resources.ResourceLocation.parse("ae2mm:grower/stage_" + stage);
        var rules = com.appliedmoremachines.processing.MachineProcessingRecipes.forMachine(level, "grower");
        double fee = rules.energy(operation, STAGE_COST);
        if (!rules.allows(operation) || getAECurrentPower() < fee) return false;
        var output = getItem(OUTPUT);
        if (!output.isEmpty() && (output.getCount() >= Math.min(output.getMaxStackSize(), getMaxStackSize())
                || !ItemStack.isSameItemSameComponents(output, withStage(material, FINAL_STAGE)))) return false;

        if (work.isEmpty()) work = removeItem(INPUT, 1);
        if (duration == 0) {
            int reduction = 0;
            for (int i = UPGRADE; i < SIZE; i++) reduction += speedSteps(getItem(i));
            duration = BASE_TICKS * (10 - reduction) / 10;
        }
        ticks = MachineTime.advance(ticks, duration);
        if (ticks == duration) {
            var advanced = withStage(work, stage + 1);
            extractAEPower(fee, Actionable.MODULATE, PowerMultiplier.ONE);
            if (stage + 1 == FINAL_STAGE) {
                setItem(OUTPUT, advanced.copyWithCount(output.getCount() + 1));
                work = ItemStack.EMPTY;
            } else {
                work = advanced;
            }
            ticks = duration = 0;
            // JDT's native stage transition uses this event without changing the machine's world block.
            if (level != null) level.playSound(null, worldPosition, SoundEvents.RESPAWN_ANCHOR_CHARGE,
                    SoundSource.BLOCKS, 1F, 0.25F);
        }
        setChanged();
        return true;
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
    @Override public double getAEMaxPower() { return energy.getAEMaxPower(); }
    @Override public boolean isAEPublicPowerStorage() { return false; }
    @Override public AccessRestriction getPowerFlow() { return energy.getPowerFlow(); }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        ContainerHelper.saveAllItems(tag, items, lookup);
        if (!work.isEmpty()) tag.put("Work", work.save(lookup));
        tag.putInt("Ticks", ticks);
        tag.putInt("Duration", duration);
        tag.putDouble("StoredAE", getAECurrentPower());
        tag.putBoolean("AutoExport", autoExport);
        tag.putInt("OutputSides", outputSides);
        mainNode.saveToNBT(tag);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, lookup);
        work = ItemStack.parseOptional(lookup, tag.getCompound("Work"));
        duration = isMaterial(work) ? Math.clamp(tag.getInt("Duration"), 0, BASE_TICKS) : 0;
        ticks = duration > 0 ? Math.clamp(tag.getInt("Ticks"), 0, duration - 1) : 0;
        energy.load(tag.getDouble("StoredAE"));
        autoExport = tag.getBoolean("AutoExport");
        outputSides = tag.getInt("OutputSides") & InfusionOutputSide.ALL_SIDES;
        mainNode.loadFromNBT(tag);
    }
}
