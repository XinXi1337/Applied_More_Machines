package com.appliedmoremachines.integration;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import com.appliedmoremachines.adaptive.NativeRecipes;
import com.appliedmoremachines.factory.FactoryRecipes;
import com.appliedmoremachines.factory.FactoryStructure.Upgrade;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

public final class EnderIoFactoryRecipes {
    private static final Map<RecipeManager, Catalog> CACHE = new WeakHashMap<>();
    private record Catalog(Object loaded, List<Entry> entries) {}
    public record Entry(ResourceLocation id, ResourceLocation machine, List<SizedIngredient> inputs, List<ItemStack> outputs) {}
    private EnderIoFactoryRecipes() {}

    public static synchronized List<Entry> get(Level level) {
        if (ModList.get() == null || !ModList.get().isLoaded("enderio")) return List.of();
        var manager = level.getRecipeManager();
        var loaded = manager.getRecipes();
        var cache = CACHE.get(manager);
        if (cache != null && cache.loaded() == loaded) return cache.entries();
        var result = new ArrayList<Entry>();
        for (var holder : loaded) {
            var recipe = holder.value();
            var type = net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
            if (type == null || !type.getNamespace().equals("enderio")) continue;
            try {
                var api = recipe.getClass();
                if (type.getPath().equals("alloy_smelting")) {
                    if (Boolean.TRUE.equals(api.getMethod("isSmelting").invoke(recipe))) continue;
                    var needs = ((List<?>) api.getMethod("inputs").invoke(recipe)).stream().map(SizedIngredient.class::cast).toList();
                    var output = (ItemStack) api.getMethod("output").invoke(recipe);
                    if (!output.isEmpty() && !needs.isEmpty() && needs.size() <= 9 && needs.stream().noneMatch(n -> n.ingredient().hasNoItems()))
                        result.add(new Entry(holder.id(), Upgrade.ALLOY_SMELTER.machine, needs, List.of(output.copy())));
                } else if (type.getPath().equals("sag_milling")) {
                    var input = (Ingredient) api.getMethod("input").invoke(recipe);
                    if (input.hasNoItems()) continue;
                    var outputs = new ArrayList<ItemStack>();
                    for (var output : (List<?>) api.getMethod("outputs").invoke(recipe)) {
                        var stack = (ItemStack) output.getClass().getMethod("getItemStack").invoke(output);
                        if (!stack.isEmpty()) outputs.add(stack.copy());
                    }
                    if (!outputs.isEmpty() && outputs.size() <= 9)
                        result.add(new Entry(holder.id(), Upgrade.SAG_MILL.machine, List.of(new SizedIngredient(input, 1)), outputs));
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
                com.appliedmoremachines.AppliedMoreMachines.LOGGER.warn("Cannot read Ender IO recipe {}", holder.id(), ex);
            }
        }
        var entries = List.copyOf(result);
        CACHE.put(manager, new Catalog(loaded, entries));
        return entries;
    }

    public static FactoryRecipes.Match match(Level level, Set<ResourceLocation> machines, Map<AEKey, Long> inputs,
            Map<AEKey, Long> outputs, com.appliedmoremachines.processing.MachineProcessingRecipes.Catalog rules) {
        if (!machines.contains(Upgrade.ALLOY_SMELTER.machine) && !machines.contains(Upgrade.SAG_MILL.machine)) return null;
        var stacks = new ArrayList<ItemStack>();
        for (var input : inputs.entrySet()) {
            if (!(input.getKey() instanceof AEItemKey item) || input.getValue() > Integer.MAX_VALUE) return null;
            stacks.add(item.toStack(input.getValue().intValue()));
        }
        long count = inputs.values().stream().mapToLong(Long::longValue).sum();
        for (var recipe : get(level)) {
            if (!machines.contains(recipe.machine()) || !rules.allowsPrimary(recipe.outputs().getFirst())
                    || recipe.inputs().stream().mapToLong(SizedIngredient::count).sum() != count) continue;
            Map<AEKey, Long> products = new LinkedHashMap<>();
            for (var stack : recipe.outputs()) products.merge(AEItemKey.of(stack), (long) stack.getCount(), Long::sum);
            if (!products.equals(outputs)) continue;
            var needs = recipe.inputs().stream().map(input -> new NativeRecipes.Need(input.ingredient()::test, input.count())).toList();
            if (NativeRecipes.allocate(needs, stacks, 1) != null) {
                Map<AEKey, Long> remainders = new LinkedHashMap<>();
                for (var stack : stacks) {
                    var rest = stack.copyWithCount(1).getCraftingRemainingItem();
                    if (!rest.isEmpty()) remainders.merge(AEItemKey.of(rest), (long) rest.getCount() * stack.getCount(), Long::sum);
                }
                return new FactoryRecipes.Match(recipe.id().toString(), inputs, outputs, remainders);
            }
        }
        return null;
    }
}
