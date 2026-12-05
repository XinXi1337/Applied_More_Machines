package com.appliedmoremachines.integration;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;

public final class IndustrialForegoingAddons {
    private static final String BASE = "industrialforegoing";
    public static final String LEGACY = "ifeu";
    public static final String EXTRA = "industrialforegoingextra";

    public static boolean isLoaded() {
        var mods = ModList.get();
        return mods != null && (mods.isLoaded(LEGACY) || mods.isLoaded(EXTRA));
    }

    public static boolean machineAddonsLoaded() {
        var mods = ModList.get();
        return mods != null && (mods.isLoaded(BASE) || isLoaded());
    }

    public static int machineTier(ResourceLocation id, String kind) {
        if (!BASE.equals(id.getNamespace())) return tier(id, kind, 3);
        String path = id.getPath();
        if (path.equals(kind + "_addon_tier_1")) return 1;
        if (path.equals(kind + "_addon_tier_2")) return 2;
        return 0;
    }

    public static int tier(ResourceLocation id, String kind, int minimum) {
        if (!LEGACY.equals(id.getNamespace()) && !EXTRA.equals(id.getNamespace())) return 0;
        String prefix = kind + "_addon_";
        String path = id.getPath();
        if (path.length() != prefix.length() + 1 || !path.startsWith(prefix)) return 0;
        int tier = path.charAt(prefix.length()) - '0';
        return tier >= minimum && tier <= 6 ? tier : 0;
    }

    private IndustrialForegoingAddons() {}
}
