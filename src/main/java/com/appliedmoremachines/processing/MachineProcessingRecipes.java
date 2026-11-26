package com.appliedmoremachines.processing;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;

public final class MachineProcessingRecipes {
    private MachineProcessingRecipes() {}

    private record Snapshot(Object loaded, Map<String, Catalog> catalogs) {}
    private static final Catalog EMPTY = new Catalog(Set.of(), List.of(), Map.of());
    private static final Map<net.minecraft.world.item.crafting.RecipeManager, Snapshot> CACHE = new WeakHashMap<>();

    public record Catalog(Set<ResourceLocation> excluded, List<RecipeHolder<MachineProcessingRecipe>> additions,
            Map<ResourceLocation, Double> fees) {
        public boolean allows(ResourceLocation id) { return !excluded.contains(id); }
        public double energy(ResourceLocation id, double fallback) { return fees.getOrDefault(id, fallback); }
        public long fe(ResourceLocation id, long fallback) {
            return fees.containsKey(id) ? MachineProcessingRecipes.fe(energy(id, 0)) : fallback;
        }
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
        var fees = new java.util.HashMap<ResourceLocation, Double>();
        for (var holder : rules) if (holder.value().energyOnly())
            fees.put(holder.value().replaces().orElseThrow(), holder.value().energy());
        var excluded = rules.stream().filter(h -> !h.value().energyOnly()).flatMap(h -> h.value().replaces().stream())
                .collect(Collectors.toUnmodifiableSet());
        var additions = rules.stream().filter(h -> !h.value().exclusionOnly() && !excluded.contains(h.id())).map(h ->
                fees.containsKey(h.id()) ? new RecipeHolder<>(h.id(), h.value().withEnergy(fees.get(h.id()))) : h).toList();
        return new Catalog(excluded, additions, Map.copyOf(fees));
    }
}
