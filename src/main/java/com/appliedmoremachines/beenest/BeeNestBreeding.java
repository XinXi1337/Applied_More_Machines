package com.appliedmoremachines.beenest;

import appeng.api.stacks.AEItemKey;
import cy.jdkdigital.productivebees.common.crafting.ingredient.BeeIngredient;
import cy.jdkdigital.productivebees.common.recipe.BeeBreedingRecipe;
import cy.jdkdigital.productivebees.common.recipe.ItemConversionRecipe;
import cy.jdkdigital.productivebees.util.BeeCreator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.core.component.DataComponentPredicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;

final class BeeNestBreeding {
    private static final ResourceLocation FEEDER = ResourceLocation.parse("productivebees:feeder");
    private static final ResourceLocation CONFIGURABLE_EGG = ResourceLocation.parse("productivebees:spawn_egg_configurable_bee");
    private static final Comparator<ResourceLocation> BY_ID = Comparator.comparing(ResourceLocation::toString);

    private record Parents(ResourceLocation first, ResourceLocation second) {}
    private record Family(ResourceLocation recipe, ItemStack offspring) {}
    private record PollinationKey(AEItemKey source, AEItemKey pollen) {}

    static List<BeeNestRecipes.Entry> breeding(List<RecipeHolder<BeeBreedingRecipe>> recipes) {
        var families = new LinkedHashMap<Parents, TreeMap<ResourceLocation, Family>>();
        var eggs = new HashMap<ResourceLocation, ItemStack>();
        for (var holder : recipes.stream().sorted(Comparator.comparing(RecipeHolder::id, BY_ID)).toList()) {
            var recipe = holder.value();
            var first = species(recipe.parent1.get());
            var second = species(recipe.parent2.get());
            var child = species(recipe.offspring.get());
            if (first == null || second == null || child == null || first.equals(second)) continue;
            if (eggs.computeIfAbsent(first, BeeCreator::getSpawnEgg).isEmpty()
                    || eggs.computeIfAbsent(second, BeeCreator::getSpawnEgg).isEmpty()) continue;
            var output = eggs.computeIfAbsent(child, BeeCreator::getSpawnEgg);
            if (output.isEmpty()) continue;
            var pair = BY_ID.compare(first, second) < 0 ? new Parents(first, second) : new Parents(second, first);
            families.computeIfAbsent(pair, ignored -> new TreeMap<>(BY_ID)).putIfAbsent(child, new Family(holder.id(), output));
        }
        var entries = new ArrayList<BeeNestRecipes.Entry>();
        for (var family : families.entrySet()) {
            var parents = family.getKey();
            var first = eggIngredient(eggs.get(parents.first()));
            var second = eggIngredient(eggs.get(parents.second()));
            int index = 0;
            for (var child : family.getValue().values()) {
                if (index >= BeeNestRecipes.FLOWERS.size()) break;
                var flower = Ingredient.of(BeeNestRecipes.FLOWERS.get(index++));
                entries.add(new BeeNestRecipes.Entry(id("breeding", child.recipe()), List.of(first, second, flower),
                        List.of(1, 1, 2), child.offspring(), BeeNestRecipes.FEE, true));
            }
        }
        return List.copyOf(entries);
    }

    static List<BeeNestRecipes.Entry> pollination(List<RecipeHolder<ItemConversionRecipe>> recipes) {
        if (!BuiltInRegistries.ITEM.containsKey(FEEDER)) return List.of();
        var feeder = Ingredient.of(BuiltInRegistries.ITEM.get(FEEDER));
        var entries = new LinkedHashMap<PollinationKey, BeeNestRecipes.Entry>();
        var conflicts = new HashSet<PollinationKey>();
        for (var holder : recipes.stream().sorted(Comparator.comparing(RecipeHolder::id, BY_ID)).toList()) {
            var recipe = holder.value();
            if (!beeEgg(recipe.output) || !(recipe.chance > 0)) continue;
            for (var source : recipe.ingredient.getItems()) {
                if (!beeEgg(source) || !recipe.ingredient.test(source)) continue;
                for (var provider : recipe.getBees()) {
                    var species = species(provider);
                    if (species == null) continue;
                    var pollen = BeeCreator.getSpawnEgg(species);
                    if (pollen.isEmpty()) continue;
                    var sourceKey = AEItemKey.of(source);
                    var pollenKey = AEItemKey.of(pollen);
                    if (sourceKey.equals(pollenKey)) continue;
                    var key = new PollinationKey(sourceKey, pollenKey);
                    var variant = id("pollination", holder.id()).withSuffix("/" + path(species) + "/" + path(eggIdentity(source)));
                    var entry = new BeeNestRecipes.Entry(variant, List.of(eggIngredient(source), eggIngredient(pollen), feeder),
                            List.of(1, 1, 1), recipe.output, BeeNestRecipes.FEE);
                    var existing = entries.putIfAbsent(key, entry);
                    if (existing != null && !ItemStack.matches(existing.output(), entry.output())) conflicts.add(key);
                }
            }
        }
        conflicts.forEach(entries::remove);
        return List.copyOf(entries.values());
    }

    private static boolean beeEgg(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var item = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (item.equals(CONFIGURABLE_EGG)) {
            var data = stack.get(DataComponents.ENTITY_DATA);
            if (data == null || !"productivebees:configurable_bee".equals(data.copyTag().getString("id"))) return false;
            var species = eggIdentity(stack);
            return !species.equals(item) && !BeeCreator.getSpawnEgg(species).isEmpty();
        }
        return stack.is(Items.BEE_SPAWN_EGG) || stack.getItem() instanceof SpawnEggItem
                && "productivebees".equals(item.getNamespace()) && item.getPath().startsWith("spawn_egg_");
    }

    private static ResourceLocation eggIdentity(ItemStack stack) {
        var item = BuiltInRegistries.ITEM.getKey(stack.getItem());
        var data = stack.get(DataComponents.ENTITY_DATA);
        if (item.equals(CONFIGURABLE_EGG) && data != null) {
            var species = ResourceLocation.tryParse(data.copyTag().getString("type"));
            if (species != null) return species;
        }
        return item;
    }

    private static Ingredient eggIngredient(ItemStack egg) {
        var data = egg.get(DataComponents.ENTITY_DATA);
        if (data == null) return DataComponentIngredient.of(true, egg);
        return DataComponentIngredient.of(false, DataComponentPredicate.builder().expect(DataComponents.ENTITY_DATA, data).build(), egg.getItem());
    }

    private static ResourceLocation species(BeeIngredient bee) { return bee == null ? null : bee.getBeeType(); }
    private static ResourceLocation id(String kind, ResourceLocation source) {
        return ResourceLocation.fromNamespaceAndPath("ae2mm", "bee_nest/" + kind + "/" + path(source));
    }
    private static String path(ResourceLocation id) { return id.getNamespace() + "/" + id.getPath(); }
    private BeeNestBreeding() {}
}
