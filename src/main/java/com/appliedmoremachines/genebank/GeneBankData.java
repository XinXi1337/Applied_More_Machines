package com.appliedmoremachines.genebank;

import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public final class GeneBankData extends SavedData {
    private static final Factory<GeneBankData> FACTORY = new Factory<>(GeneBankData::new, GeneBankData::load);
    private final long[] points = new long[GeneBankTraits.COUNT];

    public static GeneBankData get(ServerLevel level, UUID owner) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "ae2mm_gene_bank_" + owner);
    }

    public long points(int index) { return points[index]; }

    public void add(int index, long amount) {
        points[index] += Math.min(amount, Long.MAX_VALUE - points[index]);
        setDirty();
    }

    public void spend(int index, long amount) {
        points[index] -= amount;
        setDirty();
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putLongArray("Points", points);
        return tag;
    }

    public static GeneBankData load(CompoundTag tag, HolderLookup.Provider lookup) {
        var data = new GeneBankData();
        var saved = tag.getLongArray("Points");
        for (int i = 0; i < Math.min(saved.length, data.points.length); i++) data.points[i] = Math.max(0, saved[i]);
        return data;
    }
}
