package com.appliedmoremachines.occultism;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.crafting.pattern.AEProcessingPattern;
import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.factory.FactoryAmounts;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;

public final class OccultismRecipes {
    private static final Set<String> CRAFT = Set.of("craft", "craft_with_spirit_name", "craft_miner_spirit", "upgrade");
    private static final Set<String> SUMMON = Set.of("summon", "summon_tamed", "summon_wild", "summon_spirit_with_job", "summon_with_chance_of_chicken_tamed");
    private static final Map<Level, Cache> CACHES = new WeakHashMap<>();
    private static long generation;

    private OccultismRecipes() {}
    public static boolean loaded() { var mods = ModList.get(); return mods != null && mods.isLoaded("occultism") && mods.isLoaded("modonomicon"); }
    public static synchronized void invalidate() { generation++; CACHES.clear(); }
    static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("occultism", path); }

    public record Entry(ResourceLocation id, ResourceLocation pentacle, Ingredient center, List<Ingredient> materials,
            Ingredient tool, ItemStack output, boolean named, boolean upgrade, long energy, int ticks) {
        public boolean fire() { return pentacle == null; }
        public List<Ingredient> inputs() {
            var inputs = new ArrayList<Ingredient>();
            inputs.add(center);
            inputs.addAll(materials);
            if (!tool.isEmpty()) inputs.add(tool);
            return inputs;
        }
    }

    public record Match(Entry recipe, Map<AEKey, Long> inputs, Map<AEKey, Long> outputs, Map<AEKey, Long> returns) {}
    public record Catalog(long version, List<Entry> entries, Map<Item, List<Entry>> byOutput) {
        public Entry byId(String id) { return entries.stream().filter(e -> e.id().toString().equals(id)).findFirst().orElse(null); }
    }
    private record Cache(RecipeManager manager, Object recipes, Catalog catalog) {}
    private static final Catalog EMPTY = new Catalog(0, List.of(), Map.of());

    public static synchronized Catalog catalog(Level level) {
        if (level == null || !loaded()) return EMPTY;
        var manager = level.getRecipeManager();
        var recipes = manager.getRecipes();
        var cache = CACHES.get(level);
        if (cache != null && cache.manager == manager && cache.recipes == recipes) return cache.catalog;
        var entries = new ArrayList<Entry>();
        for (var holder : recipes) {
            var recipe = holder.value();
            var type = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
            if (id("spirit_fire").equals(type)) {
                var ingredients = recipe.getIngredients();
                var result = recipe.getResultItem(level.registryAccess());
                if (ingredients.size() == 1 && usable(ingredients.getFirst()) && result != null && !result.isEmpty()) {
                    entries.add(new Entry(holder.id(), null, ingredients.getFirst(), List.of(), Ingredient.EMPTY, result.copy(), false, false, 1_000, 1));
                }
            } else if (id("ritual").equals(type) && Native.RITUAL != null) {
                try { Native.RITUAL.add(level, holder, entries); }
                catch (ReflectiveOperationException | RuntimeException ex) {
                    AppliedMoreMachines.LOGGER.warn("Could not import Occultism recipe {}", holder.id(), ex);
                }
            }
        }
        entries.sort(java.util.Comparator.comparing(Entry::id));
        var byOutput = new HashMap<Item, List<Entry>>();
        entries.forEach(entry -> byOutput.computeIfAbsent(entry.output().getItem(), ignored -> new ArrayList<>()).add(entry));
        var result = new Catalog(++generation, List.copyOf(entries), Map.copyOf(byOutput));
        CACHES.put(level, new Cache(manager, recipes, result));
        return result;
    }

    private static boolean usable(Ingredient ingredient) { return ingredient != null && !ingredient.isEmpty() && !ingredient.hasNoItems(); }

    public static Match match(Catalog catalog, IPatternDetails details) {
        if (!(details instanceof AEProcessingPattern pattern)) return null;
        var inputs = FactoryAmounts.of(pattern.getSparseInputs());
        var outputs = FactoryAmounts.of(pattern.getOutputs());
        if (outputs.size() != 1 || !(outputs.keySet().iterator().next() instanceof AEItemKey key)) return null;
        for (var recipe : catalog.byOutput().getOrDefault(key.getItem(), List.of())) {
            var match = match(recipe, inputs, outputs);
            if (match != null) return match;
        }
        return null;
    }

    public static Match match(Entry recipe, Map<AEKey, Long> inputs, Map<AEKey, Long> outputs) {
        var needed = recipe.inputs();
        if (inputs.values().stream().mapToLong(Long::longValue).sum() != needed.size()) return null;
        var stacks = new ArrayList<ItemStack>();
        for (var e : inputs.entrySet()) {
            if (!(e.getKey() instanceof AEItemKey key) || e.getValue() < 1 || e.getValue() > needed.size()) return null;
            for (int i = 0; i < e.getValue(); i++) stacks.add(key.toStack(1));
        }
        // Try each center so a broad extra ingredient cannot steal the name-bearing item.
        for (int center = 0; center < stacks.size(); center++) {
            var centerStack = stacks.get(center);
            if (!recipe.center().test(centerStack)) continue;
            var result = output(recipe, centerStack);
            if (!matchesOutput(recipe, result, outputs)) continue;
            var other = new ArrayList<>(stacks);
            other.remove(center);
            int[] allocation = allocate(other, needed.subList(1, needed.size()));
            if (allocation == null) continue;
            var returns = new LinkedHashMap<AEKey, Long>();
            for (int i = 0; i < allocation.length; i++) {
                if (!recipe.tool().isEmpty() && allocation[i] == allocation.length - 1) {
                    returns.merge(AEItemKey.of(other.get(i)), 1L, Long::sum);
                }
            }
            return new Match(recipe, Map.copyOf(inputs), Map.copyOf(outputs), Map.copyOf(returns));
        }
        return null;
    }

    private static boolean matchesOutput(Entry recipe, ItemStack result, Map<AEKey, Long> outputs) {
        if (result.isEmpty()) return false;
        if (Map.of(AEItemKey.of(result), (long) result.getCount()).equals(outputs)) return true;
        // Older patterns may have captured a native miner before its item filled the default fields.
        // Do not normalize arbitrary different names, stats or other data on the expected output.
        if (!isMiner(result) || outputs.size() != 1) return false;
        var output = outputs.entrySet().iterator().next();
        if (!(output.getKey() instanceof AEItemKey key) || key.getItem() != result.getItem()
                || output.getValue() != result.getCount()) return false;
        var offered = key.toStack(result.getCount());
        offered.getMaxStackSize();
        return ItemStack.matches(result, offered);
    }

    private static boolean isMiner(ItemStack stack) {
        for (Class<?> type = stack.getItem().getClass(); type != null; type = type.getSuperclass()) {
            if (type.getName().equals("com.klikli_dev.occultism.common.item.spirit.MinerSpiritItem")) return true;
        }
        return false;
    }

    private static int[] allocate(List<ItemStack> stacks, List<Ingredient> needed) {
        int[] byIngredient = new int[needed.size()];
        java.util.Arrays.fill(byIngredient, -1);
        for (int i = 0; i < stacks.size(); i++) if (!assign(i, stacks, needed, byIngredient, new boolean[needed.size()])) return null;
        int[] byStack = new int[stacks.size()];
        for (int i = 0; i < byIngredient.length; i++) byStack[byIngredient[i]] = i;
        return byStack;
    }

    private static boolean assign(int stack, List<ItemStack> stacks, List<Ingredient> needed, int[] found, boolean[] seen) {
        for (int i = 0; i < needed.size(); i++) {
            if (seen[i] || !needed.get(i).test(stacks.get(stack))) continue;
            seen[i] = true;
            if (found[i] < 0 || assign(found[i], stacks, needed, found, seen)) {
                found[i] = stack;
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    public static ItemStack output(Entry recipe, ItemStack activation) {
        var result = recipe.output().copy();
        if (recipe.upgrade()) {
            var rarity = result.get(DataComponents.RARITY);
            int durability = result.getMaxDamage();
            result.applyComponents(activation.getComponents());
            if (durability > 0) result.set(DataComponents.MAX_DAMAGE, durability);
            if (rarity != null) result.set(DataComponents.RARITY, rarity);
        }
        if (isMiner(result)) result.getMaxStackSize();
        if (!recipe.named()) return result;
        var component = (DataComponentType<String>)BuiltInRegistries.DATA_COMPONENT_TYPE.get(id("spirit_name"));
        if (component == null) return ItemStack.EMPTY;
        var value = activation.get(component);
        if (value == null || value.isBlank()) {
            // The ancient miner uses an unnamed dimension core, not a bound book.
            // Its AE output needs one stable name shared by the preview, pattern and result.
            if (!id("ritual/misc_miner_ancient_eldritch").equals(recipe.id())) return ItemStack.EMPTY;
            value = "Ancient Eldritch";
        }
        result.set(component, value);
        return result;
    }

    private static final class Native {
        static final Ritual RITUAL = Ritual.create();
    }

    private record Ritual(Method kind, Method pentacle, Method activation, Method sacrifice, Method tool,
            Method entity, Method entityTag, Method nbt, Method copies, Method command, Method job) {
        static Ritual create() {
            try {
                var type = Class.forName("com.klikli_dev.occultism.crafting.recipe.RitualRecipe");
                return new Ritual(type.getMethod("getRitualType"), type.getMethod("getPentacleId"), type.getMethod("getActivationItem"),
                        type.getMethod("requiresSacrifice"), type.getMethod("getItemToUse"), type.getMethod("getEntityToSummon"),
                        type.getMethod("getEntityTagToSummon"), type.getMethod("getEntityNbt"), type.getMethod("getSummonNumber"),
                        type.getMethod("getCommand"), type.getMethod("getSpiritJobType"));
            } catch (ReflectiveOperationException | LinkageError ex) {
                AppliedMoreMachines.LOGGER.warn("Occultism ritual API unavailable", ex);
                return null;
            }
        }

        @SuppressWarnings("unchecked")
        void add(Level level, net.minecraft.world.item.crafting.RecipeHolder<?> holder, List<Entry> entries) throws ReflectiveOperationException {
            var source = holder.value();
            var ritualKind = (ResourceLocation)kind.invoke(source);
            if (!ritualKind.getNamespace().equals("occultism")) return;
            String path = ritualKind.getPath();
            if (!CRAFT.contains(path) && !SUMMON.contains(path)) return;
            if (command.invoke(source) instanceof String text && !text.isBlank()) return;
            var array = List.copyOf(source.getIngredients());
            var center = (Ingredient)activation.invoke(source);
            var held = (Ingredient)tool.invoke(source);
            if (!usable(center) || array.stream().anyMatch(i -> !usable(i)) || held != null && !held.isEmpty() && !usable(held)) return;
            if (held == null) held = Ingredient.EMPTY;
            var altar = (ResourceLocation)pentacle.invoke(source);
            if (altar == null) return;
            long energy = (boolean)sacrifice.invoke(source) ? 72_000_000L : 8_000_000L;
            var preview = source.getResultItem(level.registryAccess());
            if (CRAFT.contains(path)) {
                if (preview != null && !preview.isEmpty()) entries.add(new Entry(holder.id(), altar, center, array, held,
                        preview.copy(), path.equals("craft_with_spirit_name") || path.equals("craft_miner_spirit"), path.equals("upgrade"), energy, 160));
                return;
            }
            var fixed = (EntityType<?>)entity.invoke(source);
            var tag = (TagKey<EntityType<?>>)entityTag.invoke(source);
            var entities = new java.util.LinkedHashSet<EntityType<?>>();
            if (fixed != null) entities.add(fixed);
            if (tag != null) BuiltInRegistries.ENTITY_TYPE.getTagOrEmpty(tag).forEach(value -> entities.add(value.value()));
            if (path.equals("summon_with_chance_of_chicken_tamed")) entities.add(EntityType.CHICKEN);
            int count = Math.max(1, (int) copies.invoke(source));
            for (var target : entities) {
                var egg = SpawnEggItem.byId(target);
                var entityId = BuiltInRegistries.ENTITY_TYPE.getKey(target);
                if (egg == null) {
                    var registered = BuiltInRegistries.ITEM.getOptional(id("spawn_egg/" + entityId.getPath())).orElse(null);
                    if (entityId.getNamespace().equals("occultism") && registered instanceof SpawnEggItem spawn) egg = spawn;
                }
                if (egg == null) continue;
                var output = new ItemStack(egg, count);
                var entityData = nbt.invoke(source) instanceof CompoundTag data ? data.copy() : new CompoundTag();
                if (path.equals("summon_spirit_with_job") && job.invoke(source) instanceof ResourceLocation jobId) {
                    var jobData = entityData.getCompound("spiritJob");
                    jobData.putString("factoryId", jobId.toString());
                    entityData.put("spiritJob", jobData);
                }
                if (!entityData.isEmpty()) {
                    entityData.putString("id", entityId.toString());
                    output.set(DataComponents.ENTITY_DATA, CustomData.of(entityData));
                }
                var recipeId = entities.size() == 1 ? holder.id()
                        : holder.id().withSuffix("/" + entityId.getNamespace() + "/" + entityId.getPath());
                entries.add(new Entry(recipeId, altar, center, array, held, output, false, false, energy, 160));
            }
        }
    }

    // Use the data-synchronized definition on either side, never the current JEI hologram.
    public record Shape(BlockAndTintGetter view, Vec3i size, Object identity) {}
    public static Shape shape(ResourceLocation id) {
        if (!loaded() || id == null || PentacleApi.API == null) return null;
        try {
            var api = PentacleApi.API;
            var shape = api.lookup.invoke(api.get.invoke(null), id);
            return shape instanceof BlockAndTintGetter view ? new Shape(view, (Vec3i)api.size.invoke(shape), shape) : null;
        } catch (ReflectiveOperationException | RuntimeException ex) { return null; }
    }

    static final class PentacleApi {
        static final PentacleApi API = create();
        final Method get, lookup, size, predicate, test, required;
        final Field matchers;
        private PentacleApi(Class<?> api, Class<?> shape, Class<?> dense, Class<?> matcher, Class<?> tri) throws ReflectiveOperationException {
            get = api.getMethod("get"); lookup = api.getMethod("getMultiblock", ResourceLocation.class); size = shape.getMethod("getSize");
            predicate = matcher.getMethod("getStatePredicate"); required = matcher.getMethod("countsTowardsTotalBlocks");
            test = tri.getMethod("test", Object.class, Object.class, Object.class);
            matchers = dense.getDeclaredField("stateMatchers"); matchers.setAccessible(true);
        }
        private static PentacleApi create() {
            try {
                String p = "com.klikli_dev.modonomicon.";
                return new PentacleApi(Class.forName(p + "api.ModonomiconAPI"), Class.forName(p + "api.multiblock.Multiblock"),
                        Class.forName(p + "multiblock.DenseMultiblock"), Class.forName(p + "api.multiblock.StateMatcher"),
                        Class.forName(p + "api.multiblock.TriPredicate"));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                AppliedMoreMachines.LOGGER.warn("Modonomicon pentacle API unavailable", ex);
                return null;
            }
        }
    }
}
