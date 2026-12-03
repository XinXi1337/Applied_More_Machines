package com.appliedmoremachines.power;

import java.util.UUID;
import java.util.function.LongUnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public final class EnergyHubData extends SavedData {
    public static final long CAPACITY = 256_000_000L;
    private static final SavedData.Factory<EnergyHubData> FACTORY = new SavedData.Factory<>(EnergyHubData::new, EnergyHubData::load);
    private GlobalPos owner;
    private long stored;
    private long overflow;
    private boolean transferring;
    private final EnergyHubDyson dyson = new EnergyHubDyson();

    public static EnergyHubData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "ae2mm_energy_hub");
    }

    public static EnergyHubData get(ServerLevel level, UUID player) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "ae2mm_energy_hub_" + player);
    }

    public void migrateLegacy(ServerLevel level, BlockPos pos) {
        var legacy = get(level);
        if (!legacy.owns(level, pos) || !vacant() && !owns(level, pos)) return;
        if (vacant()) owner = legacy.owner;
        long accepted = storeGenerated(legacy.stored, EnergyHubUpgrades.MAX_CAPACITY);
        keepOverflow(legacy.stored - accepted);
        keepOverflow(legacy.overflow);
        dyson.load(legacy.dyson.save());
        legacy.stored = legacy.overflow = 0;
        legacy.dyson.load(new CompoundTag());
        legacy.release(level, pos);
        setDirty();
    }

    public boolean vacant() { return owner == null; }
    public boolean owns(ServerLevel level, BlockPos pos) { return GlobalPos.of(level.dimension(), pos).equals(owner); }
    public boolean claim(ServerLevel level, BlockPos pos) {
        if (!vacant()) return owns(level, pos);
        owner = GlobalPos.of(level.dimension(), pos.immutable());
        setDirty();
        return true;
    }

    public void release(ServerLevel level, BlockPos pos) {
        if (!owns(level, pos)) return;
        owner = null;
        setDirty();
    }

    public long stored() { return stored; }
    public EnergyHubDyson dyson() { return dyson; }

    public void keepOverflow(long amount) {
        if (amount <= 0) return;
        overflow += Math.min(amount, Long.MAX_VALUE - overflow);
        setDirty();
    }

    public boolean recoverOverflow(long capacity) {
        long accepted = storeGenerated(overflow, capacity);
        if (accepted > 0) overflow -= accepted;
        return overflow == 0;
    }

    public long storeGenerated(long amount, long capacity) {
        long accepted = Math.min(Math.max(0, amount), Math.max(0, capacity - stored));
        if (accepted > 0) { stored += accepted; setDirty(); }
        return accepted;
    }

    public long extract(long amount, boolean simulate) {
        if (transferring || amount <= 0) return 0;
        long accepted = Math.min(stored, amount);
        if (!simulate && accepted != 0) {
            stored -= accepted;
            setDirty();
        }
        return accepted;
    }

    public long push(LongUnaryOperator insert) {
        if (transferring || stored <= 0) return 0;
        transferring = true;
        try {
            long sent = Math.clamp(insert.applyAsLong(stored), 0, stored);
            if (sent > 0) {
                stored -= sent;
                setDirty();
            }
            return sent;
        } finally {
            transferring = false;
        }
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (owner != null) {
            tag.putString("Dimension", owner.dimension().location().toString());
            tag.putLong("Position", owner.pos().asLong());
        }
        tag.putLong("StoredFE", stored);
        if (overflow > 0) tag.putLong("OverflowFE", overflow);
        tag.putBoolean("VariableCapacity", true);
        tag.put("Dyson", dyson.save());
        return tag;
    }

    public static EnergyHubData load(CompoundTag tag, HolderLookup.Provider registries) {
        var state = new EnergyHubData();
        var dimension = ResourceLocation.tryParse(tag.getString("Dimension"));
        if (dimension != null && tag.contains("Position", net.minecraft.nbt.Tag.TAG_LONG))
            state.owner = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(tag.getLong("Position")));
        state.stored = Math.clamp(tag.getLong("StoredFE"), 0,
                tag.getBoolean("VariableCapacity") ? EnergyHubUpgrades.MAX_CAPACITY : CAPACITY);
        state.overflow = Math.max(0, tag.getLong("OverflowFE"));
        state.dyson.load(tag.getCompound("Dyson"));
        return state;
    }
}
