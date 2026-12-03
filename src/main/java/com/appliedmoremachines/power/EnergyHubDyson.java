package com.appliedmoremachines.power;

import java.lang.reflect.Field;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.fml.ModList;

public final class EnergyHubDyson {
    public static final int EJECTORS = 2;
    public static final int RECEIVERS = 20;
    private static final int SAILS_PER_BATCH = 4 * 8;
    private static final int BEAMS_PER_BATCH = 4;
    private static final Limits DEFAULTS = new Limits(50_000_000, 6, 20, 50_000_000);
    private long beams, sails;
    private int paidTicks;
    private int paidBatches;
    private int lastLaunchBatches;

    public record Limits(long maxSails, long sailsPerBeam, long powerPerSail, long receiverRate) {
        public long maxBeams() { return Math.ceilDiv(maxSails, sailsPerBeam); }
    }

    public static Limits limits() {
        return ModList.get() != null && ModList.get().isLoaded("dysoncubeproject") ? NativeConfig.limits() : DEFAULTS;
    }

    private static final class NativeConfig {
        private static final Field[] FIELDS = fields();

        private static Field[] fields() {
            try {
                var owner = Class.forName("com.buuz135.dysoncubeproject.Config");
                return new Field[]{owner.getField("MAX_SOLAR_PANELS"), owner.getField("BEAM_TO_SOLAR_PANEL_RATIO"),
                        owner.getField("POWER_PER_SAIL"), owner.getField("RAY_RECEIVER_EXTRACT_POWER")};
            } catch (ReflectiveOperationException | LinkageError ignored) {
                return null;
            }
        }

        static Limits limits() {
            if (FIELDS != null) try {
                return new Limits(Math.max(1, FIELDS[0].getInt(null)), Math.max(1, FIELDS[1].getInt(null)),
                        Math.max(0, FIELDS[2].getInt(null)), Math.max(1, FIELDS[3].getInt(null)));
            } catch (IllegalAccessException ignored) { }
            return DEFAULTS;
        }
    }

    public boolean full(Limits limits) { return sails >= limits.maxSails(); }
    public boolean launching() { return paidTicks > 0; }
    public int lastLaunchBatches() { return lastLaunchBatches; }
    public long sails(Limits limits) { return Math.min(sails, limits.maxSails()); }

    public long output(Limits limits) {
        long supported = Math.min(sails(limits), Math.min(beams, limits.maxBeams()) * limits.sailsPerBeam());
        return Math.min(supported * limits.powerPerSail(), RECEIVERS * limits.receiverRate());
    }

    public int batchesToFinish(Limits limits) {
        if (full(limits)) return 0;
        return (int)Math.max(Math.ceilDiv(limits.maxSails() - sails, SAILS_PER_BATCH),
                Math.ceilDiv(Math.max(0, limits.maxBeams() - beams), BEAMS_PER_BATCH));
    }

    public void begin(int ticks) { begin(ticks, 1); }
    public void begin(int ticks, int batches) { paidTicks = ticks; paidBatches = lastLaunchBatches = batches; }

    public void advance(Limits limits) {
        if (paidTicks == 0 || --paidTicks != 0) return;
        long firstBeams = Math.min(limits.maxBeams(), beams + BEAMS_PER_BATCH);
        long firstSails = Math.min(Math.min(limits.maxSails(), firstBeams * limits.sailsPerBeam()), sails + SAILS_PER_BATCH);
        beams = Math.min(limits.maxBeams(), beams + (long)BEAMS_PER_BATCH * paidBatches);
        // Keep the first launch's support loss even when subsequent launches fit in one cycle.
        sails = Math.min(Math.min(limits.maxSails(), beams * limits.sailsPerBeam()), firstSails + (long)SAILS_PER_BATCH * (paidBatches - 1));
        paidBatches = 0;
    }

    public CompoundTag save() {
        var tag = new CompoundTag();
        tag.putLong("Beams", beams);
        tag.putLong("Sails", sails);
        tag.putInt("PaidTicks", paidTicks);
        if (paidTicks > 0) tag.putInt("PaidBatches", paidBatches);
        return tag;
    }

    public void load(CompoundTag tag) {
        beams = Math.clamp(tag.getLong("Beams"), 0, Integer.MAX_VALUE);
        sails = Math.clamp(tag.getLong("Sails"), 0, Integer.MAX_VALUE);
        paidTicks = Math.clamp(tag.getInt("PaidTicks"), 0, EnergyHubGeneration.BASE_TICKS);
        paidBatches = paidTicks == 0 ? 0 : Math.max(1, tag.getInt("PaidBatches"));
        lastLaunchBatches = paidBatches;
    }
}
