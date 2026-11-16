package com.appliedmoremachines.protection;

import appeng.api.stacks.AEItemKey;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/** Direct inventory only. No extraction, recursive item components, or forced chunk loads. */
public final class ProtectionInventory {
    private ProtectionInventory() {}
    public record View(boolean container, Map<AEItemKey, Long> items) {
        public long count() { long count = 0; for (long amount : items.values()) count = ProtectionNumbers.add(count, amount); return count; }
    }
    public static void add(Map<AEItemKey, Long> items, ItemStack stack) {
        if (!stack.isEmpty() && stack.getCount() > 0)
            items.merge(AEItemKey.of(stack), (long) stack.getCount(), ProtectionNumbers::add);
    }
    public static View read(ServerLevel level, BlockPos pos, boolean doubleChest) {
        if (!level.hasChunkAt(pos)) return new View(false, Map.of());
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null) return new View(false, Map.of());
        Container inventory = entity instanceof Container c ? c : null;
        var state = level.getBlockState(pos);
        if (doubleChest && state.getBlock() instanceof ChestBlock chest && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
            if (level.hasChunkAt(other)) inventory = ChestBlock.getContainer(chest, state, level, pos, true);
        }
        Map<AEItemKey, Long> items = new LinkedHashMap<>();
        if (inventory != null) {
            for (int i = 0; i < inventory.getContainerSize(); i++) add(items, inventory.getItem(i));
            return new View(true, items);
        }
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        if (handler == null) {
            // Distinct sided handlers may expose disjoint slots. Sum them conservatively;
            // a shared handler instance is visited once. Unknown wrapper aliases may overcount.
            Set<IItemHandler> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            boolean found = false;
            for (Direction side : Direction.values()) {
                var sided = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
                if (sided != null && seen.add(sided)) {
                    found = true;
                    read(sided).items().forEach((key, amount) -> items.merge(key, amount, ProtectionNumbers::add));
                }
            }
            return new View(found, items);
        }
        return read(handler);
    }
    private static View read(IItemHandler handler) {
        Map<AEItemKey, Long> items = new LinkedHashMap<>();
        for (int i = 0; i < handler.getSlots(); i++) add(items, handler.getStackInSlot(i));
        return new View(true, items);
    }
}
