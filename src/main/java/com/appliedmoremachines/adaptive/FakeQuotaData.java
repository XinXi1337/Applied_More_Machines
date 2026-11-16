package com.appliedmoremachines.adaptive;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Completed batches and in-flight reservations share one world-owned counter. */
public final class FakeQuotaData extends SavedData {
    private final Map<String, Integer> used = new LinkedHashMap<>();

    public static FakeQuotaData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(FakeQuotaData::new, FakeQuotaData::load), "ae2mm_fake_quotas");
    }

    public static String key(FakeTier tier, ResourceLocation recipe) { return tier.id + "/" + recipe; }

    public int remaining(FakeTier tier, ResourceLocation recipe) {
        return tier.limit == 0 ? Integer.MAX_VALUE : Math.max(0, tier.limit - used.getOrDefault(key(tier, recipe), 0));
    }

    public boolean reserve(FakeTier tier, ResourceLocation recipe, int copies) {
        if (copies <= 0 || copies > remaining(tier, recipe)) return false;
        if (tier.limit != 0) {
            used.merge(key(tier, recipe), copies, Math::addExact);
            setDirty();
        }
        return true;
    }

    public void release(String key, int copies) {
        if (key.isEmpty() || copies <= 0) return;
        int count = used.getOrDefault(key, 0);
        if (count == 0) return;
        if (count <= copies) used.remove(key);
        else used.put(key, count - copies);
        setDirty();
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        var counts = new CompoundTag();
        used.forEach(counts::putInt);
        tag.put("Counts", counts);
        return tag;
    }

    public static FakeQuotaData load(CompoundTag tag, HolderLookup.Provider lookup) {
        var result = new FakeQuotaData();
        var counts = tag.getCompound("Counts");
        for (String key : counts.getAllKeys()) {
            int count = counts.getInt(key);
            if (count > 0) result.used.put(key, count);
        }
        return result;
    }
}
