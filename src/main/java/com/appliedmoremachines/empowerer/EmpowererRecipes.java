package com.appliedmoremachines.empowerer;

import appeng.api.config.PowerUnit;
import de.ellpeck.actuallyadditions.mod.crafting.ActuallyRecipes;
import de.ellpeck.actuallyadditions.mod.crafting.EmpowererRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;

/** Native stand order is retained for display, independent of inventory order. */
public final class EmpowererRecipes {
    public static final int INPUT_COUNT = 5, BASE_TICKS = 80;

    public record Entry(ResourceLocation id, List<Ingredient> ingredients, ItemStack output, long energyFe) {
        public double energyAe() { return PowerUnit.FE.convertTo(PowerUnit.AE, energyFe); }
    }

    private EmpowererRecipes() {}

    public static int duration(int speedSteps) { return Math.max(1, BASE_TICKS - speedSteps * 10); }

    public static long nativeTotalFe(int perStand, int nativeTicks) {
        return perStand < 0 || nativeTicks <= 0 ? -1 : 4L * (perStand / nativeTicks) * nativeTicks;
    }

    public static List<Ingredient> ingredients(EmpowererRecipe recipe) {
        return List.of(recipe.getInput(), recipe.getStandOne(), recipe.getStandTwo(), recipe.getStandThree(), recipe.getStandFour());
    }

    public static boolean accepts(Level level, ItemStack stack) {
        if (level == null || stack.isEmpty()) return false;
        for (var holder : level.getRecipeManager().getAllRecipesFor(ActuallyRecipes.Types.EMPOWERING.get())) {
            var recipe = holder.value();
            if (recipe.getOutput().isEmpty() || nativeTotalFe(recipe.getEnergyPerStand(), recipe.getTime()) < 0) continue;
            for (var ingredient : ingredients(recipe)) if (ingredient.test(stack)) return true;
        }
        return false;
    }

    public static Entry find(Level level, List<ItemStack> materials) {
        if (level == null || materials.size() != INPUT_COUNT || materials.stream().anyMatch(ItemStack::isEmpty)) return null;
        for (var holder : level.getRecipeManager().getAllRecipesFor(ActuallyRecipes.Types.EMPOWERING.get())) {
            var recipe = holder.value();
            var ingredients = ingredients(recipe);
            long fee = nativeTotalFe(recipe.getEnergyPerStand(), recipe.getTime());
            if (fee >= 0 && !recipe.getOutput().isEmpty() && matches(ingredients, materials))
                return new Entry(holder.id(), ingredients, recipe.getOutput().copy(), fee);
        }
        return null;
    }

    public static boolean matches(List<Ingredient> ingredients, List<ItemStack> materials) {
        if (ingredients.size() != INPUT_COUNT || materials.size() != INPUT_COUNT || materials.stream().anyMatch(ItemStack::isEmpty)) return false;
        int[] candidates = new int[INPUT_COUNT];
        for (int i = 0; i < INPUT_COUNT; i++) {
            var ingredient = ingredients.get(i);
            for (int slot = 0; slot < INPUT_COUNT; slot++)
                if (ingredient.test(materials.get(slot))) candidates[i] |= 1 << slot;
            if (candidates[i] == 0) return false;
        }
        return assign(candidates, 0, 0);
    }

    private static boolean assign(int[] candidates, int ingredient, int used) {
        if (ingredient == candidates.length) return true;
        for (int slots = candidates[ingredient] & ~used; slots != 0; slots &= slots - 1) {
            if (assign(candidates, ingredient + 1, used | Integer.lowestOneBit(slots))) return true;
        }
        return false;
    }

    public static List<Entry> forJei(Level level) {
        if (level == null) return List.of();
        var entries = new ArrayList<Entry>();
        for (var holder : level.getRecipeManager().getAllRecipesFor(ActuallyRecipes.Types.EMPOWERING.get())) {
            var recipe = holder.value();
            var ingredients = ingredients(recipe);
            long fee = nativeTotalFe(recipe.getEnergyPerStand(), recipe.getTime());
            if (fee >= 0 && !recipe.getOutput().isEmpty() && ingredients.stream().noneMatch(i -> i.getItems().length == 0))
                entries.add(new Entry(holder.id(), ingredients, recipe.getOutput().copy(), fee));
        }
        return List.copyOf(entries);
    }
}
