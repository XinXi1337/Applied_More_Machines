package com.appliedmoremachines;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;

public final class ColliderRecipes {
    private static final ResourceLocation TYPE = ResourceLocation.parse("oritech:particle_collision");
    private static final WeakHashMap<RecipeManager, List<Entry>> CACHE = new WeakHashMap<>();
    public record Entry(ResourceLocation id, Ingredient first, Ingredient second, int laps, List<ItemStack> results) {
        boolean matches(ItemStack a, ItemStack b) { return first.test(a) && second.test(b) || first.test(b) && second.test(a); }
        long fee() { return (long) laps * laps; }
    }
    private ColliderRecipes() {}
    static synchronized void reload() { CACHE.clear(); }
    public static synchronized void reload(RecipeManager manager) { CACHE.remove(manager); }
    public static List<Entry> get(Level level) {
        if (level == null || ModBlocks.AE_PARTICLE_COLLIDER == null) return List.of();
        return lookup(level.getRecipeManager());
    }
    private static synchronized List<Entry> lookup(RecipeManager manager) { return CACHE.computeIfAbsent(manager, ColliderRecipes::read); }
    private static List<Entry> read(RecipeManager manager) {
        var type = BuiltInRegistries.RECIPE_TYPE.getOptional(TYPE).orElse(null);
        if (type == null) return List.of();
        var entries = new ArrayList<Entry>();
        try {
            var api = Class.forName("rearth.oritech.init.recipes.OritechRecipe");
            var time = api.getMethod("getTime");
            var inputs = api.getMethod("getInputs");
            var results = api.getMethod("getResults");
            for (var holder : manager.getOrderedRecipes()) {
                var recipe = holder.value();
                if (recipe.getType()!=type || !api.isInstance(recipe)) continue;
                int laps = (int)time.invoke(recipe);
                var ingredients = (List<?>)inputs.invoke(recipe);
                var outputs = (List<?>)results.invoke(recipe);
                if (laps <= 0 || ingredients.size() != 2 || !(ingredients.get(0) instanceof Ingredient a)
                        || !(ingredients.get(1) instanceof Ingredient b) || a.hasNoItems() || b.hasNoItems()
                        || (long)laps * laps > (1L<<53)) continue;
                var stacks = new ArrayList<ItemStack>();
                for (var out : outputs) if (out instanceof ItemStack stack && !stack.isEmpty()) stacks.add(stack.copy());
                if (!stacks.isEmpty()) entries.add(new Entry(holder.id(),a,b,laps,List.copyOf(stacks)));
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            AppliedMoreMachines.LOGGER.warn("Cannot read Oritech particle collision recipes",e);
        }
        return List.copyOf(entries);
    }
}
