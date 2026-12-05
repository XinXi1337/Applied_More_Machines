package com.appliedmoremachines.sieve;

import appeng.api.stacks.AEItemKey;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/** Only sieve ore chunks, pebbles and gold nuggets can be packed here. */
public final class SieveCompaction {
    private record Key(AEItemKey input, int width) {}
    private record Rule(int count, AEItemKey output) {}
    private static final class PackingRules extends LinkedHashMap<AEItemKey, Optional<Rule>> {
        private static final int LIMIT = 2048;
        private PackingRules() { super(16, 0.75F, true); }
        @Override protected boolean removeEldestEntry(Map.Entry<AEItemKey, Optional<Rule>> eldest) {
            return size() > LIMIT;
        }
    }
    private record Cache(Object recipes, Map<Key, Optional<AEItemKey>> outputs, PackingRules packingRules) {
        private synchronized Rule rule(Level level, RecipeManager manager, AEItemKey input) {
            var cached = packingRules.get(input);
            if (cached == null) {
                cached = findRule(level, manager, input);
                packingRules.put(input, cached);
            }
            return cached.orElse(null);
        }
        private synchronized Optional<AEItemKey> output(Level level, RecipeManager manager, AEItemKey input, int width) {
            return outputs.computeIfAbsent(new Key(input, width), key -> findOutput(level, manager, input, width));
        }
    }
    private static final Map<RecipeManager, Cache> CACHE = new WeakHashMap<>();

    private SieveCompaction() {}

    public static synchronized void invalidate() { CACHE.clear(); }

    public static void pack(Level level, Map<AEItemKey, Long> drops, Map<AEItemKey, Long> held, Map<AEItemKey, Long> pending) {
        if (drops.isEmpty()) return;
        var manager = level == null ? null : level.getRecipeManager();
        var cache = manager == null ? null : cacheFor(manager);
        drops.forEach((key, amount) -> {
            var rule = cache == null ? null : cache.rule(level, manager, key);
            long total = amount + held.getOrDefault(key, 0L);
            held.remove(key);
            if (rule == null) pending.merge(key, total, Long::sum);
            else {
                long groups = total / rule.count();
                if (groups > 0) pending.merge(rule.output(), groups, Long::sum);
                long rest = total % rule.count();
                if (rest > 0) held.put(key, rest);
            }
        });
    }

    private static Optional<Rule> findRule(Level level, RecipeManager manager, AEItemKey key) {
        var input = key.toStack();
        if (input.is(Items.GOLD_NUGGET) && ItemStack.isSameItemSameComponents(input, new ItemStack(Items.GOLD_NUGGET)))
            return Optional.of(new Rule(9, AEItemKey.of(Items.GOLD_INGOT)));
        var id = BuiltInRegistries.ITEM.getKey(input.getItem());
        if (!"exdeorum".equals(id.getNamespace()) || !(id.getPath().endsWith("_ore_chunk")
                || id.getPath().endsWith("_pebble") || id.getPath().equals("pebble"))) return Optional.empty();
        return findOutput(level, manager, key, 2).map(output -> new Rule(4, output));
    }

    public static Optional<AEItemKey> result(Level level, AEItemKey input, int width) {
        var manager = level.getRecipeManager();
        return cacheFor(manager).output(level, manager, input, width);
    }

    private static synchronized Cache cacheFor(RecipeManager manager) {
        var recipes = manager.getRecipes();
        var cache = CACHE.get(manager);
        if (cache == null || cache.recipes() != recipes) {
            cache = new Cache(recipes, new HashMap<>(), new PackingRules());
            CACHE.put(manager, cache);
        }
        return cache;
    }

    private static Optional<AEItemKey> findOutput(Level level, RecipeManager manager, AEItemKey input, int width) {
        var grid = CraftingInput.of(width, width, Collections.nCopies(width * width, input.toStack()));
        return manager.getRecipeFor(RecipeType.CRAFTING, grid, level).flatMap(holder -> {
            var recipe = holder.value();
            if (recipe.isSpecial() || recipe.getIngredients().stream().filter(i -> !i.isEmpty()).count() != width * width
                    || recipe.getRemainingItems(grid).stream().anyMatch(stack -> !stack.isEmpty())) return Optional.empty();
            var output = recipe.assemble(grid, level.registryAccess());
            if (output.isEmpty() || output.getCount() != 1 || ItemStack.isSameItemSameComponents(output, input.toStack()))
                return Optional.empty();
            return Optional.of(AEItemKey.of(output));
        });
    }
}