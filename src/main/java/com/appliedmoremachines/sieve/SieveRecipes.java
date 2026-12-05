package com.appliedmoremachines.sieve;

import com.appliedmoremachines.AppliedMoreMachines;
import java.lang.reflect.Field;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import net.neoforged.fml.ModList;

/** Optional Ex Deorum bridge. Only Minecraft types leave the bridge. */
public final class SieveRecipes {
    public static final String MOD = "exdeorum";
    private static final Map<String, Integer> MESH_PARALLEL = Map.of(
            "string_mesh", 16, "flint_mesh", 32, "iron_mesh", 48,
            "golden_mesh", 64, "diamond_mesh", 128, "netherite_mesh", 256);
    private static final Map<RecipeManager, Catalog> CACHE = new WeakHashMap<>();
    private static final class MossRule {
        private static final net.neoforged.neoforge.common.ModConfigSpec.BooleanValue VALUE = find();
        private static net.neoforged.neoforge.common.ModConfigSpec.BooleanValue find() {
            try {
                var server = Class.forName("thedarkcolour.exdeorum.config.EConfig").getField("SERVER").get(null);
                return (net.neoforged.neoforge.common.ModConfigSpec.BooleanValue) server.getClass().getField("limitMossSieveDrops").get(server);
            } catch (ReflectiveOperationException | LinkageError exception) {
                AppliedMoreMachines.LOGGER.warn("Could not read Ex Deorum's moss sieve setting", exception);
                return null;
            }
        }
    }
    public static boolean limitMoss(ItemStack input) {
        return input.is(net.minecraft.world.item.Items.MOSS_BLOCK) && MossRule.VALUE != null && MossRule.VALUE.get();
    }

    public record Drop(ResourceLocation id, Ingredient ingredient, ItemStack result, NumberProvider amount, boolean heavy) {
        public long roll(LootContext context, RandomSource random, int fortune) {
            long amountRolled = amount.getInt(context);
            for (int i = 0; i < fortune; i++) if (random.nextFloat() < 0.3F) amountRolled += amount.getInt(context);
            return Math.max(0, amountRolled);
        }
    }
    public record Display(ItemStack material, ItemStack mesh, boolean heavy, List<Drop> drops) {}
    public record Catalog(Map<Item, List<Drop>> byMesh, Map<Item, List<Drop>> byInput,
            Set<Item> complexInputs, List<ItemStack> choices, List<Display> display) {
        public boolean accepts(ItemStack stack) {
            if (stack.isEmpty()) return false;
            var simple = byInput.get(stack.getItem());
            if (simple != null && simple.stream().anyMatch(drop -> drop.ingredient.test(stack))) return true;
            return !complexInputs.isEmpty() && complexInputs.stream().anyMatch(mesh -> byMesh.get(mesh).stream()
                    .anyMatch(drop -> drop.ingredient.test(stack)));
        }
        public List<Drop> drops(ItemStack input, ItemStack mesh) {
            if (input.isEmpty() || !isMesh(mesh)) return List.of();
            return byMesh.getOrDefault(mesh.getItem(), List.of()).stream().filter(d -> d.ingredient.test(input)).toList();
        }
    }
    private static final Catalog EMPTY = new Catalog(Map.of(), Map.of(), Set.of(), List.of(), List.of());

    public static boolean isMesh(ItemStack stack) {
        return meshParallel(stack) > 0;
    }

    public static int meshParallel(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals(MOD) ? MESH_PARALLEL.getOrDefault(id.getPath(), 0) : 0;
    }
    public static synchronized void invalidate() { CACHE.clear(); }
    public static synchronized Catalog get(Level level) {
        if (level == null || ModList.get() == null || !ModList.get().isLoaded(MOD)) return EMPTY;
        var manager = level.getRecipeManager();
        return CACHE.computeIfAbsent(manager, ignored -> read(level, manager));
    }
    private static Catalog read(Level level, RecipeManager manager) {
        var outputs = new LinkedHashMap<Item,List<Drop>>();
        var inputs = new HashMap<Item,List<Drop>>();
        var complex = new HashSet<Item>();
        var choices = new LinkedHashMap<appeng.api.stacks.AEItemKey, ItemStack>();
        var groups = new LinkedHashMap<DisplayKey, List<Drop>>();
        var recipes = manager.getRecipes().stream().filter(holder -> {
            var type = BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType());
            return type != null && type.getNamespace().equals(MOD)
                    && (type.getPath().equals("sieve") || type.getPath().equals("compressed_sieve"));
        }).toList();
        if (recipes.isEmpty()) return EMPTY;
        try {
            var type = Class.forName("thedarkcolour.exdeorum.recipe.sieve.SieveRecipe");
            Field material = type.getField("ingredient"), mesh = type.getField("mesh");
            Field amount = type.getField("resultAmount"), handOnly = type.getField("byHandOnly"), nbt = type.getField("dependsOnNbt");
            for (var holder : recipes) {
                var recipe = holder.value();
                if (!type.isInstance(recipe) || handOnly.getBoolean(recipe)) continue;
                var ingredient = (Ingredient) material.get(recipe);
                var result = recipe.getResultItem(level.registryAccess());
                if (result == null || result.isEmpty()) continue;
                var stacks = ingredient.getItems();
                if (stacks.length == 0) continue;
                var drop = new Drop(holder.id(), ingredient, result.copyWithCount(1), (NumberProvider) amount.get(recipe),
                        BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType()).getPath().equals("compressed_sieve"));
                var meshes = new HashSet<Item>();
                for (var tool : ((Ingredient) mesh.get(recipe)).getItems()) {
                    if (!isMesh(tool) || !meshes.add(tool.getItem())) continue;
                    outputs.computeIfAbsent(tool.getItem(), k -> new ArrayList<>()).add(drop);
                    if (nbt.getBoolean(recipe) || ingredient.isCustom()) complex.add(tool.getItem());
                    for (var stack : stacks) {
                        if (stack.isEmpty() || !ingredient.test(stack)) continue;
                        var key = appeng.api.stacks.AEItemKey.of(stack);
                        choices.putIfAbsent(key, stack.copyWithCount(1));
                        var list = groups.computeIfAbsent(new DisplayKey(key, tool.getItem(), drop.heavy), k -> new ArrayList<>());
                        if (!list.contains(drop)) list.add(drop);
                    }
                }
                if (!meshes.isEmpty()) for (var stack : stacks) if (!stack.isEmpty())
                    inputs.computeIfAbsent(stack.getItem(), k -> new ArrayList<>()).add(drop);
            }
        } catch (ReflectiveOperationException | LinkageError exception) {
            AppliedMoreMachines.LOGGER.error("Could not read Ex Deorum sieve recipes", exception);
            return EMPTY;
        }
        inputs.replaceAll((key, list) -> List.copyOf(list));
        outputs.replaceAll((key, list) -> List.copyOf(list));
        var display = groups.entrySet().stream().map(e -> new Display(choices.get(e.getKey().input),
                new ItemStack(e.getKey().mesh), e.getKey().heavy, List.copyOf(e.getValue()))).toList();
        var sorted = choices.values().stream().sorted(Comparator.comparing(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())).toList();
        return new Catalog(Map.copyOf(outputs), Map.copyOf(inputs), Set.copyOf(complex), sorted, display);
    }
    private record DisplayKey(appeng.api.stacks.AEItemKey input, Item mesh, boolean heavy) {}
    private SieveRecipes() {}
}