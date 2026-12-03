package com.appliedmoremachines.structure;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

public record MysticRitualAnimation(float travel, float scale) {
    private static final int RISE = 10, HOLD = 40, RETURN = 20, HIDDEN = 5;

    public static boolean available() {
        return ModList.get().isLoaded("occultism") && ModList.get().isLoaded("modonomicon");
    }

    public boolean visible() { return scale > .0001f; }

    public Vec3 center(Vec3 start, Vec3 end) { return start.lerp(end, travel); }

    public static MysticRitualAnimation at(double elapsed, float smallScale) {
        double time = Math.max(0, elapsed) % (RISE + HOLD + RETURN + HIDDEN);
        if (time < RISE) {
            float t = smooth((float)(time / RISE));
            return new MysticRitualAnimation(t, Mth.lerp(t, smallScale, 1));
        }
        if (time < RISE + HOLD) return new MysticRitualAnimation(1, 1);
        if (time < RISE + HOLD + RETURN) {
            float t = smooth((float)((time - RISE - HOLD) / RETURN));
            return new MysticRitualAnimation(1 - t, 1 - t);
        }
        return new MysticRitualAnimation(0, 0);
    }

    public static MysticRitualAnimation work(double time, net.minecraft.resources.ResourceLocation ritual,
            long start, long end, float smallScale) {
        if (ritual == null || end != 0 && time >= end + RETURN) return new MysticRitualAnimation(0, 0);
        if (end != 0 && time >= end) {
            float t = 1 - smooth((float)((time - end) / RETURN));
            var atEnd = work(end, ritual, start, 0, smallScale);
            return new MysticRitualAnimation(t * atEnd.travel(), t * atEnd.scale());
        }
        float t = smooth((float)Math.clamp((time - start) / RISE, 0, 1));
        return new MysticRitualAnimation(t, Mth.lerp(t, smallScale, 1));
    }

    private static float smooth(float t) { return t * t * (3 - 2 * t); }
}
