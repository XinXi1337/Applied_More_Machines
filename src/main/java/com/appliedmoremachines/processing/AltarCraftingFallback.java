package com.appliedmoremachines.processing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

public final class AltarCraftingFallback {
    private static final ResourceLocation ALTAR = ResourceLocation.parse("ae2mm:ae_infusion_pedesta");
    private static final ResourceLocation CRYSTAL = ResourceLocation.parse("mysticalagriculture:infusion_crystal");
    private static final ResourceLocation ESSENCE = ResourceLocation.parse("mysticalagriculture:inferium_essence");

    private AltarCraftingFallback() {}

    public static void apply(RecipeManager manager, HolderLookup.Provider registries) {
        var holder = manager.byKey(ALTAR).orElse(null);
        if (holder == null || holder.value().getClass() != ShapedRecipe.class) return;
        var shaped = (ShapedRecipe) holder.value();
        var crystal = BuiltInRegistries.ITEM.get(CRYSTAL);
        var essence = BuiltInRegistries.ITEM.get(ESSENCE);
        if (crystal == Items.AIR || essence == Items.AIR) return;

        boolean hasCrystal = shaped.getIngredients().stream().anyMatch(ingredient -> isSingleItem(ingredient, crystal));
        if (!hasCrystal) return;
        for (var candidate : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            if (candidate.id().equals(ALTAR) || candidate.value().isSpecial()) continue;
            var result = candidate.value().getResultItem(registries);
            if (result != null && result.is(crystal)) return;
        }

        var replacement = replaceItem(shaped, crystal, essence, registries);
        var recipes = new ArrayList<RecipeHolder<?>>(manager.getRecipes().size());
        for (var recipe : manager.getRecipes()) recipes.add(recipe.id().equals(ALTAR) ? new RecipeHolder<>(ALTAR, replacement) : recipe);
        manager.replaceRecipes(recipes);
    }

    static boolean isSingleItem(Ingredient ingredient, Item item) {
        if (ingredient.isCustom()) return false;
        var stacks = ingredient.getItems();
        return stacks.length == 1 && stacks[0].is(item);
    }

    static ShapedRecipe replaceItem(ShapedRecipe shaped, Item item, Item fallback, HolderLookup.Provider registries) {
        var ingredients = shaped.getIngredients();
        var keys = new LinkedHashMap<Character, Ingredient>();
        var rows = new ArrayList<String>();
        int width = shaped.getWidth();
        for (int y = 0; y < shaped.getHeight(); y++) {
            var row = new StringBuilder(width);
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                var ingredient = ingredients.get(index);
                if (ingredient.isEmpty()) { row.append(' '); continue; }
                char key = (char) ('A' + index);
                keys.put(key, isSingleItem(ingredient, item) ? Ingredient.of(fallback) : ingredient);
                row.append(key);
            }
            rows.add(row.toString());
        }
        return new ShapedRecipe(shaped.getGroup(), shaped.category(), ShapedRecipePattern.of(keys, rows),
                shaped.getResultItem(registries).copy(), shaped.showNotification());
    }
}
