package com.appliedmoremachines.quests;

import appeng.api.config.Actionable;
import appeng.api.config.FuzzyMode;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import dev.ftb.mods.ftbquests.integration.item_filtering.ItemMatchingSystem;
import dev.ftb.mods.ftbquests.item.MissingItem;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.player.Inventory;

final class QuestDetectorSubmission {
    private QuestDetectorSubmission() {}

    static boolean supported(ItemTask task) {
        return !task.getQuest().canBeRepeated() && task.consumesResources() && !task.isTaskScreenOnly() && !task.isOnlyFromCrafting()
                && !task.getItemStack().isEmpty() && !(task.getItemStack().getItem() instanceof MissingItem);
    }

    static boolean eligible(TeamData data, ItemTask task) {
        if (data == null || data.isLocked() || data.isCompleted(task) || !supported(task)
                || !data.canStartTasks(task.getQuest())) return false;
        if (!task.getQuest().getRequireSequentialTasks()) return true;
        var order = task.getQuest().getTasksAsList();
        int index = order.indexOf(task);
        return index == 0 || index > 0 && data.isCompleted(order.get(index - 1));
    }

    static long submit(TeamData data, ItemTask task, MEStorage storage, KeyCounter available,
            Inventory inventory, IActionSource source, boolean requireFull) {
        if (!eligible(data, task)) return 0;
        long needed = Math.max(0, task.getMaxProgress() - data.getProgress(task));
        if (needed == 0) return 0;
        long remaining = needed;
        var me = new ArrayList<Move>();
        var backpack = new ArrayList<SlotMove>();
        var template = AEItemKey.of(task.getItemStack());
        boolean filter = ItemMatchingSystem.INSTANCE.isItemFilter(task.getItemStack());
        Iterable<? extends it.unimi.dsi.fastutil.objects.Object2LongMap.Entry<appeng.api.stacks.AEKey>> candidates =
                filter ? available : template == null ? List.of() : available.findFuzzy(template, FuzzyMode.IGNORE_ALL);
        for (var entry : candidates) {
            if (remaining == 0) break;
            if (!(entry.getKey() instanceof AEItemKey key) || entry.getLongValue() <= 0 || !task.test(key.getReadOnlyStack())) continue;
            long asked = Math.min(remaining, entry.getLongValue());
            long amount = Math.clamp(storage.extract(key, asked, Actionable.SIMULATE, source), 0, asked);
            if (amount > 0) { me.add(new Move(key, amount)); remaining -= amount; }
        }
        if (inventory != null) for (int i = 0; i < inventory.items.size() && remaining > 0; i++) {
            var stack = inventory.items.get(i);
            if (!stack.isEmpty() && task.test(stack)) {
                int amount = (int) Math.min(remaining, stack.getCount());
                backpack.add(new SlotMove(i, AEItemKey.of(stack), amount));
                remaining -= amount;
            }
        }
        if (requireFull && remaining > 0) return 0;
        long taken = 0;
        // Account for actual withdrawals even if a provider accepts less than it simulated.
        try {
            for (var move : me) {
                long actual = Math.clamp(storage.extract(move.key(), move.amount(), Actionable.MODULATE, source), 0, move.amount());
                taken += actual;
            }
            for (var move : backpack) {
                var stack = inventory.items.get(move.slot());
                if (!move.key().matches(stack)) continue;
                int amount = Math.min(move.amount(), stack.getCount());
                inventory.setItem(move.slot(), stack.copyWithCount(stack.getCount() - amount));
                taken += amount;
            }
            if (!backpack.isEmpty()) inventory.setChanged();
        } finally {
            if (taken > 0) data.addProgress(task, taken);
        }
        return taken;
    }

    private record Move(AEItemKey key, long amount) {}
    private record SlotMove(int slot, AEItemKey key, int amount) {}
}
