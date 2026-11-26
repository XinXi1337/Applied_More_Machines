package com.appliedmoremachines.processing;

import com.appliedmoremachines.integration.MysticalSeedRecipes;
import java.util.Collection;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

/** Common entry point: the optional bridge is only invoked when Mystical Agriculture is loaded. */
public final class SeedRecipes {
    private static final WeakHashMap<RecipeManager, Cache> CACHES = new WeakHashMap<>();

    private SeedRecipes() {}

    public static synchronized void invalidate() {
        CACHES.clear();
    }

    public static synchronized List<SeedRecipe> get(Level level) {
        if (!ModList.get().isLoaded("mysticalagriculture")) {
            return List.of();
        }
        RecipeManager manager = level.getRecipeManager();
        Collection<RecipeHolder<?>> loaded = manager.getRecipes();
        Cache cache = CACHES.get(manager);
        if (cache == null || cache.loaded != loaded) {
            var catalog = MachineProcessingRecipes.forMachine(level, "altar");
            var recipes = new java.util.ArrayList<SeedRecipe>();
            for (var holder : catalog.additions()) {
                var rule = holder.value();
                var ingredients = rule.itemInputs();
                var list = net.minecraft.core.NonNullList.<net.minecraft.world.item.crafting.Ingredient>create();
                list.addAll(ingredients);
                var source = new net.minecraft.world.item.crafting.ShapelessRecipe("",
                        net.minecraft.world.item.crafting.CraftingBookCategory.MISC, rule.getResultItem(level.registryAccess()), list);
                var recipe = new SeedRecipe(holder.id(), source, ingredients, ingredients.size(), 1);
                recipes.add(new SeedRecipe(recipe.id(), source, ingredients, recipe.width(), recipe.height(), recipe.quantities(),
                        recipe.displayCells(), rule.energy() < 0 ? InfusionTiming.AE_PER_CRAFT : rule.energy()));
            }
            for (var recipe : MysticalSeedRecipes.read(level)) if (catalog.allows(recipe.id()))
                recipes.add(new SeedRecipe(recipe.id(), recipe.source(), recipe.ingredients(), recipe.width(), recipe.height(),
                        recipe.quantities(), recipe.displayCells(), catalog.energy(recipe.id(), recipe.energy())));
            cache = new Cache(loaded, List.copyOf(recipes));
            CACHES.put(manager, cache);
        }
        return cache.recipes;
    }

    private record Cache(Collection<RecipeHolder<?>> loaded, List<SeedRecipe> recipes) {}
}
