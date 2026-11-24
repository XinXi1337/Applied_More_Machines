package com.appliedmoremachines.processing;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;

public final class MachineProcessingRecipes {
    private MachineProcessingRecipes() {}

    public record Catalog(Set<ResourceLocation> excluded, List<RecipeHolder<MachineProcessingRecipe>> additions) {
        public boolean allows(ResourceLocation id) { return !excluded.contains(id); }
    }

    public static Catalog forMachine(Level level, String machine) {
        if (level == null || !MachineProcessingRecipe.TYPE.isBound()) return new Catalog(Set.of(), List.of());
        var rules = level.getRecipeManager().getAllRecipesFor(MachineProcessingRecipe.TYPE.get()).stream()
                .filter(holder -> holder.value().machine().equals(machine)).toList();
        return new Catalog(rules.stream().flatMap(holder -> holder.value().replaces().stream()).collect(Collectors.toUnmodifiableSet()),
                rules.stream().filter(holder -> !holder.value().exclusionOnly())
                        .sorted(Comparator.comparing(RecipeHolder::id)).toList());
    }
}
