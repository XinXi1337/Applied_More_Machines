package com.appliedmoremachines.tower;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public final class TowerOrders extends SavedData {
    private final Map<String,TowerProcessor> towers = new LinkedHashMap<>();
    private final Set<UUID> canceled = new HashSet<>();

    public static TowerOrders get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(TowerOrders::new, TowerOrders::load),
                "ae2mm_immersive_tower_orders");
    }
    public TowerProcessor at(ServerLevel level, BlockPos pos) {
        return towers.computeIfAbsent(level.dimension().location()+"/"+pos.asLong(), key -> new TowerProcessor(this));
    }
    public boolean canceled(UUID job) { return canceled.contains(job); }
    public void cancel(UUID job) {
        if (towers.values().stream().anyMatch(t -> t.contains(job)) && canceled.add(job)) setDirty();
    }
    void prune() {
        if (canceled.removeIf(job -> towers.values().stream().noneMatch(t -> t.contains(job)))) setDirty();
    }
    static TowerOrders load(CompoundTag tag, HolderLookup.Provider registries) {
        var result=new TowerOrders();
        for (var row:tag.getList("Towers",Tag.TAG_COMPOUND)) if (row instanceof CompoundTag entry) {
            var tower=new TowerProcessor(result);
            tower.load(entry);
            result.towers.put(entry.getString("Position"),tower);
        }
        for (var row:tag.getList("Canceled",Tag.TAG_COMPOUND)) if (row instanceof CompoundTag entry && entry.hasUUID("Job"))
            result.canceled.add(entry.getUUID("Job"));
        return result;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var entries=new ListTag();
        towers.forEach((pos,tower) -> {
            if (!tower.hasWork()) return;
            var entry=tower.save();
            entry.putString("Position",pos);
            entries.add(entry);
        });
        tag.put("Towers",entries);
        var jobs=new ListTag();
        canceled.forEach(job -> { var entry=new CompoundTag(); entry.putUUID("Job",job); jobs.add(entry); });
        tag.put("Canceled",jobs);
        return tag;
    }
}
