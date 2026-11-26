package com.appliedmoremachines;

import com.appliedmoremachines.processing.MachineTime;

import appeng.api.config.*;
import appeng.api.networking.*;
import appeng.api.networking.energy.IAEPowerStorage;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.*;
import appeng.me.helpers.*;
import com.appliedmoremachines.factory.FactoryEnergy;
import com.appliedmoremachines.factory.FactoryAmounts;
import com.appliedmoremachines.dissolution.DissolutionCharging;
import com.appliedmoremachines.protection.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

public final class AEContainerProtectionBlockEntity extends BlockEntity
        implements MenuProvider, IGridConnectedBlockEntity, IAEPowerStorage, MachineTime.Target {
    private final MachineTime.State machineTime = new MachineTime.State();
    @Override public MachineTime.State machineTime() { return machineTime; }
    @Override public boolean acceptsMachineTime() { return false; }
    private UUID owner;
    private long threshold = 1024;
    private boolean protection = true, collect;
    private boolean working;
    private final Map<AEItemKey, Long> pending = new LinkedHashMap<>();
    private ListTag unresolved = new ListTag();
    private final ProtectionEnergy energy = new ProtectionEnergy(this::setChanged);
    private final IEnergyStorage forgeEnergy = new InfusionForgeEnergyStorage(energy);
    private final IManagedGridNode mainNode = GridHelper.createManagedNode(this, BlockEntityNodeListener.INSTANCE)
            .setInWorldNode(true).setFlags(GridFlags.REQUIRE_CHANNEL).setTagName("MainNode")
            .setIdlePowerUsage(0).setExposedOnSides(EnumSet.allOf(Direction.class))
            .setVisualRepresentation(ModBlocks.AE_CONTAINER_PROTECTION.get()).addService(IAEPowerStorage.class, this);
    public AEContainerProtectionBlockEntity(BlockPos pos, BlockState state) { super(ModBlockEntities.AE_CONTAINER_PROTECTION.get(), pos, state); }
    @Override public Component getDisplayName() { return Component.translatable("block.ae2mm.ae_container_protection"); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new AEContainerProtectionMenu(id, inventory, this);
    }
    public UUID owner() { return owner; }
    public long threshold() { return threshold; }
    public boolean protection() { return protection; }
    public boolean collect() { return collect; }
    public boolean hasPending() { return !pending.isEmpty() || !unresolved.isEmpty(); }
    public boolean canEdit(Player player) { return owner != null && owner.equals(player.getUUID()) && !player.isSpectator(); }
    public void setOwner(Player player) { owner = player.getUUID(); mainNode.setOwningPlayer(player); setChanged(); }
    public void threshold(long value) { if (value >= 0 && threshold != value) { threshold = value; setChanged(); } }
    public void toggleProtection() { protection = !protection; setChanged(); }
    public void toggleCollection() { collect = !collect; setChanged(); }
    public boolean operational() {
        return working && !isRemoved() && level instanceof ServerLevel server && server.hasChunkAt(worldPosition)
                && server.getBlockEntity(worldPosition) == this && mainNode.isActive() && energy.getAECurrentPower() > 1e-9;
    }
    public void serverTick() {
        if (!MachineTime.enter(this)) return;
        if (!(level instanceof ServerLevel server)) return;
        ProtectionService.register(server.getServer(), this);
        if (!mainNode.isActive()) { working = false; return; }
        mainNode.ifPresent(grid -> DissolutionCharging.charge(energy, FactoryEnergy.source(grid, IActionSource.ofMachine(this))));
        working = energy.pay();
        if (operational()) flushPending();
    }
    public boolean fits(Map<AEItemKey, Long> items) {
        if (!operational() || hasPending()) return false;
        boolean[] result = {false};
        mainNode.ifPresent(grid -> result[0] = ProtectionStorage.fits(grid.getStorageService().getInventory(), items, IActionSource.ofMachine(this)));
        return result[0];
    }
    public void retain(Map<AEItemKey, Long> items) {
        items.forEach((key, amount) -> pending.merge(key, amount, Math::addExact)); setChanged();
        if (operational()) flushPending();
    }
    private void flushPending() {
        if (!unresolved.isEmpty() && level != null) {
            var restored = FactoryAmounts.load(unresolved, level.registryAccess());
            if (restored != null && restored.keySet().stream().allMatch(AEItemKey.class::isInstance)) {
                restored.forEach((key, amount) -> pending.merge((AEItemKey)key, amount, Math::addExact)); unresolved = new ListTag(); setChanged();
            }
        }
        if (pending.isEmpty()) return;
        mainNode.ifPresent(grid -> {
            var receipts = ProtectionStorage.deliver(grid.getStorageService().getInventory(), pending, IActionSource.ofMachine(this));
            receipts.forEach((key, received) -> pending.computeIfPresent(key, (k, amount) -> amount.equals(received) ? null : amount - received));
            if (!receipts.isEmpty()) { grid.getStorageService().invalidateCache(); setChanged(); }
        });
    }
    public ContainerData settings(Player player) {
        return new ContainerData() {
            @Override public int get(int i) { return i < 4 ? (int)(threshold >>> (16*i)) & 65535
                    : i == 4 ? (protection ? 1 : 0) | (collect ? 2 : 0) | (canEdit(player) ? 4 : 0) : 0; }
            @Override public void set(int i, int value) {}
            @Override public int getCount() { return AEContainerProtectionMenu.DATA_COUNT; }
        };
    }
    @Override public IManagedGridNode getMainNode() { return mainNode; }
    @Override public void saveChanges() { setChanged(); }
    public IEnergyStorage getForgeEnergyStorage() { return forgeEnergy; }
    @Override public void clearRemoved() {
        super.clearRemoved();
        GridHelper.onFirstTick(this, machine -> {
            if (!machine.isRemoved() && machine.level instanceof ServerLevel && !machine.mainNode.isReady())
                machine.mainNode.create(machine.level, machine.worldPosition);
        });
    }
    private void forget() {
        working = false;
        if (level instanceof ServerLevel server) ProtectionService.remove(server.getServer(), this);
        mainNode.destroy();
    }
    @Override public void setRemoved() { forget(); super.setRemoved(); }
    @Override public void onChunkUnloaded() { forget(); super.onChunkUnloaded(); }
    @Override public double injectAEPower(double amount, Actionable mode) { return energy.injectAEPower(amount, mode); }
    @Override public double extractAEPower(double amount, Actionable mode, PowerMultiplier multiplier) { return energy.extractAEPower(amount, mode, multiplier); }
    @Override public double getAECurrentPower() { return energy.getAECurrentPower(); }
    @Override public double getAEMaxPower() { return energy.getAEMaxPower(); }
    @Override public boolean isAEPublicPowerStorage() { return false; }
    @Override public AccessRestriction getPowerFlow() { return energy.getPowerFlow(); }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putLong("Threshold", threshold); tag.putBoolean("Protection", protection); tag.putBoolean("Collect", collect);
        tag.putDouble("StoredAE", getAECurrentPower()); mainNode.saveToNBT(tag); savePending(tag, lookup);
    }
    public void savePending(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag list = FactoryAmounts.save(new LinkedHashMap<>(pending), lookup);
        for (var entry : unresolved) list.add(entry.copy());
        tag.put("Pending", list);
    }
    public void loadPending(CompoundTag tag, HolderLookup.Provider lookup) {
        pending.clear(); unresolved = tag.getList("Pending", Tag.TAG_COMPOUND).copy();
        var restored = FactoryAmounts.load(unresolved, lookup);
        if (restored != null && restored.keySet().stream().allMatch(AEItemKey.class::isInstance)) {
            restored.forEach((key, amount) -> pending.put((AEItemKey)key, amount)); unresolved = new ListTag();
        }
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        threshold = tag.contains("Threshold") ? Math.max(0, tag.getLong("Threshold")) : 1024;
        protection = !tag.contains("Protection") || tag.getBoolean("Protection"); collect = tag.getBoolean("Collect");
        energy.load(tag.getDouble("StoredAE")); mainNode.loadFromNBT(tag); working = false; loadPending(tag, lookup);
    }
}
