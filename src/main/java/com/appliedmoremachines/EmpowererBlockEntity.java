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
import com.appliedmoremachines.empowerer.EmpowererRecipes;
import com.appliedmoremachines.factory.FactoryEnergy;
import com.appliedmoremachines.grower.TimeCrystalGrowerItems;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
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

public final class EmpowererBlockEntity extends BaseContainerBlockEntity
        implements IGridConnectedBlockEntity, IAEPowerStorage, WorldlyContainer, MachineTime.Target {
    private final MachineTime.State machineTime = new MachineTime.State();
    @Override public MachineTime.State machineTime() { return machineTime; }
    public static final String ID = "ae_empowerer";
    public static final int INPUT_COUNT = EmpowererRecipes.INPUT_COUNT, OUTPUT = INPUT_COUNT, UPGRADE = OUTPUT + 1, SIZE = UPGRADE + 4;
    public static final int CAPACITY_AE = 1_000_000;
    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private final DissolutionEnergyStorage energy = new DissolutionEnergyStorage(this::setChanged, CAPACITY_AE);
    private final IEnergyStorage forgeEnergy = new InfusionForgeEnergyStorage(energy);
    private final IManagedGridNode mainNode = GridHelper.createManagedNode(this, BlockEntityNodeListener.INSTANCE)
            .setInWorldNode(true).setFlags(GridFlags.REQUIRE_CHANNEL).setTagName("MainNode")
            .setIdlePowerUsage(0).setExposedOnSides(EnumSet.allOf(Direction.class))
            .setVisualRepresentation(ModBlocks.AE_EMPOWERER.get()).addService(IAEPowerStorage.class, this);
    private boolean autoExport, effectsDisabled;
    private int outputSides, progress;
    private Work work;
    private List<ItemStack> displayed = List.of();
    private long hideUntil;

    private record Work(ResourceLocation id, List<ItemStack> input, ItemStack output, long fee, int duration, int copies) {
        boolean matches(List<ItemStack> stacks, EmpowererRecipes.Entry recipe) {
            if (recipe == null || !id.equals(recipe.id()) || fee != recipe.energyFe() || !ItemStack.matches(output, recipe.output())) return false;
            for (int i = 0; i < INPUT_COUNT; i++) {
                var reserved = input.get(i);
                if (!reserved.isEmpty() && (!stacks.get(i).is(reserved.getItem())
                        || stacks.get(i).getCount() < reserved.getCount())) return false;
            }
            return recipe.allocate(input, copies) != null;
        }
    }

    private final ContainerData settings = new ContainerData() {
        @Override public int get(int index) {
            return switch (index) {
                case 0 -> autoExport ? 1 : 0;
                case 1 -> outputSides;
                case 2 -> progress;
                case 3 -> work == null ? 0 : work.duration();
                case 4 -> effectsDisabled ? 1 : 0;
                default -> 0;
            };
        }
        @Override public void set(int index, int value) {
            if (index == 0) autoExport = value != 0;
            else if (index == 1) outputSides = value & InfusionOutputSide.ALL_SIDES;
            else if (index == 4) {
                effectsDisabled = value != 0;
                hideUntil = 0;
                if (level != null && !level.isClientSide) updateDisplay(true);
            } else return;
            setChanged();
        }
        @Override public int getCount() { return EmpowererMenu.DATA_COUNT; }
    };

    public EmpowererBlockEntity(BlockPos pos, BlockState state) { super(ModBlockEntities.AE_EMPOWERER.get(), pos, state); }
    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> value) { items = value; }
    @Override protected Component getDefaultName() { return Component.translatable("block.ae2mm." + ID); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) { return new EmpowererMenu(id, inventory, this); }
    public ContainerData getSettings() { return settings; }
    public boolean effectsDisabled() { return effectsDisabled; }
    public List<ItemStack> displayedMaterials() { return displayed; }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot >= 0 && slot < INPUT_COUNT) return EmpowererRecipes.accepts(level, stack);
        return slot >= UPGRADE && slot < SIZE && TimeCrystalGrowerItems.speedSteps(stack) > 0 && MachineUpgradeRules.allowed(this, stack);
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
        var front = getBlockState().getValue(EmpowererBlock.FACING);
        for (var side : InfusionOutputSide.values())
            if (side.worldDirection(front) == direction) return (outputSides & side.mask()) != 0;
        return false;
    }

    @Override public int[] getSlotsForFace(Direction direction) { return new int[]{0, 1, 2, 3, 4, OUTPUT}; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction direction) {
        return slot >= 0 && slot < INPUT_COUNT && stack.getCount() <= Math.min(getMaxStackSize(), stack.getMaxStackSize())
                && canPlaceItem(slot, stack);
    }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction direction) {
        return slot == OUTPUT && outputAllowed(direction);
    }

    public IItemHandler getAutomationInventory(Direction side) {
        return new IItemHandler() {
            @Override public int getSlots() { return OUTPUT + 1; }
            private void check(int slot) { if (slot < 0 || slot >= getSlots()) throw new IndexOutOfBoundsException(slot); }
            @Override public ItemStack getStackInSlot(int slot) { check(slot); return getItem(slot).copy(); }
            @Override public int getSlotLimit(int slot) { check(slot); return getMaxStackSize(); }
            @Override public boolean isItemValid(int slot, ItemStack stack) { check(slot); return slot < INPUT_COUNT && canPlaceItem(slot, stack); }
            @Override public ItemStack insertItem(int slot, ItemStack offered, boolean simulate) {
                if (!isItemValid(slot, offered)) return offered;
                var present = getItem(slot);
                if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, offered)) return offered;
                int room = Math.min(getSlotLimit(slot), offered.getMaxStackSize()) - present.getCount();
                int count = Math.max(0, Math.min(room, offered.getCount()));
                if (!simulate && count > 0) setItem(slot, offered.copyWithCount(present.getCount() + count));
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
        var front = getBlockState().getValue(EmpowererBlock.FACING);
        for (var side : InfusionOutputSide.values()) {
            if (getItem(OUTPUT).isEmpty()) return;
            if ((outputSides & side.mask()) == 0) continue;
            var direction = side.worldDirection(front);
            var pos = worldPosition.relative(direction);
            if (!level.hasChunkAt(pos)) continue;
            var target = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, direction.getOpposite());
            if (target == null) continue;
            var present = getItem(OUTPUT);
            int accepted = present.getCount() - BulkItemExport.insert(target, present).getCount();
            if (accepted > 0) removeItem(OUTPUT, accepted);
        }
    }

    public void serverTick() {
        if (!MachineTime.enter(this)) return;
        if (!(level instanceof ServerLevel server) || isRemoved()) return;
        boolean active = mainNode.isActive();
        if (active && getAECurrentPower() < CAPACITY_AE) mainNode.ifPresent(grid ->
                DissolutionCharging.charge(energy, FactoryEnergy.source(grid, IActionSource.ofMachine(this))));
        if (level.getGameTime() % 4 == 0) pushAdjacent();
        if (processTick(active) && !effectsDisabled) {
            hideUntil = level.getGameTime() + 3;
            updateDisplay(true);
            server.sendParticles(ParticleTypes.END_ROD, worldPosition.getX() + .5, worldPosition.getY() + .59,
                    worldPosition.getZ() + .5, 100, 0, 0, 0, .045);
        } else updateDisplay(false);
    }

    boolean processTick(boolean active) {
        if (!active) return false;
        var input = items.subList(0, INPUT_COUNT);
        var recipe = EmpowererRecipes.find(level, input);
        if (work != null && !work.matches(input, recipe)) {
            work = null;
            progress = 0;
            setChanged();
        }
        if (recipe == null) return false;
        var present = getItem(OUTPUT);
        var result = recipe.output();
        int room = Math.min(getMaxStackSize(), result.getMaxStackSize()) - present.getCount();
        double cost = recipe.energyAe();
        if (!Double.isFinite(cost) || cost < 0 || getAECurrentPower() < cost || room < result.getCount()
                || !present.isEmpty() && !ItemStack.isSameItemSameComponents(present, result)) return false;
        if (work == null) {
            int steps = 0;
            for (int slot = UPGRADE; slot < SIZE; slot++) steps += TimeCrystalGrowerItems.speedSteps(getItem(slot));
            int duration = EmpowererRecipes.duration(steps);
            int copies = Math.min(MachineTime.parallel(recipe.id(), 1, duration), room / result.getCount());
            int[] used = null;
            for (; copies > 0; copies--) {
                if (cost * copies > getAECurrentPower()) continue;
                used = recipe.allocate(input, copies);
                if (used != null) break;
            }
            if (copies <= 0) return false;
            var reserved = new ArrayList<ItemStack>(INPUT_COUNT);
            for (int slot = 0; slot < INPUT_COUNT; slot++) reserved.add(input.get(slot).copyWithCount(used[slot]));
            work = new Work(recipe.id(), List.copyOf(reserved),
                    result.copy(), recipe.energyFe(), duration, copies);
        }
        int produced = result.getCount() * work.copies();
        cost *= work.copies();
        if (room < produced || getAECurrentPower() < cost) return false;
        progress = MachineTime.advance(work.id(), progress, work.duration());
        if (progress < work.duration()) {
            setChanged();
            return false;
        }
        if (cost > 0) extractAEPower(cost, Actionable.MODULATE, PowerMultiplier.ONE);
        for (int slot = 0; slot < INPUT_COUNT; slot++) {
            int consumed = work.input().get(slot).getCount();
            if (consumed > 0) removeItem(slot, consumed);
        }
        setItem(OUTPUT, result.copyWithCount(present.getCount() + produced));
        MachineTime.completed(work.copies());
        work = null;
        progress = 0;
        setChanged();
        return true;
    }

    private void updateDisplay(boolean force) {
        var next = new ArrayList<ItemStack>();
        if (!effectsDisabled && level.getGameTime() >= hideUntil) {
            for (var stack : items.subList(0, INPUT_COUNT)) {
                if (!stack.isEmpty() && next.stream().noneMatch(s -> ItemStack.isSameItemSameComponents(s, stack)))
                    next.add(stack.copyWithCount(1));
            }
        }
        if (!force && ItemStack.listMatches(displayed, next)) return;
        displayed = List.copyOf(next);
        var state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }

    private static ListTag writeStacks(List<ItemStack> stacks, HolderLookup.Provider lookup) {
        var list = new ListTag();
        for (var stack : stacks) list.add(stack.saveOptional(lookup));
        return list;
    }

    private static List<ItemStack> readStacks(ListTag tag, HolderLookup.Provider lookup) {
        var stacks = new ArrayList<ItemStack>();
        for (int i = 0; i < Math.min(INPUT_COUNT, tag.size()); i++)
            stacks.add(ItemStack.parseOptional(lookup, tag.getCompound(i)));
        return List.copyOf(stacks);
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        tag.put("Display", writeStacks(displayed, lookup));
        tag.putBoolean("EffectsDisabled", effectsDisabled);
        return tag;
    }
    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider lookup) {
        displayed = readStacks(tag.getList("Display", Tag.TAG_COMPOUND), lookup).stream().filter(s -> !s.isEmpty()).toList();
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
        if (work != null) {
            var saved = new CompoundTag();
            saved.putString("Recipe", work.id().toString());
            saved.put("Input", writeStacks(work.input(), lookup));
            saved.putBoolean("AllocatedInputs", true);
            saved.put("Output", work.output().save(lookup));
            saved.putLong("EnergyFE", work.fee());
            saved.putInt("Duration", work.duration());
            saved.putInt("Copies", work.copies());
            saved.putInt("Progress", progress);
            tag.put("Work", saved);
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
        hideUntil = 0;
        displayed = List.of();
        work = null;
        progress = 0;
        var saved = tag.getCompound("Work");
        var id = ResourceLocation.tryParse(saved.getString("Recipe"));
        var input = readStacks(saved.getList("Input", Tag.TAG_COMPOUND), lookup);
        var output = ItemStack.parseOptional(lookup, saved.getCompound("Output"));
        int duration = saved.getInt("Duration");
        long fee = saved.getLong("EnergyFE");
        boolean allocated = saved.getBoolean("AllocatedInputs");
        if (id != null && input.size() == INPUT_COUNT
                && (allocated ? input.stream().anyMatch(s -> !s.isEmpty()) : input.stream().noneMatch(ItemStack::isEmpty)) && !output.isEmpty()
                && fee >= 0 && duration > 0 && duration <= EmpowererRecipes.BASE_TICKS) {
            int copies = Math.clamp(saved.getInt("Copies"), 1, 64);
            if (!allocated) input = input.stream().map(s -> s.copyWithCount(copies)).toList();
            work = new Work(id, input, output, fee, duration, copies);
            progress = Math.clamp(saved.getInt("Progress"), 0, duration - 1);
        }
        mainNode.loadFromNBT(tag);
    }
}
