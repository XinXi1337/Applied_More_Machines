package com.appliedmoremachines.world;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

final class WorldWaterSeeds {
    private WorldWaterSeeds() {}

    static void collect(List<WorldRecipes.Entry> entries) {
        try {
            var seedClass = Class.forName("io.github.lounode.ae2cs.common.item.CrystalSeedItem", false, WorldWaterSeeds.class.getClassLoader());
            var growthTicks = seedClass.getMethod("getOvergrowTick");
            var grow = seedClass.getMethod("grow", ItemStack.class, int.class);
            for (var item : BuiltInRegistries.ITEM) {
                if (!seedClass.isInstance(item)) continue;
                var id = BuiltInRegistries.ITEM.getKey(item);
                if (!id.getNamespace().equals("ae2cs")) continue;
                var input = new ItemStack(item);
                if (!(grow.invoke(null, input.copy(), growthTicks.invoke(item)) instanceof ItemStack result)
                        || result.isEmpty() || result.is(item)) continue;
                entries.add(new WorldRecipes.Entry("ae2mm:soak/" + id.getPath(), WorldRecipes.Kind.WATER,
                        List.of(WorldRecipes.Need.of(Ingredient.of(input))), List.of(result), null, 0));
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // The optional mod has no compatible water-growth API.
        }
    }
}
