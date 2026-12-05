package com.appliedmoremachines.quests;

import appeng.api.stacks.AEItemKey;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Verified material evidence and unverified order snapshots are deliberately separate. */
final class QuestDetectorHistory extends SavedData {
    record TaskKey(UUID team, long task) {}
    record Proof(AEItemKey item, long amount) {}
    private final Map<TaskKey, Proof> witnessed = new HashMap<>();
    private final Map<UUID, Map<TaskKey, Proof>> orders = new HashMap<>();

    static QuestDetectorHistory get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(QuestDetectorHistory::new, QuestDetectorHistory::load), "ae2mm_quest_detector_history");
    }

    Proof get(TaskKey key) { return witnessed.get(key); }

    void record(TaskKey key, Proof proof) {
        var old = witnessed.get(key);
        if (old != null && old.amount() >= proof.amount()) return;
        witnessed.put(key, proof);
        setDirty();
    }

    void forget(TaskKey key) {
        if (witnessed.remove(key) != null) setDirty();
    }

    void prune(UUID team, java.util.function.LongPredicate valid) {
        if (witnessed.keySet().removeIf(key -> key.team().equals(team) && !valid.test(key.task()))) setDirty();
    }

    void submit(UUID order, Map<TaskKey, Proof> proofs) {
        if (!proofs.isEmpty() && orders.putIfAbsent(order, Map.copyOf(proofs)) == null) setDirty();
    }

    Map<TaskKey, Proof> finish(UUID order) {
        var result = orders.remove(order);
        if (result == null) return Map.of();
        setDirty();
        return result;
    }

    private static void read(ListTag list, HolderLookup.Provider lookup, Map<TaskKey, Proof> target) {
        for (int i = 0; i < list.size(); i++) {
            var tag = list.getCompound(i);
            if (!tag.hasUUID("Team") || tag.getLong("Amount") <= 0) continue;
            var item = AEItemKey.fromTag(lookup, tag.getCompound("Item"));
            if (item != null) target.put(new TaskKey(tag.getUUID("Team"), tag.getLong("Task")), new Proof(item, tag.getLong("Amount")));
        }
    }

    private static ListTag write(Map<TaskKey, Proof> source, HolderLookup.Provider lookup) {
        var list = new ListTag();
        source.forEach((key, proof) -> {
            var tag = new CompoundTag();
            tag.putUUID("Team", key.team()); tag.putLong("Task", key.task());
            tag.put("Item", proof.item().toTag(lookup)); tag.putLong("Amount", proof.amount());
            list.add(tag);
        });
        return list;
    }

    private static QuestDetectorHistory load(CompoundTag tag, HolderLookup.Provider lookup) {
        var history = new QuestDetectorHistory();
        read(tag.getList("Witnessed", 10), lookup, history.witnessed);
        var orders = tag.getList("Orders", 10);
        for (int i = 0; i < orders.size(); i++) {
            var entry = orders.getCompound(i);
            if (!entry.hasUUID("Order")) continue;
            var snapshot = new HashMap<TaskKey, Proof>();
            read(entry.getList("Proofs", 10), lookup, snapshot);
            if (!snapshot.isEmpty()) history.orders.put(entry.getUUID("Order"), snapshot);
        }
        return history;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.put("Witnessed", write(witnessed, lookup));
        var list = new ListTag();
        orders.forEach((id, proofs) -> {
            var entry = new CompoundTag();
            entry.putUUID("Order", id); entry.put("Proofs", write(proofs, lookup)); list.add(entry);
        });
        tag.put("Orders", list);
        return tag;
    }
}
