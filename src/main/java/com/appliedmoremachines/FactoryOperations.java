package com.appliedmoremachines;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.MEStorage;
import com.appliedmoremachines.factory.FactoryFormation;
import com.appliedmoremachines.factory.FactoryStructure;
import com.appliedmoremachines.factory.FactoryStructures;
import com.appliedmoremachines.factory.FactoryUpgrades;
import com.appliedmoremachines.integration.MekanismFactoryRecipes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Server-authoritative structure placement and dismantling without block effects. */
public final class FactoryOperations {
    private static final int[] PLAYER_SLOTS = {
            0, 1, 2, 3, 4, 5, 6, 7, 8,
            9, 10, 11, 12, 13, 14, 15, 16, 17,
            18, 19, 20, 21, 22, 23, 24, 25, 26,
            27, 28, 29, 30, 31, 32, 33, 34, 35, 40
    };

    private FactoryOperations() {}

    public static boolean installUpgrades(FactoryControllerBlockEntity controller, Player player, int selection) {
        if (!(controller.getLevel() instanceof ServerLevel level) || !controller.isUpgradeController()
                || !level.mayInteract(player, controller.getBlockPos())) return false;
        var formation = controller.formation();
        var structure = FactoryStructure.definition();
        var view = FactoryStructures.view(level);
        if (!structure.matches(view, formation)) return false;
        var plan = FactoryUpgrades.plan(view, formation, selection);
        if (plan == null || plan.blocks().stream().anyMatch(c -> !level.mayInteract(player, c.pos()))
                || plan.generated().stream().anyMatch(p -> !level.mayInteract(player, p))) return false;
        if (player.getAbilities().instabuild) return applyUpgradePlan(level, formation, selection, plan);

        var grid = controller.upgradeGrid();
        var storage = grid == null ? null : grid.getStorageService().getInventory();
        var source = IActionSource.ofPlayer(player, controller);
        var inventory = player.getInventory();
        var funding = new FactoryUpgrades.MaterialSources(storage, inventory, source).fund(plan);
        if (!funding.missing().isEmpty()) return false;
        var extracted = new LinkedHashMap<AEItemKey, Long>();
        var playerBefore = new LinkedHashMap<Integer, ItemStack>();
        boolean installed = false;
        try {
            for (var entry : funding.network().entrySet()) {
                long amount = storage.extract(entry.getKey(), entry.getValue(), Actionable.MODULATE, source);
                if (amount > 0) extracted.put(entry.getKey(), amount);
                if (amount != entry.getValue()) return false;
            }
            for (var take : funding.player()) {
                var stack = inventory.getItem(take.slot());
                if (!ItemStack.isSameItemSameComponents(stack, take.stack()) || stack.getCount() < take.stack().getCount()) return false;
                playerBefore.put(take.slot(), stack.copy());
                inventory.setItem(take.slot(), stack.copyWithCount(stack.getCount() - take.stack().getCount()));
            }
            if (!playerBefore.isEmpty()) inventory.setChanged();
            installed = applyUpgradePlan(level, formation, selection, plan);
            return installed;
        } finally {
            if (!installed) {
                playerBefore.forEach(inventory::setItem);
                if (!playerBefore.isEmpty()) inventory.setChanged();
                extracted.forEach((key, amount) -> {
                    long left = amount - Math.clamp(storage.insert(key, amount, Actionable.MODULATE, source), 0, amount);
                    while (left > 0) {
                        int count = (int)Math.min(key.getReadOnlyStack().getMaxStackSize(), left);
                        player.drop(key.toStack(count), false);
                        left -= count;
                    }
                });
            }
        }
    }

    private static boolean applyUpgradePlan(ServerLevel level, FactoryFormation formation, int selection, FactoryUpgrades.Plan plan) {
        var structure = FactoryStructure.definition();
        var view = FactoryStructures.view(level);
        var missing = plan.blocks().stream().map(c -> new MissingCell(c.pos(), c.state())).toList();
        if (!placeMissing(level, missing, plan.generated(), formation, () ->
                structure.matches(view, formation) && (structure.installedUpgrades(view, formation) & selection) == selection)) return false;
        com.appliedmoremachines.factory.FactoryRecipes.invalidate();
        return true;
    }

    public static void place(FactoryControllerBlockEntity controller, Player player) {
        if (!(controller.getLevel() instanceof ServerLevel level) || !level.mayInteract(player, controller.getBlockPos())
                || !FactoryStructures.enabled() || controller.isFormed()) {
            controller.setActionStatus(controller.isFormed()
                    ? FactoryControllerBlockEntity.STATUS_ALREADY_FORMED
                    : FactoryControllerBlockEntity.STATUS_PLACEMENT_FAILED, 0);
            return;
        }

        Direction facing = controller.getBlockState().getValue(FactoryComponentBlock.FACING);
        var structure = FactoryStructure.definition();
        var view = FactoryStructures.view(level);
        FactoryFormation formation = FactoryStructures.prospective(view, facing, controller.getBlockPos());
        List<MissingCell> missing = new ArrayList<>();
        List<BlockPos> generated = new ArrayList<>();
        Map<ResourceLocation, Integer> required = new LinkedHashMap<>();
        int conflicts = 0;

        for (var offset : structure.optionalPatternOffsets()) {
            var pos = formation.position(offset);
            if (!view.loaded(pos) || !structure.acceptsOptionalPattern(view, pos)) conflicts++;
        }
        for (FactoryStructure.Cell cell : structure.cells()) {
            BlockPos pos = formation.position(cell.offset());
            if (!view.loaded(pos)) {
                conflicts++;
                continue;
            }
            if (structure.accepts(cell, view, pos, formation.quarterTurns())) {
                // Do not replace a missing machine underneath a pre-existing auxiliary block.
                if (cell.generated() && (!view.loaded(pos.below()) || view.state(pos.below()).isAir())) conflicts++;
                continue;
            }
            if (!view.state(pos).isAir() || !level.mayInteract(player, pos)) {
                conflicts++;
                continue;
            }
            if (cell.generated()) {
                generated.add(pos);
                continue;
            }
            Block block = BuiltInRegistries.BLOCK.get(cell.block());
            if (block == Blocks.AIR || block.asItem() == net.minecraft.world.item.Items.AIR) {
                controller.setActionStatus(FactoryControllerBlockEntity.STATUS_PLACEMENT_FAILED, 0);
                return;
            }
            missing.add(new MissingCell(pos, cell.placementState(formation.quarterTurns())));
            required.merge(cell.block(), 1, Integer::sum);
        }

        if (conflicts > 0) {
            controller.setActionStatus(FactoryControllerBlockEntity.STATUS_CONFLICT, conflicts);
            return;
        }
        if (missing.isEmpty() && generated.isEmpty()) {
            FactoryStructures.refresh(controller);
            controller.setActionStatus(FactoryControllerBlockEntity.STATUS_PLACED, 0);
            return;
        }

        if (player.getAbilities().instabuild) {
            if (!placeMissing(level, missing, generated, formation)) {
                controller.setActionStatus(FactoryControllerBlockEntity.STATUS_PLACEMENT_FAILED, 0);
                return;
            }
            refreshFactory(level, controller, formation);
            controller.setActionStatus(FactoryControllerBlockEntity.STATUS_PLACED, 0);
            return;
        }

        IGrid grid = controller.aeGrid();
        IActionSource source = IActionSource.ofPlayer(player);
        var storage = grid == null ? null : grid.getStorageService().getInventory();
        var funding = measureMaterials(required, player, storage, source);
        if (!funding.missing().isEmpty()) {
            reportMaterialShortage(controller, player, funding.missing());
            return;
        }
        List<ItemStack> playerBefore = playerSlots(player);
        Map<AEItemKey, Long> extractedFromAe = new LinkedHashMap<>();
        if (storage != null) {
            for (var entry : funding.network().entrySet()) {
                long extracted = storage.extract(entry.getKey(), entry.getValue(), Actionable.MODULATE, source);
                if (extracted > 0) extractedFromAe.put(entry.getKey(), extracted);
                if (extracted != entry.getValue()) {
                    restoreToAe(grid, extractedFromAe, source);
                    reportMaterialShortage(controller, player, measureMaterials(required, player, storage, source).missing());
                    return;
                }
            }
        }
        for (var entry : funding.player().entrySet()) {
            int count = safeInt(entry.getValue());
            if (takeFromPlayer(player, entry.getKey().getReadOnlyStack(), count) != count) {
                restoreToAe(grid, extractedFromAe, source);
                restorePlayer(player, playerBefore);
                reportMaterialShortage(controller, player, measureMaterials(required, player, storage, source).missing());
                return;
            }
        }

        if (!placeMissing(level, missing, generated, formation)) {
            restoreToAe(grid, extractedFromAe, source);
            restorePlayer(player, playerBefore);
            controller.setActionStatus(FactoryControllerBlockEntity.STATUS_PLACEMENT_FAILED, 0);
            return;
        }

        refreshFactory(level, controller, formation);
        controller.setActionStatus(FactoryControllerBlockEntity.STATUS_PLACED, 0);
    }

    private record BuildMaterials(Map<AEItemKey, Long> network, Map<AEItemKey, Long> player,
            Map<AEItemKey, Long> missing) {}

    private static BuildMaterials measureMaterials(Map<ResourceLocation, Integer> required, Player player,
            MEStorage storage, IActionSource source) {
        var network = new LinkedHashMap<AEItemKey, Long>();
        var inventory = new LinkedHashMap<AEItemKey, Long>();
        var missing = new LinkedHashMap<AEItemKey, Long>();
        for (var entry : required.entrySet()) {
            var sample = new ItemStack(BuiltInRegistries.BLOCK.get(entry.getKey()));
            var key = AEItemKey.of(sample);
            long amount = entry.getValue();
            long fromAe = storage == null ? 0 : Math.clamp(storage.extract(key, amount, Actionable.SIMULATE, source), 0, amount);
            if (fromAe > 0) network.put(key, fromAe);
            long fromPlayer = amount - fromAe;
            if (fromPlayer > 0) {
                inventory.put(key, fromPlayer);
                long shortage = fromPlayer - countInPlayer(player, sample);
                if (shortage > 0) missing.put(key, shortage);
            }
        }
        return new BuildMaterials(network, inventory, missing);
    }

    private static void reportMaterialShortage(FactoryControllerBlockEntity controller, Player player, Map<AEItemKey, Long> missing) {
        if (missing.isEmpty()) {
            controller.setActionStatus(FactoryControllerBlockEntity.STATUS_PLACEMENT_FAILED, 0);
            return;
        }
        var items = Component.empty();
        long total = 0;
        for (var entry : missing.entrySet()) {
            if (total > 0) items.append(Component.translatable("gui.ae2mm.factory.upgrades.material_separator"));
            long count = entry.getValue();
            items.append(entry.getKey().getDisplayName()).append(" \u00d7" + count);
            total += count;
        }
        controller.setActionStatus(FactoryControllerBlockEntity.STATUS_MATERIALS, safeInt(total));
        player.displayClientMessage(Component.translatable("gui.ae2mm.factory.build_missing_materials", items)
                .withStyle(ChatFormatting.RED), false);
    }

    private static void refreshFactory(ServerLevel level, FactoryControllerBlockEntity controller,
            FactoryFormation formation) {
        FactoryStructures.confirmPlacement(controller, formation);
    }

    public static void dismantle(FactoryControllerBlockEntity controller, Player player) {
        if (!(controller.getLevel() instanceof ServerLevel level) || !controller.isFormed()) {
            controller.setActionStatus(FactoryControllerBlockEntity.STATUS_NOT_FORMED, 0);
            return;
        }
        FactoryFormation formation = controller.formation();
        var structure = FactoryStructure.definition();
        var view = FactoryStructures.view(level);
        if (formation == null || !structure.matches(view, formation)) {
            FactoryStructures.refresh(controller);
            controller.setActionStatus(FactoryControllerBlockEntity.STATUS_NOT_FORMED, 0);
            return;
        }

        List<ItemStack> recovered = new ArrayList<>();
        Map<BlockPos, List<ItemStack>> recoveredByBlock = new LinkedHashMap<>();
        List<BlockPos> removable = new ArrayList<>();
        List<BlockPos> generated = new ArrayList<>();
        var positions = new ArrayList<BlockPos>();
        for (var cell : structure.cells()) {
            if (!cell.block().equals(FactoryStructure.CONTROLLER)) positions.add(formation.position(cell.offset()));
        }
        for (var offset : structure.optionalPatternOffsets()) {
            var pos = formation.position(offset);
            if (FactoryStructure.PATTERN.equals(view.block(pos))) positions.add(pos);
        }
        for (BlockPos pos : positions) {
            if (!level.mayInteract(player, pos)) {
                controller.setActionStatus(FactoryControllerBlockEntity.STATUS_PLACEMENT_FAILED, 0);
                return;
            }
            // The owning machine removes its generated block in Mekanism's removal hook.
            if (FactoryStructure.BOUNDING.equals(view.block(pos))) { generated.add(pos); continue; }
            BlockState state = level.getBlockState(pos);
            BlockEntity blockEntity = level.getBlockEntity(pos);
            List<ItemStack> cellRecovered = new ArrayList<>();
            if (blockEntity instanceof FactoryPatternBlockEntity pattern) {
                for (int slot = 0; slot < pattern.getContainerSize(); slot++) {
                    ItemStack stack = pattern.getItem(slot).copy();
                    if (!stack.isEmpty()) cellRecovered.add(stack);
                }
            }
            List<ItemStack> drops = Block.getDrops(state, level, pos, blockEntity, player, player.getMainHandItem());
            if (drops.isEmpty()) {
                Item item = state.getBlock().asItem();
                if (item != net.minecraft.world.item.Items.AIR) drops = List.of(new ItemStack(item));
            }
            cellRecovered.addAll(drops);
            recoveredByBlock.put(pos, cellRecovered);
            recovered.addAll(cellRecovered);
            removable.add(pos);
        }

        IGrid grid = controller.aeGrid();
        IActionSource source = IActionSource.ofPlayer(player);
        Map<AEItemKey, Long> aeRemaining = new LinkedHashMap<>(countByKey(recovered));
        if (grid != null) {
            for (var entry : new LinkedHashMap<>(aeRemaining).entrySet()) {
                long inserted = grid.getStorageService().getInventory().insert(
                        entry.getKey(), entry.getValue(), Actionable.SIMULATE, source);
                inserted = Math.min(entry.getValue(), Math.max(0, inserted));
                if (inserted >= entry.getValue()) aeRemaining.remove(entry.getKey());
                else aeRemaining.put(entry.getKey(), entry.getValue() - inserted);
            }
        }
        if (!canFitInPlayer(player, aeRemaining)) {
            controller.setActionStatus(FactoryControllerBlockEntity.STATUS_RETURN_FULL, recovered.size());
            return;
        }

        List<ItemStack> owned = new ArrayList<>();
        int removed = 0;
        try {
            removed = com.appliedmoremachines.structure.StructureDismantle.remove(level, removable, generated,
                    entity -> entity instanceof FactoryPatternBlockEntity,
                    pos -> owned.addAll(recoveredByBlock.get(pos)), owned::add);
        } finally {
            var remainder = countByKey(owned);
            if (grid != null) remainder.replaceAll((key, amount) -> amount - Math.clamp(
                    grid.getStorageService().getInventory().insert(key, amount, Actionable.MODULATE, source), 0, amount));
            remainder.values().removeIf(amount -> amount == 0);
            if (!insertRemainingIntoPlayer(player, remainder)) {
                var slots = playerSlots(player);
                remainder.replaceAll((key, amount) -> amount - insertAmount(slots, key.getReadOnlyStack(), amount));
                restorePlayer(player, slots);
                remainder.values().removeIf(amount -> amount == 0);
                controller.multiplicationUpgrade().retain(remainder);
            }
        }
        var processor = controller.processor();
        if (processor != null) processor.clearTierPayments();
        for (FactoryControllerBlockEntity member : FactoryUpgradeCards.controllers(controller)) {
            FactoryStructures.refresh(member);
        }
        if (level.getBlockEntity(formation.position(FactoryStructure.definition().controllerOffsets().get(1)))
                instanceof FactoryControllerBlockEntity second) {
            FactoryStructures.refresh(second);
        }
        controller.setActionStatus(removed == removable.size() ? FactoryControllerBlockEntity.STATUS_DISMANTLED
                : FactoryControllerBlockEntity.STATUS_PLACEMENT_FAILED, removed);
    }

    private static long countInPlayer(Player player, ItemStack sample) {
        long total = 0;
        Inventory inventory = player.getInventory();
        for (int slot : PLAYER_SLOTS) {
            ItemStack stack = inventory.getItem(slot);
            if (ItemStack.isSameItemSameComponents(stack, sample)) total += stack.getCount();
        }
        return total;
    }

    private static int takeFromPlayer(Player player, ItemStack sample, int amount) {
        Inventory inventory = player.getInventory();
        int remaining = amount;
        for (int slot : PLAYER_SLOTS) {
            ItemStack stack = inventory.getItem(slot);
            if (remaining <= 0) break;
            if (!ItemStack.isSameItemSameComponents(stack, sample)) continue;
            int taken = Math.min(remaining, stack.getCount());
            stack.shrink(taken);
            if (stack.isEmpty()) inventory.setItem(slot, ItemStack.EMPTY);
            remaining -= taken;
        }
        inventory.setChanged();
        return amount - remaining;
    }

    private static boolean canFitInPlayer(Player player, Map<AEItemKey, Long> items) {
        List<ItemStack> slots = playerSlots(player);
        for (var entry : items.entrySet()) {
            long remaining = entry.getValue();
            if (remaining <= 0) continue;
            if (!insertInto(slots, entry.getKey().getReadOnlyStack(), remaining)) return false;
        }
        return true;
    }

    private static boolean insertRemainingIntoPlayer(Player player, Map<AEItemKey, Long> items) {
        Inventory inventory = player.getInventory();
        List<ItemStack> slots = playerSlots(player);
        for (var entry : items.entrySet()) {
            if (entry.getValue() <= 0) continue;
            if (!insertInto(slots, entry.getKey().getReadOnlyStack(), entry.getValue())) return false;
        }
        for (int index = 0; index < slots.size(); index++) inventory.setItem(PLAYER_SLOTS[index], slots.get(index));
        inventory.setChanged();
        return true;
    }

    private static List<ItemStack> playerSlots(Player player) {
        List<ItemStack> slots = new ArrayList<>(PLAYER_SLOTS.length);
        for (int slot : PLAYER_SLOTS) slots.add(player.getInventory().getItem(slot).copy());
        return slots;
    }

    private static void restorePlayer(Player player, List<ItemStack> snapshot) {
        for (int index = 0; index < snapshot.size(); index++) {
            player.getInventory().setItem(PLAYER_SLOTS[index], snapshot.get(index).copy());
        }
        player.getInventory().setChanged();
    }

    private static boolean insertInto(List<ItemStack> slots, ItemStack sample, long amount) {
        return insertAmount(slots, sample, amount) == amount;
    }

    private static long insertAmount(List<ItemStack> slots, ItemStack sample, long amount) {
        long remaining = amount;
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            for (int index = 0; index < slots.size() && remaining > 0; index++) {
                ItemStack existing = slots.get(index);
                if (pass == 0 && (existing.isEmpty()
                        || !ItemStack.isSameItemSameComponents(existing, sample))) continue;
                if (pass == 1 && !existing.isEmpty()) continue;
                int limit = Math.min(sample.getMaxStackSize(), 64);
                int current = existing.isEmpty() ? 0 : existing.getCount();
                int inserted = (int) Math.min(remaining, Math.max(0, limit - current));
                if (inserted <= 0) continue;
                slots.set(index, sample.copyWithCount(current + inserted));
                remaining -= inserted;
            }
        }
        return amount - remaining;
    }

    private static Map<AEItemKey, Long> countByKey(List<ItemStack> stacks) {
        Map<AEItemKey, Long> counts = new LinkedHashMap<>();
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) continue;
            counts.merge(AEItemKey.of(stack), (long) stack.getCount(), Long::sum);
        }
        return counts;
    }

    private static void restoreToAe(IGrid grid, Map<AEItemKey, Long> items, IActionSource source) {
        if (grid == null) return;
        for (var entry : items.entrySet()) {
            grid.getStorageService().getInventory().insert(entry.getKey(), entry.getValue(), Actionable.MODULATE, source);
        }
    }

    private static boolean placeMissing(ServerLevel level, List<MissingCell> missing, List<BlockPos> generated,
            FactoryFormation formation) {
        return placeMissing(level, missing, generated, formation,
                () -> FactoryStructure.definition().matches(FactoryStructures.view(level), formation));
    }

    private static boolean placeMissing(ServerLevel level, List<MissingCell> missing, List<BlockPos> generated,
            FactoryFormation formation, java.util.function.BooleanSupplier validate) {
        List<BlockPos> placed = new ArrayList<>();
        List<BlockPos> placedBounding = new ArrayList<>();
        try {
            // Preserve blueprint states while the support blocks and their neighbors are still being assembled.
            int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (MissingCell cell : missing) {
                if (!level.getBlockState(cell.pos()).isAir()) return false;
                placed.add(cell.pos());
                if (!level.setBlock(cell.pos(), cell.state(), flags)) return false;
            }
            for (var pos : generated) {
                if (!level.getBlockState(pos).isAir()) return false;
                placed.add(pos);
                placedBounding.add(pos);
                if (!MekanismFactoryRecipes.placeBoundingAbove(level, pos.below())) return false;
            }
            for (MissingCell cell : missing) {
                var actual = level.getBlockState(cell.pos());
                if (actual.getBlock() != cell.state().getBlock()) return false;
                if (actual != cell.state() && !level.setBlock(cell.pos(), cell.state(), flags)) return false;
            }
            if (!validate.getAsBoolean()) return false;
            placed.clear();
            placedBounding.clear();
            return true;
        } catch (RuntimeException ex) {
            AppliedMoreMachines.LOGGER.warn("Could not complete factory placement at {}", formation.origin(), ex);
            return false;
        } finally {
            // Mekanism removes the parent when its linked auxiliary block is removed.
            for (var pos : placedBounding) MekanismFactoryRecipes.unlinkBoundingOnRollback(level, pos);
            rollbackPlacement(level, placed);
        }
    }

    private static void rollbackPlacement(ServerLevel level, List<BlockPos> positions) {
        for (BlockPos pos : positions.reversed()) level.setBlock(pos, Blocks.AIR.defaultBlockState(),
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static int safeInt(long value) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, value));
    }

    private record MissingCell(BlockPos pos, BlockState state) {}
}
