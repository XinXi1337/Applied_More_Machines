package com.appliedmoremachines.occultism;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

public final class MysticOrders extends SavedData {
    private final Map<UUID, Integer> outstanding = new HashMap<>();
    private final Set<UUID> canceled = new HashSet<>();

    public static MysticOrders get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(MysticOrders::new, MysticOrders::load), "ae2mm_mystic_orders");
    }

    void accept(UUID job) { outstanding.merge(job, 1, Integer::sum); setDirty(); }
    void finish(UUID job) {
        if (outstanding.computeIfPresent(job, (id, count) -> count > 1 ? count - 1 : null) == null) canceled.remove(job);
        setDirty();
    }
    boolean canceled(UUID job) { return canceled.contains(job); }
    public void cancel(UUID job) { if (outstanding.containsKey(job) && canceled.add(job)) setDirty(); }

    private static MysticOrders load(CompoundTag data, HolderLookup.Provider registries) {
        var orders = new MysticOrders();
        for (var tag : data.getList("Orders", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag)tag;
            if (!row.hasUUID("Job") || row.getInt("Count") <= 0) continue;
            var job = row.getUUID("Job");
            orders.outstanding.put(job, row.getInt("Count"));
            if (row.getBoolean("Canceled")) orders.canceled.add(job);
        }
        return orders;
    }

    @Override public CompoundTag save(CompoundTag data, HolderLookup.Provider registries) {
        var rows = new ListTag();
        outstanding.forEach((job, count) -> {
            var row = new CompoundTag();
            row.putUUID("Job", job); row.putInt("Count", count); row.putBoolean("Canceled", canceled.contains(job));
            rows.add(row);
        });
        data.put("Orders", rows);
        return data;
    }
}
