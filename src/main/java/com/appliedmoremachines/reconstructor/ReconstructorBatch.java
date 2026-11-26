package com.appliedmoremachines.reconstructor;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public record ReconstructorBatch(ResourceLocation recipe, ItemStack input, ItemStack output,
        int energyFe, int count, int duration) {
    public static final int MAX_PARALLEL = 64, BASE_TICKS = 20;

    public boolean matches(ItemStack material, ReconstructorRecipes.Match match) {
        return match != null && recipe.equals(match.id()) && energyFe == match.energyFe()
                && material.getCount() >= count && ItemStack.isSameItemSameComponents(input, material)
                && ItemStack.matches(output, match.output());
    }

    public static int duration(int speedSteps) {
        return BASE_TICKS * (10 - Math.clamp(speedSteps, 0, 8)) / 10;
    }

    public static int outputRoom(ItemStack present, ItemStack product) {
        return present.isEmpty() || ItemStack.isSameItemSameComponents(present, product)
                ? Math.max(0, Math.min(64, product.getMaxStackSize()) - present.getCount()) : 0;
    }

    public static int fit(ItemStack material, ItemStack present, ReconstructorRecipes.Match match, double energy) {
        return fit(material, present, match, energy, MAX_PARALLEL);
    }

    public static int fit(ItemStack material, ItemStack present, ReconstructorRecipes.Match match, double energy, int limit) {
        double fee = match.energyAe();
        if (!Double.isFinite(fee) || fee < 0) return 0;
        int count = Math.min(limit, Math.min(material.getCount(),
                outputRoom(present, match.output()) / match.output().getCount()));
        while (count > 0 && fee * count > energy) count--;
        return count;
    }
}
