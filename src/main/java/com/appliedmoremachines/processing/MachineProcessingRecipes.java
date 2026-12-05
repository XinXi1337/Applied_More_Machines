package com.appliedmoremachines.processing;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;

public final class MachineProcessingRecipes {
    private MachineProcessingRecipes() {}

    private record Snapshot(Object loaded, Map<String, Catalog> catalogs) {}
    private static final Catalog EMPTY = new Catalog(Set.of(), List.of(), 0, 0);
    private static final Map<net.minecraft.world.item.crafting.RecipeManager, Snapshot> CACHE = new WeakHashMap<>();

    public record Catalog(Set<ResourceLocation> disabled, List<RecipeHolder<MachineProcessingRecipe>> additions,
            int inputLimit, int outputLimit) {
        public boolean allowsPrimary(ResourceLocation product) { return product == null || !disabled.contains(product); }
        public boolean allowsPrimary(ItemStack stack) { return stack.isEmpty() || allowsPrimary(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem())); }
        // Unrelated machines have no KubeJS rules.
        public Set<ResourceLocation> excluded() { return Set.of(); }
        public Map<ResourceLocation, Double> fees() { return Map.of(); }
        public boolean allows(ResourceLocation id) { return true; }
        public double energy(ResourceLocation id, double fallback) { return fallback; }
        public long fe(ResourceLocation id, long fallback) { return fallback; }
    }

    public static long fe(double energy) {
        return Math.round(appeng.api.config.PowerUnit.AE.convertTo(appeng.api.config.PowerUnit.FE, energy));
    }

    public static synchronized Catalog forMachine(Level level, String machine) {
        if (level == null || !MachineProcessingRecipe.TYPE.isBound()) return EMPTY;
        var manager = level.getRecipeManager();
        var loaded = manager.getRecipes();
        var snapshot = CACHE.get(manager);
        if (snapshot == null || snapshot.loaded() != loaded) {
            var grouped = manager.getAllRecipesFor(MachineProcessingRecipe.TYPE.get()).stream()
                    .sorted(Comparator.comparing(RecipeHolder::id)).collect(Collectors.groupingBy(h -> h.value().machine()));
            snapshot = new Snapshot(loaded, grouped.entrySet().stream().collect(Collectors.toUnmodifiableMap(Map.Entry::getKey,
                    entry -> build(entry.getValue()))));
            CACHE.put(manager, snapshot);
        }
        return snapshot.catalogs().getOrDefault(machine, EMPTY);
    }

    private static Catalog build(List<RecipeHolder<MachineProcessingRecipe>> rules) {
        var disabled = rules.stream().flatMap(h -> h.value().disabledProduct().stream()).collect(Collectors.toUnmodifiableSet());
        var additions = rules.stream().filter(h -> h.value().disabledProduct().isEmpty()
                && !disabled.contains(h.value().outputs().getFirst().what().getId())).toList();
        int inputLimit = limit(additions.stream().flatMap(h -> h.value().inputs().stream()));
        int outputLimit = limit(additions.stream().flatMap(h -> h.value().outputs().stream()));
        return new Catalog(disabled, additions, inputLimit, outputLimit);
    }

    private static int limit(java.util.stream.Stream<GenericStack> stacks) {
        long amount = stacks.filter(s -> s.what() instanceof AEItemKey item && s.amount() > item.toStack().getMaxStackSize())
                .mapToLong(GenericStack::amount).max().orElse(0);
        return amount == 0 ? 0 : (int) Math.min(MachineProcessingRecipe.MAX_ITEM_CAPACITY, (amount + 63) / 64 * 64);
    }
}
