package com.appliedmoremachines.hammer;

import appeng.api.stacks.AEItemKey;
import com.appliedmoremachines.sieve.SieveCompaction;
import com.appliedmoremachines.AppliedMoreMachines;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import net.neoforged.fml.ModList;

public final class HammerRecipes {
    private static final List<String> TIERS = List.of("wooden", "stone", "iron", "golden", "diamond", "netherite");
    private static final int[] PARALLEL = {64, 128, 192, 256, 320, 576};
    private static final String MOD = "exdeorum";
    private static final Map<RecipeManager, Catalog> CACHE = new WeakHashMap<>();
    private static final Catalog EMPTY = new Catalog(Map.of(), List.of(), List.of(), List.of());

    public record Tool(int parallel, boolean normal, boolean compressed) {
        boolean accepts(boolean heavy) { return heavy ? compressed : normal; }
    }
    private static final Tool MACE = new Tool(576, true, true);
    private static final Map<String, Tool> TOOLS;
    static {
        var tools = new HashMap<String, Tool>();
        for (int i = 0; i < TIERS.size(); i++) {
            tools.put(TIERS.get(i) + "_hammer", new Tool(PARALLEL[i], true, false));
            tools.put("compressed_" + TIERS.get(i) + "_hammer", new Tool(PARALLEL[i], false, true));
        }
        TOOLS = Map.copyOf(tools);
    }
    public static Tool tool(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.is(Items.MACE)) return MACE;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return MOD.equals(id.getNamespace()) ? TOOLS.get(id.getPath()) : null;
    }
    public record Entry(ResourceLocation id, Ingredient input, ItemStack output, NumberProvider amount, boolean compressed) {}
    public record Catalog(Map<Item, List<Entry>> indexed, List<Entry> custom, List<ItemStack> choices, List<Entry> entries) {
        public Entry find(ItemStack input, Tool tool) {
            if (input.isEmpty()) return null;
            for (var entry : indexed.getOrDefault(input.getItem(), List.of()))
                if ((tool == null || tool.accepts(entry.compressed())) && entry.input().test(input)) return entry;
            for (var entry : custom)
                if ((tool == null || tool.accepts(entry.compressed())) && entry.input().test(input)) return entry;
            return null;
        }
        public boolean accepts(ItemStack input) { return find(input, null) != null; }
    }
    public static synchronized void invalidate() { CACHE.clear(); }
    public static synchronized void invalidate(RecipeManager manager) { CACHE.remove(manager); }
    public static synchronized Catalog get(Level level) {
        if (level == null || ModList.get() == null || !ModList.get().isLoaded(MOD)) return EMPTY;
        var manager = level.getRecipeManager();
        return CACHE.computeIfAbsent(manager, key -> read(level, key));
    }
    private static Catalog read(Level level, RecipeManager manager) {
        var recipes = manager.getRecipes().stream().filter(holder -> {
            var type = BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType());
            return type != null && MOD.equals(type.getNamespace())
                    && (type.getPath().equals("hammer") || type.getPath().equals("compressed_hammer"));
        }).toList();
        if (recipes.isEmpty()) return EMPTY;
        try {
            var nativeType = Class.forName("thedarkcolour.exdeorum.recipe.ProbabilityRecipe");
            var ingredientField = nativeType.getField("ingredient");
            var resultField = nativeType.getField("result");
            var amountField = nativeType.getField("resultAmount");
            var entries = new ArrayList<Entry>();
            var indexed = new HashMap<Item, List<Entry>>();
            var custom = new ArrayList<Entry>();
            var choices = new LinkedHashMap<AEItemKey, ItemStack>();
            for (var holder : recipes) {
                var recipe = holder.value();
                if (!nativeType.isInstance(recipe)) continue;
                var ingredient = (Ingredient) ingredientField.get(recipe);
                var result = (ItemStack) resultField.get(recipe);
                if (result.isEmpty() || ingredient.getItems().length == 0) continue;
                var type = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
                boolean compressed = type.getPath().equals("compressed_hammer");
                NumberProvider amount = (NumberProvider) amountField.get(recipe);
                if (compressed && amount instanceof ConstantValue constant && constant.getFloat(null) == 9F) {
                    var packed = compressedOutput(level, result);
                    if (!packed.isEmpty()) {
                        result = packed;
                        amount = ConstantValue.exactly(1);
                    }
                }
                var entry = new Entry(holder.id(), ingredient, result.copyWithCount(1), amount, compressed);
                entries.add(entry);
                if (ingredient.isCustom()) custom.add(entry);
                var seen = new HashSet<Item>();
                for (var stack : ingredient.getItems()) {
                    if (stack.isEmpty()) continue;
                    if (seen.add(stack.getItem())) indexed.computeIfAbsent(stack.getItem(), key -> new ArrayList<>()).add(entry);
                    if (ingredient.test(stack)) choices.putIfAbsent(AEItemKey.of(stack), stack.copyWithCount(1));
                }
            }
            indexed.replaceAll((item, list) -> List.copyOf(list));
            var sorted = choices.values().stream().sorted(Comparator.comparing(s -> BuiltInRegistries.ITEM.getKey(s.getItem()))).toList();
            return new Catalog(Map.copyOf(indexed), List.copyOf(custom), sorted, List.copyOf(entries));
        } catch (ReflectiveOperationException | LinkageError ex) {
            AppliedMoreMachines.LOGGER.error("Could not read Ex Deorum hammer recipes", ex);
            return EMPTY;
        }
    }
    private static ItemStack compressedOutput(Level level, ItemStack uncompressed) {
        var id = BuiltInRegistries.ITEM.getKey(uncompressed.getItem());
        var tag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath(MOD, "compressed/" + id.getPath()));
        var expected = ResourceLocation.fromNamespaceAndPath(MOD, "compressed_" + id.getPath());
        return SieveCompaction.result(level, AEItemKey.of(uncompressed.copyWithCount(1)), 3)
                .filter(key -> key.toStack().is(tag) || expected.equals(BuiltInRegistries.ITEM.getKey(key.getItem())))
                .map(AEItemKey::toStack).orElse(ItemStack.EMPTY);
    }

    private HammerRecipes() {}
}
