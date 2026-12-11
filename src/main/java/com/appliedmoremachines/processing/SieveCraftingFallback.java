package com.appliedmoremachines.processing;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;

public final class SieveCraftingFallback {
    private record Rule(ResourceLocation recipe, ResourceLocation part, ResourceLocation fallback) {
        private Rule(String machine, String part, String fallback) {
            this(ResourceLocation.fromNamespaceAndPath("ae2mm", machine), ResourceLocation.fromNamespaceAndPath("exdeorum", part),
                    ResourceLocation.fromNamespaceAndPath("exdeorum", fallback));
        }
    }

    private static final Rule SIEVE = new Rule("ae_sieve", "mechanical_sieve", "oak_compressed_sieve");
    private static final Rule HAMMER = new Rule("ae_hammer", "mechanical_hammer", "compressed_wooden_hammer");

    private SieveCraftingFallback() {}

    public static void apply(RecipeManager manager, HolderLookup.Provider registries) {
        var candidates = new HashMap<Item, RecipeHolder<ShapedRecipe>>();
        addCandidate(manager, registries, candidates, SIEVE);
        addCandidate(manager, registries, candidates, HAMMER);
        if (candidates.isEmpty()) return;

        for (var holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            var recipe = holder.value();
            if (recipe.isSpecial()) continue;
            var result = recipe.getResultItem(registries);
            if (result != null && candidates.containsKey(result.getItem())
                    && (!isOrdinaryRecipe(recipe) || !recipe.isIncomplete())) {
                candidates.remove(result.getItem());
                if (candidates.isEmpty()) return;
            }
        }

        var replacements = new HashMap<ResourceLocation, RecipeHolder<?>>();
        for (var replacement : candidates.values()) replacements.put(replacement.id(), replacement);
        var active = manager.getOrderedRecipes();
        var recipes = new ArrayList<RecipeHolder<?>>(active.size());
        for (var recipe : active) recipes.add(replacements.getOrDefault(recipe.id(), recipe));
        manager.replaceRecipes(recipes);
    }

    private static void addCandidate(RecipeManager manager, HolderLookup.Provider registries,
            Map<Item, RecipeHolder<ShapedRecipe>> candidates, Rule rule) {
        var holder = manager.byKey(rule.recipe()).orElse(null);
        if (holder == null || holder.value().getClass() != ShapedRecipe.class) return;
        var part = BuiltInRegistries.ITEM.get(rule.part());
        var fallback = BuiltInRegistries.ITEM.get(rule.fallback());
        var shaped = (ShapedRecipe) holder.value();
        if (part == Items.AIR || fallback == Items.AIR || shaped.getIngredients().stream()
                .noneMatch(ingredient -> AltarCraftingFallback.isSingleItem(ingredient, part))) return;
        candidates.put(part, new RecipeHolder<>(rule.recipe(), AltarCraftingFallback.replaceItem(shaped, part, fallback, registries)));
    }

    private static boolean isOrdinaryRecipe(Object recipe) {
        return recipe.getClass() == ShapedRecipe.class || recipe.getClass() == ShapelessRecipe.class;
    }
}
