package com.appliedmoremachines;

import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IManagedGridNode;
import appeng.api.util.AECableType;
import appeng.me.helpers.BlockEntityNodeListener;
import appeng.me.helpers.IGridConnectedBlockEntity;
import java.util.EnumSet;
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

public final class MultiblockDisplayBlockEntity extends BlockEntity implements IGridConnectedBlockEntity, MenuProvider {
    private IManagedGridNode mainNode = newNode();

    public MultiblockDisplayBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AE_MULTIBLOCK_DISPLAY.get(), pos, state);
    }

    private IManagedGridNode newNode() {
        return GridHelper.createManagedNode(this, BlockEntityNodeListener.INSTANCE)
                .setInWorldNode(true).setExposedOnSides(EnumSet.allOf(Direction.class))
                .setFlags(GridFlags.REQUIRE_CHANNEL).setTagName("MainNode").setIdlePowerUsage(0)
                .setVisualRepresentation(ModBlocks.AE_MULTIBLOCK_DISPLAY_ITEM.get());
    }

    @Override public IManagedGridNode getMainNode() { return mainNode; }
    @Override public AECableType getCableConnectionType(Direction side) { return AECableType.SMART; }
    @Override public void saveChanges() { setChanged(); }

    @Override public void clearRemoved() {
        super.clearRemoved();
        if (level instanceof ServerLevel server) {
            GridHelper.onFirstTick(this, display -> {
                if (!display.isRemoved() && display.level == server && !display.mainNode.isReady()) {
                    display.mainNode.create(server, display.worldPosition);
                }
            });
        }
    }

    @Override public void setRemoved() {
        detachNode();
        super.setRemoved();
    }

    @Override public void onChunkUnloaded() {
        detachNode();
        super.onChunkUnloaded();
    }

    private void detachNode() {
        if (!mainNode.isReady()) return;
        var saved = new CompoundTag();
        mainNode.saveToNBT(saved);
        mainNode.destroy();
        mainNode = newNode();
        mainNode.loadFromNBT(saved);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        mainNode.saveToNBT(tag);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        mainNode.loadFromNBT(tag);
    }

    @Override public Component getDisplayName() {
        return Component.translatable(getBlockState().getBlock().getDescriptionId());
    }

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new MultiblockDisplayMenu(id, inventory, this);
    }
}
