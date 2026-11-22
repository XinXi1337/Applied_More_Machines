package com.appliedmoremachines.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;

final class WorldTimeCore {
    private WorldTimeCore() {}

    static void collect(List<WorldRecipes.Entry> entries, String id, Recipe<?> value) {
        if (!value.getClass().getName().equals("com.fish_dan_.data_energistics.api.recipe.timeshift.TimeShiftRecipe")) return;
        var target = WorldRecipes.item("data_energistics:time_core");
        if (target.isEmpty()) return;
        try {
            if (!(value.getClass().getMethod("getResults").invoke(value) instanceof List<?> outputs)
                    || !(value.getClass().getMethod("getItemInputs").invoke(value) instanceof List<?> inputs)) return;
            var results = new ArrayList<ItemStack>();
            for (Object output : outputs) {
                if (!(output instanceof ItemStack stack)) return;
                results.add(stack.copy());
            }
            if (results.stream().noneMatch(s -> s.is(target.getItem()))) return;
            var needs = new ArrayList<WorldRecipes.Need>();
            for (Object input : inputs) {
                if (!(input.getClass().getMethod("ingredient").invoke(input) instanceof Ingredient ingredient)
                        || !(input.getClass().getMethod("count").invoke(input) instanceof Integer count) || count <= 0) return;
                needs.add(new WorldRecipes.Need(ingredient, count, true, ItemStack.EMPTY));
            }
            entries.add(new WorldRecipes.Entry(id, WorldRecipes.Kind.TIME, List.copyOf(needs), List.copyOf(results), null, 0));
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Older Data Energistics builds may not expose this recipe API.
        }
    }
}
