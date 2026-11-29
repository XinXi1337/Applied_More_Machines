package com.appliedmoremachines.adaptive;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/** Material matching only. Output room, lightning, payment and quotas remain live. */
public final class AdaptiveRecipeMatches {
    private List<NativeRecipes.Entry> catalog;
    private List<NativeRecipes.Entry> candidates;
    private List<ItemStack> inputs;
    private FluidStack fluid = FluidStack.EMPTY;
    private ItemStack selector = ItemStack.EMPTY;
    private final Map<NativeRecipes.Entry, int[]> single = new IdentityHashMap<>();
    private final Map<NativeRecipes.Entry, Map<Integer, int[]>> bulk = new IdentityHashMap<>();

    public List<NativeRecipes.Entry> candidates(List<NativeRecipes.Entry> recipes, List<ItemStack> slots,
            FluidStack inputFluid, ItemStack outputSelector) {
        boolean changed = catalog != recipes || !ItemStack.matches(selector, outputSelector);
        if (changed) {
            catalog = recipes;
            selector = outputSelector.copy();
        }
        if (inputs == null || !ItemStack.listMatches(inputs, slots) || !FluidStack.matches(fluid, inputFluid)) {
            inputs = slots.stream().map(ItemStack::copy).toList();
            fluid = inputFluid.copy();
            changed = true;
        }
        if (changed) {
            var selected = selector.isEmpty() ? recipes : FakeRecipes.select(recipes, selector);
            boolean emptyItems = inputs.stream().allMatch(ItemStack::isEmpty);
            if (emptyItems || fluid.isEmpty()) {
                candidates = selected.stream().filter(recipe -> (!emptyItems || recipe.items().isEmpty())
                        && (!fluid.isEmpty() || recipe.fluidAmount() == 0)).toList();
            } else candidates = selected;
            single.clear();
            bulk.clear();
        }
        return candidates;
    }

    public int[] match(NativeRecipes.Entry recipe, List<ItemStack> slots, FluidStack inputFluid, int copies) {
        if (copies == 1) {
            if (!single.containsKey(recipe)) single.put(recipe, recipe.match(slots, inputFluid, 1));
            return single.get(recipe);
        }
        var results = bulk.computeIfAbsent(recipe, ignored -> new HashMap<>());
        if (!results.containsKey(copies)) {
            if (results.size() >= 32) results.clear();
            results.put(copies, recipe.match(slots, inputFluid, copies));
        }
        return results.get(copies);
    }
}
