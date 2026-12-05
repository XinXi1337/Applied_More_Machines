package com.appliedmoremachines.quests;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.MEStorage;
import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.QuestDetectorBlockEntity;
import com.appliedmoremachines.protection.ProtectionStorage;
import dev.ftb.mods.ftbquests.events.ClaimRewardEvent;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.loot.WeightedReward;
import dev.ftb.mods.ftbquests.quest.reward.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Plan one player's claimable quest rewards before writing to any live inventory. */
final class QuestDetectorRewards {
    private QuestDetectorRewards() {}

    static boolean supports(Reward reward) {
        var type = reward.getClass();
        return type == ItemReward.class || type == RandomReward.class || type == LootReward.class
                || type == AllTableReward.class || nonItems(reward);
    }

    private static boolean nonItems(Reward reward) {
        var type = reward.getClass();
        return type == XPReward.class || type == XPLevelsReward.class || type == AdvancementReward.class
                || type == StageReward.class || type == CurrencyReward.class || type == ToastReward.class;
    }

    static void claim(QuestDetectorBlockEntity machine, MEStorage storage, TeamData data, Quest quest,
            UUID recipient, ServerPlayer player, boolean shared) {
        if (!data.isCompleted(quest) || data.isLocked()) return;
        var plans = new ArrayList<Planned>();
        var items = new LinkedHashMap<AEItemKey, Long>();
        var random = player != null ? player.getRandom() : machine.getLevel().getRandom();
        for (var reward : quest.getRewards()) {
            if (!supports(reward) || reward.isTeamReward() && !shared || !data.isRewardReadyToClaim(recipient, reward)) continue;
            if (player != null && ClaimRewardEvent.Pre.EVENT.invoker().onClaim(reward, player).isFalse()) continue;
            var stacks = new ArrayList<ItemStack>();
            var effects = new ArrayList<Reward>();
            if (!prepare(machine, reward, random, recipient, player, stacks, effects, 0)) continue;
            for (var stack : stacks) {
                var key = AEItemKey.of(stack);
                if (key != null && stack.getCount() > 0) items.merge(key, (long) stack.getCount(), Math::addExact);
            }
            plans.add(new Planned(reward, effects, !stacks.isEmpty()));
        }
        if (plans.isEmpty()) return;
        Inventory inventory = player == null ? null : player.getInventory();
        IActionSource source = player == null ? IActionSource.ofMachine(machine) : IActionSource.ofPlayer(player);
        if (!items.isEmpty() && !deliver(storage, inventory, items, source)) return;
        for (var plan : plans) {
            boolean granted = plan.hadItems || plan.effects.isEmpty();
            for (var effect : plan.effects) {
                try {
                    granted |= effect.claim(player, false);
                } catch (RuntimeException failure) {
                    AppliedMoreMachines.LOGGER.warn("Could not apply quest reward effect {}", effect.getId(), failure);
                }
            }
            if (granted) data.markRewardAsClaimed(recipient, plan.reward, System.currentTimeMillis());
        }
    }

    private static boolean prepare(QuestDetectorBlockEntity machine, Reward reward, RandomSource random, UUID recipient,
            ServerPlayer player, List<ItemStack> stacks, List<Reward> effects, int depth) {
        if (depth >= 8 || !supports(reward)) return false;
        if (reward instanceof ItemReward item) {
            if (!(item instanceof QuestDetectorItemRewardAccess access) || access.ae2mm$onlyOne()
                    && (player == null || player.getInventory().contains(item.getItem()))) return false;
            int bonus = access.ae2mm$randomBonus();
            if (bonus < 0 || bonus == Integer.MAX_VALUE) return false;
            long quantity = (long) item.getCount() + random.nextInt(bonus + 1);
            if (quantity <= 0 || quantity > Integer.MAX_VALUE || item.getItem().isEmpty()) return false;
            var stack = item.getItem().copyWithCount((int) quantity);
            var level = (net.minecraft.server.level.ServerLevel) machine.getLevel();
            if (ClaimRewardEvent.GrantItem.EVENT.invoker().onClaimItem(player, recipient, level, machine, stack).isFalse()) return false;
            stacks.add(stack);
            return true;
        }
        if (reward instanceof RandomReward roll) {
            var table = roll.getTable();
            if (table == null) return false;
            // A valid loot roll can return nothing. That still counts as a completed claim.
            for (WeightedReward entry : draw(roll, table, random)) {
                if (!prepare(machine, entry.getReward(), random, recipient, player, stacks, effects, depth + 1)) return false;
            }
            return true;
        }
        return player != null && effects.add(reward);
    }

    static java.util.Collection<WeightedReward> draw(RandomReward reward,
            dev.ftb.mods.ftbquests.quest.loot.RewardTable table, RandomSource random) {
        return reward instanceof AllTableReward ? table.getWeightedRewards()
                : table.generateWeightedRandomRewards(random, 1, reward instanceof LootReward);
    }

    static boolean deliver(MEStorage storage, Inventory inventory, Map<AEItemKey, Long> items, IActionSource source) {
        var slots = inventory == null ? new ArrayList<ItemStack>() : new ArrayList<>(inventory.items.stream().map(ItemStack::copy).toList());
        var moves = new ArrayList<Move>();
        // Isolated cell clones account for shared type and byte limits across the entire reward batch.
        // Unknown providers cannot promise a batch reservation and may void simulated successes.
        var cells = ProtectionStorage.cells(storage);
        var intoMe = new LinkedHashMap<AEItemKey, Long>();
        for (var entry : items.entrySet()) {
            var key = entry.getKey();
            long remaining = entry.getValue();
            for (var cell : cells) {
                long allowed = Math.clamp(cell.live().insert(key, remaining, Actionable.SIMULATE, source), 0, remaining);
                if (allowed == 0) continue;
                long held = cell.copy().insert(key, allowed, Actionable.MODULATE, source);
                if (held > 0) {
                    moves.add(new Move(cell.live(), key, held));
                    intoMe.merge(key, held, Long::sum);
                    remaining -= held;
                }
                if (remaining == 0) break;
            }
            if (!fitBackpack(slots, inventory == null ? 0 : inventory.getMaxStackSize(), key, remaining)) return false;
        }
        var written = new ArrayList<Move>();
        try {
            for (var move : moves) {
                long inserted = Math.clamp(move.storage.insert(move.key, move.amount, Actionable.MODULATE, source), 0, move.amount);
                if (inserted > 0) written.add(new Move(move.storage, move.key, inserted));
                if (inserted != move.amount) throw new IllegalStateException("Reserved reward cell rejected part of its insertion");
            }
        } catch (RuntimeException failure) {
            for (int i = written.size() - 1; i >= 0; i--) {
                var move = written.get(i);
                try {
                    if (move.storage.extract(move.key, move.amount, Actionable.MODULATE, source) != move.amount)
                        AppliedMoreMachines.LOGGER.error("Could not undo an unexpected partial quest reward delivery");
                } catch (RuntimeException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
            }
            AppliedMoreMachines.LOGGER.warn("Quest reward storage changed during delivery", failure);
            return false;
        }
        if (inventory != null) {
            for (int i = 0; i < slots.size(); i++) {
                if (!ItemStack.matches(inventory.items.get(i), slots.get(i))) inventory.setItem(i, slots.get(i));
            }
            inventory.setChanged();
        }
        intoMe.keySet().forEach(key -> QuestDetectorSignals.received(storage, key));
        return true;
    }

    static boolean fitBackpack(List<ItemStack> slots, int limit, AEItemKey key, long amount) {
        int stackLimit = Math.min(limit, key.getReadOnlyStack().getMaxStackSize());
        for (int i = 0; i < slots.size() && amount > 0; i++) {
            var stack = slots.get(i);
            if (!key.matches(stack)) continue;
            int part = (int) Math.min(amount, Math.max(0, stackLimit - stack.getCount()));
            stack.grow(part);
            amount -= part;
        }
        for (int i = 0; i < slots.size() && amount > 0; i++) {
            if (!slots.get(i).isEmpty()) continue;
            int part = (int) Math.min(amount, stackLimit);
            slots.set(i, key.toStack(part));
            amount -= part;
        }
        return amount == 0;
    }

    private record Planned(Reward reward, List<Reward> effects, boolean hadItems) {}
    private record Move(MEStorage storage, AEItemKey key, long amount) {}
}
