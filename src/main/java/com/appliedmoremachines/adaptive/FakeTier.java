package com.appliedmoremachines.adaptive;

import net.minecraft.ChatFormatting;

public enum FakeTier {
    FLAWED("ae_flawed_fake", 256000, 1, 1024, ChatFormatting.GRAY),
    PERFECT("ae_perfect_fake", 512000, 2, 8192, ChatFormatting.GOLD),
    REAL("ae_real", 1000000, 8, 0, ChatFormatting.LIGHT_PURPLE);

    public final String id;
    public final int energy, parallel, limit;
    public final ChatFormatting color;

    FakeTier(String id, int energy, int parallel, int limit, ChatFormatting color) {
        this.id = id;
        this.energy = energy;
        this.parallel = parallel;
        this.limit = limit;
        this.color = color;
    }

    public boolean supports(FakeTier required) { return ordinal() >= required.ordinal(); }
}
