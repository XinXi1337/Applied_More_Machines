package com.appliedmoremachines.empowerer;

import appeng.api.config.PowerUnit;
import com.appliedmoremachines.adaptive.NativeRecipes;
import com.appliedmoremachines.processing.MachineProcessingRecipes;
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

    public record Entry(ResourceLocation id, List<Ingredient> ingredients, List<Integer> amounts, ItemStack output, long energyFe) {
        public int materialKinds() { return com.appliedmoremachines.processing.RecipeSpecificity.kinds(ingredients.stream()); }
        public Entry(ResourceLocation id, List<Ingredient> ingredients, ItemStack output, long energyFe) {
            this(id, ingredients, java.util.Collections.nCopies(ingredients.size(), 1), output, energyFe);
        }
        public double energyAe() { return PowerUnit.FE.convertTo(PowerUnit.AE, energyFe); }
        public int[] allocate(List<ItemStack> materials, int copies) { return allocateItems(ingredients, amounts, materials, copies); }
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
        return forJei(level).stream().anyMatch(recipe -> recipe.ingredients().stream().anyMatch(i -> matchesId(i, stack)));
    }

    public static Entry find(Level level, List<ItemStack> materials) {
        if (level == null || materials.size() != INPUT_COUNT || materials.stream().allMatch(ItemStack::isEmpty)) return null;
        return com.appliedmoremachines.processing.RecipeSpecificity.first(forJei(level), Entry::materialKinds).stream()
                .filter(entry -> entry.allocate(materials, 1) != null).findFirst().orElse(null);
    }

    public static boolean matches(List<Ingredient> ingredients, List<ItemStack> materials) {
        return allocateItems(ingredients, java.util.Collections.nCopies(ingredients.size(), 1), materials, 1) != null;
    }

    private static boolean matchesId(Ingredient ingredient, ItemStack stack) {
        if (stack.isEmpty()) return false;
        for (var candidate : ingredient.getItems()) {
            if (candidate.is(stack.getItem())) return true;
        }
        return false;
    }

    private static int[] allocateItems(List<Ingredient> ingredients, List<Integer> amounts, List<ItemStack> materials, int copies) {
        if (ingredients.size() != INPUT_COUNT || materials.size() != INPUT_COUNT || copies < 1) return null;
        if (materials.stream().noneMatch(ItemStack::isEmpty)) {
            int[] bySlot = new int[INPUT_COUNT];
            if (assignDistinct(ingredients, amounts, materials, copies, 0, bySlot)) return bySlot;
        }
        var needs = new ArrayList<NativeRecipes.Need>(INPUT_COUNT);
        for (int i = 0; i < INPUT_COUNT; i++) {
            var ingredient = ingredients.get(i);
            needs.add(new NativeRecipes.Need(stack -> matchesId(ingredient, stack), amounts.get(i)));
        }
        return NativeRecipes.allocate(needs, materials, copies);
    }

    private static boolean assignDistinct(List<Ingredient> ingredients, List<Integer> amounts, List<ItemStack> materials,
            int copies, int ingredient, int[] bySlot) {
        if (ingredient == INPUT_COUNT) return true;
        long needed = (long) amounts.get(ingredient) * copies;
        for (int slot = 0; slot < INPUT_COUNT; slot++) {
            if (bySlot[slot] != 0 || materials.get(slot).getCount() < needed
                    || !matchesId(ingredients.get(ingredient), materials.get(slot))) continue;
            bySlot[slot] = (int) needed;
            if (assignDistinct(ingredients, amounts, materials, copies, ingredient + 1, bySlot)) return true;
            bySlot[slot] = 0;
        }
        return false;
    }

    public static List<Entry> forJei(Level level) {
        if (level == null) return List.of();
        var rules = MachineProcessingRecipes.forMachine(level, "empowerer");
        var entries = new ArrayList<Entry>();
        for (var holder : rules.additions()) {
            var rule = holder.value();
            var amounts = rule.inputs().stream().filter(s -> s.what() instanceof appeng.api.stacks.AEItemKey)
                    .map(s -> Math.toIntExact(s.amount())).toList();
            entries.add(new Entry(holder.id(), rule.itemInputs(), amounts, rule.getResultItem(level.registryAccess()),
                    MachineProcessingRecipes.fe(rule.energy() < 0 ? 4000 : rule.energy())));
        }
        for (var holder : level.getRecipeManager().getAllRecipesFor(ActuallyRecipes.Types.EMPOWERING.get())) {
            if (!rules.allows(holder.id())) continue;
            var recipe = holder.value();
            var ingredients = ingredients(recipe);
            long fee = nativeTotalFe(recipe.getEnergyPerStand(), recipe.getTime());
            if (fee >= 0 && !recipe.getOutput().isEmpty() && ingredients.stream().noneMatch(i -> i.getItems().length == 0))
                entries.add(new Entry(holder.id(), ingredients, recipe.getOutput().copy(), rules.fe(holder.id(), fee)));
        }
        return List.copyOf(entries);
    }
}
