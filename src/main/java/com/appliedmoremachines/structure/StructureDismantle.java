package com.appliedmoremachines.structure;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Captures synchronous drops caused by removal hooks and support updates in this world. */
public final class StructureDismantle {
    private record Scope(ServerLevel level, Consumer<ItemStack> collect) {}
    private static final ThreadLocal<Scope> ACTIVE = new ThreadLocal<>();

    private StructureDismantle() {}

    public static boolean capture(Level level, ItemStack stack) {
        var scope = ACTIVE.get();
        if (scope == null || scope.level != level || stack.isEmpty()) return false;
        scope.collect.accept(stack.copy());
        return true;
    }

    public static boolean capture(ServerLevel level, Entity entity) {
        return entity instanceof ItemEntity item && capture(level, item.getItem());
    }

    public static int remove(ServerLevel level, List<BlockPos> positions, List<BlockPos> generated,
            Predicate<BlockEntity> manualInventory, Consumer<BlockPos> recoverBlock, Consumer<ItemStack> collectDrop) {
        var previous = ACTIVE.get();
        ACTIVE.set(new Scope(level, collectDrop));
        try {
            var removed = new ArrayList<BlockPos>();
            for (BlockPos pos : positions) {
                var entity = level.getBlockEntity(pos);
                Container assembly = manualInventory.test(entity) && entity instanceof Container inventory ? inventory : null;
                var contents = new ArrayList<ItemStack>();
                if (assembly != null) {
                    for (int slot = 0; slot < assembly.getContainerSize(); slot++) contents.add(assembly.getItem(slot).copy());
                    assembly.clearContent();
                }
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                if (!level.getBlockState(pos).isAir()) {
                    if (assembly != null) for (int slot = 0; slot < contents.size(); slot++) assembly.setItem(slot, contents.get(slot));
                    break;
                }
                removed.add(pos);
                recoverBlock.accept(pos);
            }
            // Recheck external attachments after all intended removals, never before counting their own drops.
            for (var pos : removed) notifyRemoval(level, pos);
            for (var pos : generated) if (level.getBlockState(pos).isAir()) notifyRemoval(level, pos);
            return removed.size();
        } finally {
            if (previous == null) ACTIVE.remove(); else ACTIVE.set(previous);
        }
    }

    private static void notifyRemoval(ServerLevel level, BlockPos pos) {
        var air = Blocks.AIR.defaultBlockState();
        air.updateNeighbourShapes(level, pos, Block.UPDATE_CLIENTS);
        level.updateNeighborsAt(pos, Blocks.AIR);
    }
}
