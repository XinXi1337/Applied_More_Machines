package com.appliedmoremachines;

import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IManagedGridNode;
import appeng.api.util.AECableType;
import appeng.me.helpers.IGridConnectedBlockEntity;
import com.appliedmoremachines.quests.QuestDetectorSignals;
import com.appliedmoremachines.quests.QuestDetectorPlacement;
import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class QuestDetectorBlockEntity extends BlockEntity implements IGridConnectedBlockEntity, MenuProvider {
    private static final IGridNodeListener<QuestDetectorBlockEntity> LISTENER = new IGridNodeListener<>() {
        @Override public void onSaveChanges(QuestDetectorBlockEntity host, IGridNode node) { host.setChanged(); }
        @Override public void onGridChanged(QuestDetectorBlockEntity host, IGridNode node) { QuestDetectorSignals.changed(host); }
        @Override public void onInWorldConnectionChanged(QuestDetectorBlockEntity host, IGridNode node) { QuestDetectorSignals.changed(host); }
        @Override public void onStateChanged(QuestDetectorBlockEntity host, IGridNode node, State state) { QuestDetectorSignals.changed(host); }
    };
    private final IManagedGridNode node = GridHelper.createManagedNode(this, LISTENER)
            .setTagName("MainNode").setInWorldNode(true).setFlags(GridFlags.REQUIRE_CHANNEL)
            .setExposedOnSides(EnumSet.allOf(Direction.class)).setIdlePowerUsage(0)
            .setVisualRepresentation(ModBlocks.AE_QUESTS_DETECTOR_ITEM.get());
    private UUID placedBy;
    private long placementOrder;
    private boolean autoClaim = true;
    private boolean autoSubmit;
    private boolean storeInME;
    private boolean unloading;

    public QuestDetectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AE_QUESTS_DETECTOR.get(), pos, state);
    }
    public UUID placedBy() { return placedBy; }
    public long placementOrder() { return placementOrder; }
    public boolean autoClaim() { return autoClaim; }
    public boolean autoSubmit() { return autoSubmit; }
    public boolean storeInME() { return storeInME; }
    public boolean toggleAutoClaim() {
        autoClaim = !autoClaim;
        setChanged();
        return autoClaim;
    }
    public void toggleSetting(int setting) {
        switch (setting) {
            case 0 -> toggleAutoClaim();
            case 1 -> autoSubmit = !autoSubmit;
            case 2 -> storeInME = !storeInME;
            default -> { return; }
        }
        setChanged();
    }
    public boolean canConfigure(Player player) {
        return !isRemoved() && !player.isSpectator() && player.level() == level
                && player.getUUID().equals(placedBy) && player.canInteractWithBlock(worldPosition, 4)
                && level.getBlockEntity(worldPosition) == this;
    }
    @Override public Component getDisplayName() { return Component.translatable("block.ae2mm.ae_quests_detector"); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return canConfigure(player) ? new QuestDetectorMenu(id, inventory, this) : null;
    }
    public IGrid connectedGrid() {
        return !unloading && !isRemoved() && level instanceof ServerLevel
                && node.getNode() != null && !node.getNode().getConnections().isEmpty() ? node.getGrid() : null;
    }
    public IGrid activeGrid() { return node.isActive() ? connectedGrid() : null; }
    @Override public IManagedGridNode getMainNode() { return node; }
    @Override public AECableType getCableConnectionType(Direction side) { return AECableType.SMART; }
    @Override public void saveChanges() { setChanged(); }
    @Override public void setOwner(Player player) {
        IGridConnectedBlockEntity.super.setOwner(player);
        if (placedBy == null && level instanceof ServerLevel server) placementOrder = QuestDetectorPlacement.next(server.getServer());
        placedBy = player.getUUID();
        setChanged();
        QuestDetectorSignals.changed(this);
    }
    @Override public void onLoad() {
        super.onLoad();
        unloading = false;
        if (level instanceof ServerLevel) GridHelper.onFirstTick(this, host -> {
            if (!host.unloading && !host.isRemoved() && !host.node.isReady()) {
                host.node.create(host.level, host.worldPosition);
                QuestDetectorSignals.changed(host);
            }
        });
    }
    @Override public void onChunkUnloaded() { stopNode(); super.onChunkUnloaded(); }
    @Override public void setRemoved() { stopNode(); super.setRemoved(); }
    private void stopNode() {
        if (unloading) return;
        unloading = true;
        QuestDetectorSignals.removed(this);
        node.destroy();
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (placedBy != null) tag.putUUID("PlacedBy", placedBy);
        tag.putLong("PlacementOrder", placementOrder);
        tag.putBoolean("AutoClaim", autoClaim);
        tag.putBoolean("AutoSubmit", autoSubmit);
        tag.putBoolean("StoreInME", storeInME);
        node.saveToNBT(tag);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        placedBy = tag.hasUUID("PlacedBy") ? tag.getUUID("PlacedBy") : null;
        node.loadFromNBT(tag);
        placementOrder = Math.max(0, tag.getLong("PlacementOrder"));
        autoClaim = !tag.contains("AutoClaim") || tag.getBoolean("AutoClaim");
        autoSubmit = tag.getBoolean("AutoSubmit");
        storeInME = tag.getBoolean("StoreInME");
    }
}
