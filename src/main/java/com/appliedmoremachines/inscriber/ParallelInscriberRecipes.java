package com.appliedmoremachines.inscriber;

import appeng.blockentity.misc.InscriberRecipes;
import appeng.recipes.handlers.InscriberProcessType;
import appeng.recipes.handlers.InscriberRecipe;
import com.appliedmoremachines.processing.MachineProcessingRecipes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;

public final class ParallelInscriberRecipes {
    private ParallelInscriberRecipes() {}
    public record Match(InscriberRecipe recipe, double fee) {}
    public static final ResourceLocation NAME_PRESS = ResourceLocation.parse("ae2mm:inscriber/name_press");

    public static Match find(Level level, MachineProcessingRecipes.Catalog rules, ItemStack middle, ItemStack top, ItemStack bottom) {
        if (middle.isEmpty()) return null;
        if (rules.allows(NAME_PRESS) && (isNamePress(top) || isNamePress(bottom))) {
            var vanilla = InscriberRecipes.findRecipe(level, middle, top, bottom, true);
            if (vanilla != null && isNamePress(level, vanilla)) return new Match(vanilla, rules.energy(NAME_PRESS, -1));
        }
        for (var holder : rules.additions()) {
            var recipe = custom(level, holder.value());
            if (matches(recipe, middle, top, bottom)) return new Match(recipe, holder.value().energy());
        }
        for (var holder : InscriberRecipes.getRecipes(level)) {
            if (rules.allows(holder.id()) && matches(holder.value(), middle, top, bottom))
                return new Match(holder.value(), rules.energy(holder.id(), -1));
        }
        return null;
    }

    private static boolean isNamePress(ItemStack stack) {
        return !stack.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("ae2:name_press");
    }

    private static boolean isNamePress(Level level, InscriberRecipe recipe) {
        for (var holder : InscriberRecipes.getRecipes(level)) if (holder.value() == recipe) return false;
        return true;
    }

    public static Iterable<RecipeHolder<InscriberRecipe>> filter(Level level, MachineProcessingRecipes.Catalog rules,
            Iterable<RecipeHolder<InscriberRecipe>> nativeRecipes) {
        if (rules.additions().isEmpty() && rules.excluded().isEmpty()) return nativeRecipes;
        var result = new java.util.ArrayList<RecipeHolder<InscriberRecipe>>();
        for (var holder : rules.additions()) result.add(new RecipeHolder<>(holder.id(), custom(level, holder.value())));
        for (var holder : nativeRecipes) if (rules.allows(holder.id())) result.add(holder);
        return result;
    }

    private static InscriberRecipe custom(Level level, com.appliedmoremachines.processing.MachineProcessingRecipe rule) {
        var inputs = rule.itemInputs();
        return new InscriberRecipe(inputs.getFirst(), rule.getResultItem(level.registryAccess()),
                inputs.size() > 1 ? inputs.get(1) : Ingredient.EMPTY, inputs.size() > 2 ? inputs.get(2) : Ingredient.EMPTY,
                rule.operation().equals("press") ? InscriberProcessType.PRESS : InscriberProcessType.INSCRIBE);
    }

    private static boolean matches(InscriberRecipe recipe, ItemStack middle, ItemStack top, ItemStack bottom) {
        return recipe.getMiddleInput().test(middle) && (recipe.getTopOptional().test(top) && recipe.getBottomOptional().test(bottom)
                || recipe.getTopOptional().test(bottom) && recipe.getBottomOptional().test(top));
    }
}
