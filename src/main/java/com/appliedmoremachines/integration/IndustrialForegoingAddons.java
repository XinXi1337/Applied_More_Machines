package com.appliedmoremachines.integration;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;

public final class IndustrialForegoingAddons {
    public static final String LEGACY = "ifeu";
    public static final String EXTRA = "industrialforegoingextra";

    public static boolean isLoaded() {
        var mods = ModList.get();
        return mods != null && (mods.isLoaded(LEGACY) || mods.isLoaded(EXTRA));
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
