package com.appliedmoremachines.latex;

import java.util.*;
import com.appliedmoremachines.processing.MachineProcessingRecipe;
import com.appliedmoremachines.processing.MachineProcessingRecipes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;

/** Reflection stays confined here; Industrial Foregoing is optional and its loaded recipe manager is authoritative. */
public final class LatexRecipes {
    public static final ResourceLocation LATEX = ResourceLocation.parse("industrialforegoing:latex");
    public static final ResourceLocation RUBBER = ResourceLocation.parse("ae2mm:latex/rubber");
    public record Extraction(ResourceLocation id, Ingredient input, int amount, boolean fallback, double energy) {
        public Extraction(ResourceLocation id, Ingredient input, int amount, boolean fallback) {
            this(id, input, amount, fallback, LatexProcessor.COST);
        }
        public boolean matches(ItemStack stack) { return stack.is(ItemTags.LOGS) && input.test(stack); }
    }
    public record Rubber(ResourceLocation id, int latex, int water, ItemStack result, double energy) {
        public Rubber(int latex, int water, ItemStack result) { this(RUBBER, latex, water, result, LatexProcessor.COST); }
        public Rubber { result = result.copy(); }
    }
    private record Cache(RecipeManager manager, Object loaded, List<Extraction> recipes) {}
    private record RubberCache(RecipeManager manager, Object loaded, Rubber recipe) {}
    private static final Map<Level, Cache> CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Level, RubberCache> RUBBER_CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private static java.lang.reflect.Field rubberLatex, rubberWater;
    public static void invalidate() { CACHE.clear(); RUBBER_CACHE.clear(); }
    public static List<Extraction> all(Level level) {
        if (level == null || !ModList.get().isLoaded("industrialforegoing")) return List.of();
        Cache cache = CACHE.get(level);
        var manager = level.getRecipeManager();
        var loaded = manager.getRecipes();
        if (cache != null && cache.manager == manager && cache.loaded == loaded) return cache.recipes;
        var rules = MachineProcessingRecipes.forMachine(level, "latex");
        List<Extraction> recipes = new ArrayList<>();
        for (var holder : rules.additions()) {
            var rule = holder.value();
            if (rule.operation().isEmpty()) recipes.add(new Extraction(holder.id(), MachineProcessingRecipe.ingredient(rule.inputs().getFirst()),
                    (int)rule.outputs().getFirst().amount(), false, rule.energy() < 0 ? LatexProcessor.COST : rule.energy()));
        }
        for (var recipe : decode(loaded)) if (rules.allows(recipe.id())) recipes.add(new Extraction(recipe.id(), recipe.input(),
                recipe.amount(), recipe.fallback(), rules.energy(recipe.id(), recipe.energy())));
        var result = List.copyOf(recipes);
        CACHE.put(level, new Cache(manager, loaded, result));
        return result;
    }
    public static List<Extraction> decode(Collection<? extends RecipeHolder<?>> loaded) {
        List<Extraction> result = new ArrayList<>();
        for (RecipeHolder<?> holder : loaded) {
            Object recipe = holder.value();
            if (!recipe.getClass().getName().equals("com.buuz135.industrial.recipe.FluidExtractorRecipe")) continue;
            try {
                FluidStack output = (FluidStack) recipe.getClass().getField("output").get(recipe);
                Ingredient input = (Ingredient) recipe.getClass().getField("input").get(recipe);
                boolean fallback = recipe.getClass().getField("defaultRecipe").getBoolean(recipe);
                if (output.isEmpty() || !BuiltInRegistries.FLUID.getKey(output.getFluid()).equals(LATEX)
                        || input.isEmpty() || input.hasNoItems() || output.getAmount() > Integer.MAX_VALUE / 2000) continue;
                result.add(new Extraction(holder.id(), input, output.getAmount() * 2000, fallback));
            } catch (ReflectiveOperationException ignored) { /* Incompatible optional API: do not invent recipes. */ }
        }
        result.sort(Comparator.comparing(Extraction::fallback).thenComparing(r -> r.id.toString()));
        return List.copyOf(result);
    }
    public static Extraction find(List<Extraction> recipes, ItemStack stack) {
        for (Extraction recipe : recipes) if (recipe.matches(stack)) return recipe;
        return null;
    }
    public static Rubber rubber() {
        if (!ModList.get().isLoaded("industrialforegoing")) return null;
        try {
            if (rubberLatex == null || rubberWater == null) {
                Class<?> tile = Class.forName("com.buuz135.industrial.block.core.tile.LatexProcessingUnitTile");
                rubberLatex = tile.getDeclaredField("AMOUNT_LATEX"); rubberLatex.setAccessible(true);
                rubberWater = tile.getDeclaredField("AMOUNT_WATER"); rubberWater.setAccessible(true);
            }
            var item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("industrialforegoing:dryrubber"));
            int l = rubberLatex.getInt(null), w = rubberWater.getInt(null);
            return l > 0 && w > 0 && item.isPresent() ? new Rubber(l, w, new ItemStack(item.get())) : null;
        } catch (ReflectiveOperationException | LinkageError ignored) { return null; }
    }
    public static Rubber rubber(Level level) {
        if (level == null) return resolveRubber(null);
        var manager = level.getRecipeManager();
        var loaded = manager.getRecipes();
        var cached = RUBBER_CACHE.get(level);
        if (cached != null && cached.manager == manager && cached.loaded == loaded) return cached.recipe;
        var recipe = resolveRubber(level);
        RUBBER_CACHE.put(level, new RubberCache(manager, loaded, recipe));
        return recipe;
    }
    private static Rubber resolveRubber(Level level) {
        var rules = MachineProcessingRecipes.forMachine(level, "latex");
        for (var holder : rules.additions()) {
            var rule = holder.value();
            if (!rule.operation().equals("rubber")) continue;
            int latex = (int)rule.inputs().stream().filter(s -> s.what().getId().equals(LATEX)).findFirst().orElseThrow().amount();
            int water = (int)rule.inputs().stream().filter(s -> !s.what().getId().equals(LATEX)).findFirst().orElseThrow().amount();
            return new Rubber(holder.id(), latex, water, MachineProcessingRecipe.item(rule.outputs().getFirst()),
                    rule.energy() < 0 ? LatexProcessor.COST : rule.energy());
        }
        var nativeRubber = rules.allows(RUBBER) ? rubber() : null;
        return nativeRubber == null ? null : new Rubber(RUBBER, nativeRubber.latex(), nativeRubber.water(), nativeRubber.result(),
                rules.energy(RUBBER, nativeRubber.energy()));
    }
    private LatexRecipes() {}
}
