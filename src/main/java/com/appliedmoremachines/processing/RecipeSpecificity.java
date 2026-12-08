package com.appliedmoremachines.processing;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;
import net.minecraft.world.item.crafting.Ingredient;

public final class RecipeSpecificity {
    private RecipeSpecificity() {}

    public static int kinds(Stream<Ingredient> ingredients) {
        return (int) ingredients.filter(ingredient -> !ingredient.isEmpty())
                .map(RecipeSpecificity::predicateKey).distinct().count();
    }

    private static Object predicateKey(Ingredient ingredient) {
        if (ingredient.isCustom()) return ingredient;
        return java.util.Arrays.stream(ingredient.getValues()).flatMap(value -> {
            if (value instanceof Ingredient.ItemValue item) return Stream.of(item.item().getItem());
            return Stream.of(value);
        }).collect(Collectors.toSet());
    }

    public static <T> List<T> first(List<T> recipes, ToIntFunction<T> kinds) {
        return recipes.stream().map(recipe -> new Ranked<>(recipe, kinds.applyAsInt(recipe)))
                .sorted(Comparator.<Ranked<T>>comparingInt(Ranked::kinds).reversed()).map(Ranked::recipe).toList();
    }

    private record Ranked<T>(T recipe, int kinds) {}
}
