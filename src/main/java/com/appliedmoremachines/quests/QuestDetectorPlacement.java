package com.appliedmoremachines.quests;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

public final class QuestDetectorPlacement extends SavedData {
    private long sequence;

    private static QuestDetectorPlacement load(CompoundTag tag, HolderLookup.Provider lookup) {
        var data = new QuestDetectorPlacement();
        data.sequence = Math.max(0, tag.getLong("Sequence"));
        return data;
    }

    public static long next(MinecraftServer server) {
        var data = server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(QuestDetectorPlacement::new, QuestDetectorPlacement::load), "ae2mm_quest_detector_placement");
        if (data.sequence < Long.MAX_VALUE) data.sequence++;
        data.setDirty();
        return data.sequence;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putLong("Sequence", sequence);
        return tag;
    }
}
