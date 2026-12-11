package com.appliedmoremachines;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class WorldModulationBlockEntity extends BaseContainerBlockEntity {
    public static final ResourceLocation PIGMEE = ResourceLocation.parse("ae2lt:pigmee_fumo");
    private NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);
    private UUID owner;
    private boolean displayedPigmee;

    public WorldModulationBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AE_WORLD_MODULATION.get(), pos, state);
    }
    public void setOwner(UUID owner) { this.owner = owner; setChanged(); }
    public boolean mayConfigure(Player player) {
        return level != null && player.level() == level && !player.isSpectator() && player.getAbilities().mayBuild
                && (player.getUUID().equals(owner) || owner == null && player.hasPermissions(2))
                && level.mayInteract(player, worldPosition) && stillValid(player);
    }
    static boolean accepts(int slot, ItemStack stack) {
        return !stack.isEmpty() && switch (slot) {
            case 0 -> PIGMEE.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
            case 1 -> stack.is(Items.COOKED_CHICKEN);
            default -> false;
        };
    }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return accepts(slot, stack); }
    boolean authorizeControl(boolean cancelling) {
        if (!accepts(0, getItem(0))) return false;
        return cancelling || accepts(1, getItem(1)) && !removeItem(1, 1).isEmpty();
    }
    public boolean displaysPigmee() { return displayedPigmee; }
    @Override public void setChanged() {
        super.setChanged();
        if (level == null || level.isClientSide || isRemoved()) return;
        boolean present = accepts(0, getItem(0));
        if (present == displayedPigmee) return;
        displayedPigmee = present;
        var state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putBoolean("Pigmee", accepts(0, getItem(0)));
        return tag;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) { displayedPigmee = tag.getBoolean("Pigmee"); }
    @Override public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }
    @Override public int getContainerSize() { return 2; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> items) { this.items = items; }
    @Override protected Component getDefaultName() { return Component.translatable("block.ae2mm.ae_world_modulation"); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) { return new WorldModulationMenu(id, inventory, this); }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(2, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        displayedPigmee = accepts(0, getItem(0));
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        if (owner != null) tag.putUUID("Owner", owner);
    }
}
