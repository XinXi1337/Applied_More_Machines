package com.appliedmoremachines.sieve;

import appeng.api.stacks.AEItemKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;

/** 仅为筛出的矿物碎块、石子和金粒合矿 */
public final class SieveCompaction {
    private record Key(AEItemKey input, int width) {}
    private record Candidate(int order, RecipeHolder<CraftingRecipe> holder) {}
    private record IngredientKey(Item item, int width) {}

    private static final class Cache {
        private final Map<Key, Optional<AEItemKey>> outputs = new ConcurrentHashMap<>();
        private volatile RecipeIndex index;

        private RecipeIndex index(RecipeManager manager) {
            var current = index;
            if (current != null) return current;
            synchronized (this) {
                if (index == null) index = new RecipeIndex(manager);
                return index;
            }
        }

        private Optional<AEItemKey> output(Level level, RecipeManager manager, AEItemKey input, int width) {
            var key = new Key(input, width);
            var cached = outputs.get(key);
            return cached != null ? cached : outputs.computeIfAbsent(key, ignored -> findOutput(level, manager, this, input, width));
        }
    }

    private static final class RecipeIndex {
        private final Map<IngredientKey, List<Candidate>> byIngredient = new HashMap<>();
        private final List<Candidate> fallback = new ArrayList<>();

        private RecipeIndex(RecipeManager manager) {
            int order = 0;
            for (var holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
                var candidate = new Candidate(order++, holder);
                var recipe = holder.value();
                // 仅索引原版形状和无序配方，自定义匹配仍按原顺序执行
                if (recipe.getClass() != ShapedRecipe.class && recipe.getClass() != ShapelessRecipe.class) {
                    fallback.add(candidate);
                    continue;
                }
                var ingredients = recipe.getIngredients();
                if (ingredients.stream().anyMatch(ingredient -> ingredient.isCustom())) {
                    fallback.add(candidate);
                    continue;
                }
                int count = (int) ingredients.stream().filter(ingredient -> !ingredient.isEmpty()).count();
                int width = count == 4 ? 2 : count == 9 ? 3 : 0;
                if (width == 0) continue;
                if (recipe instanceof ShapedRecipe shaped && (shaped.getWidth() != width || shaped.getHeight() != width)) continue;
                if (recipe instanceof ShapelessRecipe && ingredients.size() != count) continue;
                var first = ingredients.stream().filter(ingredient -> !ingredient.isEmpty()).findFirst().orElseThrow();
                var seen = new HashSet<Item>();
                for (var stack : first.getItems()) if (seen.add(stack.getItem()))
                    byIngredient.computeIfAbsent(new IngredientKey(stack.getItem(), width), ignored -> new ArrayList<>()).add(candidate);
            }
        }

        private CraftingRecipe firstMatch(Level level, CraftingInput grid, Item item, int width) {
            var indexed = byIngredient.getOrDefault(new IngredientKey(item, width), List.of());
            int i = 0, j = 0;
            while (i < indexed.size() || j < fallback.size()) {
                var candidate = j == fallback.size() || i < indexed.size() && indexed.get(i).order() < fallback.get(j).order()
                        ? indexed.get(i++) : fallback.get(j++);
                var recipe = candidate.holder().value();
                if (recipe.matches(grid, level)) return recipe;
            }
            return null;
        }
    }

    private static final Map<RecipeManager, Cache> CACHE = new WeakHashMap<>();

    private SieveCompaction() {}

    public static synchronized void invalidate() { CACHE.clear(); }
    public static synchronized void invalidate(RecipeManager manager) { CACHE.remove(manager); }

    public static void pack(Level level, Map<AEItemKey, Long> drops, Map<AEItemKey, Long> held, Map<AEItemKey, Long> pending) {
        if (drops.isEmpty()) return;
        var manager = level == null ? null : level.getRecipeManager();
        Cache cache = null;
        for (var entry : drops.entrySet()) {
            var key = entry.getKey();
            AEItemKey output = null;
            int count = 4;
            if (manager != null) {
                if (key.getItem() == Items.GOLD_NUGGET) {
                    if (key.equals(AEItemKey.of(Items.GOLD_NUGGET))) {
                        output = AEItemKey.of(Items.GOLD_INGOT);
                        count = 9;
                    }
                } else if (isSieveMaterial(key.getItem())) {
                    if (cache == null) cache = cacheFor(manager);
                    output = cache.output(level, manager, key, 2).orElse(null);
                }
            }
            long total = entry.getValue() + held.getOrDefault(key, 0L);
            held.remove(key);
            if (output == null) pending.merge(key, total, Long::sum);
            else {
                long groups = total / count;
                if (groups > 0) pending.merge(output, groups, Long::sum);
                long rest = total % count;
                if (rest > 0) held.put(key, rest);
            }
        }
    }

    private static boolean isSieveMaterial(Item item) {
        var id = BuiltInRegistries.ITEM.getKey(item);
        return "exdeorum".equals(id.getNamespace()) && (id.getPath().endsWith("_ore_chunk")
                || id.getPath().endsWith("_pebble") || id.getPath().equals("pebble"));
    }

    public static Optional<AEItemKey> result(Level level, AEItemKey input, int width) {
        var manager = level.getRecipeManager();
        return cacheFor(manager).output(level, manager, input, width);
    }

    private static synchronized Cache cacheFor(RecipeManager manager) {
        return CACHE.computeIfAbsent(manager, ignored -> new Cache());
    }

    private static Optional<AEItemKey> findOutput(Level level, RecipeManager manager, Cache cache, AEItemKey input, int width) {
        var stack = input.toStack();
        var grid = CraftingInput.of(width, width, Collections.nCopies(width * width, stack));
        var recipe = width == 2 || width == 3 ? cache.index(manager).firstMatch(level, grid, input.getItem(), width)
                : manager.getRecipeFor(RecipeType.CRAFTING, grid, level).map(RecipeHolder::value).orElse(null);
        if (recipe == null || recipe.isSpecial() || recipe.getIngredients().stream().filter(i -> !i.isEmpty()).count() != width * width
                || recipe.getRemainingItems(grid).stream().anyMatch(remaining -> !remaining.isEmpty())) return Optional.empty();
        var output = recipe.assemble(grid, level.registryAccess());
        if (output.isEmpty() || output.getCount() != 1 || ItemStack.isSameItemSameComponents(output, stack)) return Optional.empty();
        return Optional.of(AEItemKey.of(output));
    }
}
