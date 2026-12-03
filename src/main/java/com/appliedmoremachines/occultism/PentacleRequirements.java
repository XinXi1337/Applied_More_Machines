package com.appliedmoremachines.occultism;

import com.appliedmoremachines.MysticProjectionMenu;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

public final class PentacleRequirements {
    private static final List<String> TIERS = List.of("foliot", "djinni", "afrit", "unbound_afrit", "marid", "unbound_marid");
    private static final Set<String> FAMILIES = Set.of("craft", "summon", "possess");
    private static final Set<ResourceLocation> CENTERS = Set.of(OccultismRecipes.id("golden_sacrificial_bowl"),
            OccultismRecipes.id("dark_golden_sacrificial_bowl"), OccultismRecipes.id("iesnium_sacrificial_bowl"),
            OccultismRecipes.id("celestial_chalice"), OccultismRecipes.id("eldritch_chalice"));
    private static final ResourceLocation BOWL = OccultismRecipes.id("sacrificial_bowl");
    private static final Map<ResourceLocation, Definition> CACHE = new LinkedHashMap<>();

    private PentacleRequirements() {}

    public static boolean center(ItemStack stack) { return CENTERS.contains(BuiltInRegistries.ITEM.getKey(stack.getItem())); }
    public static boolean bowl(ItemStack stack) { return BOWL.equals(BuiltInRegistries.ITEM.getKey(stack.getItem())); }

    public static boolean accepts(Container inventory, int slot, ItemStack stack) {
        boolean center = center(stack), bowl = bowl(stack);
        if (!center && !bowl) return true;
        for (int i = 0; i < MysticProjectionMenu.MATERIAL_SLOTS; i++) {
            if (i != slot && (center ? center(inventory.getItem(i)) : bowl(inventory.getItem(i)))) return false;
        }
        return true;
    }

    public record Check(ResourceLocation selected, List<ItemStack> required, List<ItemStack> missing, boolean available) {
        public boolean ready() { return available && missing.isEmpty(); }
    }

    public static Check select(OccultismRecipes.Entry recipe, Container supplies) {
        if (recipe.fire()) return new Check(null, List.of(), List.of(), true);
        Check base = null;
        for (var id : candidates(recipe.pentacle())) {
            var definition = definition(id);
            if (definition == null) continue;
            var check = definition.check(id, recipe.materials().size(), supplies);
            if (check.ready()) return check;
            if (id.equals(recipe.pentacle())) base = check;
        }
        return base == null ? new Check(recipe.pentacle(), List.of(), List.of(), false) : base;
    }

    public static List<ResourceLocation> candidates(ResourceLocation id) {
        if (!id.getNamespace().equals("occultism")) return List.of(id);
        int split = id.getPath().indexOf('_');
        if (split < 0) return List.of(id);
        String series = id.getPath().substring(0, split);
        int min = TIERS.indexOf(id.getPath().substring(split + 1));
        if (min < 0 || !FAMILIES.contains(series)) return List.of(id);
        var result = new ArrayList<ResourceLocation>();
        for (int i = TIERS.size() - 1; i >= min; i--) result.add(OccultismRecipes.id(series + "_" + TIERS.get(i)));
        return List.copyOf(result);
    }

    static synchronized Definition definition(ResourceLocation id) {
        var shape = OccultismRecipes.shape(id);
        if (shape == null) { CACHE.remove(id); return null; }
        var saved = CACHE.get(id);
        if (saved != null && saved.identity == shape.identity()) return saved;
        try {
            var api = OccultismRecipes.PentacleApi.API;
            var size = shape.size();
            if (size.getX() > 64 || size.getZ() > 64 || size.getY() > 16) return null;
            var nativeMatchers = (Object[][][])api.matchers.get(shape.identity());
            var requirements = new LinkedHashMap<Object, Requirement>();
            for (int y = 0; y < size.getY(); y++) for (int z = 0; z < size.getZ(); z++) for (int x = 0; x < size.getX(); x++) {
                var pos = new BlockPos(x, y, z);
                var state = shape.view().getBlockState(pos);
                var matcher = nativeMatchers[x][y][z];
                if (state.isAir() || !(boolean)api.required.invoke(matcher)) continue;
                var blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                if (CENTERS.contains(blockId) || blockId.equals(OccultismRecipes.id("dark_iesnium_sacrificial_bowl")) || blockId.equals(BOWL)) continue;
                boolean chalk = blockId.getNamespace().equals("occultism") && blockId.getPath().startsWith("chalk_glyph_");
                var existing = requirements.get(matcher);
                if (existing != null) {
                    if (!chalk) requirements.put(matcher, existing.more());
                    continue;
                }
                var acceptable = new LinkedHashSet<Item>();
                var predicate = api.predicate.invoke(matcher);
                if (chalk) {
                    for (var key : BuiltInRegistries.ITEM.keySet()) {
                        if (!key.getNamespace().equals("occultism") || !key.getPath().startsWith("chalk_")) continue;
                        var glyph = BuiltInRegistries.BLOCK.getOptional(OccultismRecipes.id("chalk_glyph_" + key.getPath().substring(6))).orElse(null);
                        if (glyph != null && matches(predicate, shape.view(), pos, glyph.defaultBlockState())) acceptable.add(BuiltInRegistries.ITEM.get(key));
                    }
                } else for (var block : BuiltInRegistries.BLOCK) {
                    if (block.asItem() != Items.AIR && matches(predicate, shape.view(), pos, block.defaultBlockState())) acceptable.add(block.asItem());
                }
                Item icon = chalk ? BuiltInRegistries.ITEM.get(OccultismRecipes.id("chalk_" + blockId.getPath().substring(12))) : state.getBlock().asItem();
                if (icon == Items.AIR || !acceptable.contains(icon)) icon = acceptable.stream().findFirst().orElse(Items.AIR);
                requirements.put(matcher, new Requirement(Set.copyOf(acceptable), icon, 1, chalk));
            }
            var definition = new Definition(shape.identity(), List.copyOf(requirements.values()));
            CACHE.put(id, definition);
            return definition;
        } catch (ReflectiveOperationException | RuntimeException ex) { return null; }
    }

    private static boolean matches(Object predicate, BlockGetter getter, BlockPos pos, BlockState state) throws ReflectiveOperationException {
        return (boolean)OccultismRecipes.PentacleApi.API.test.invoke(predicate, getter, pos, state);
    }

    private record Requirement(Set<Item> accepts, Item icon, int count, boolean reusable) {
        Requirement more() { return new Requirement(accepts, icon, count + 1, reusable); }
    }

    record Definition(Object identity, List<Requirement> parts) {
        Check check(ResourceLocation id, int bowls, Container supplies) {
            var items = new LinkedHashMap<Item, Integer>();
            if (supplies != null) for (int i = 0; i < MysticProjectionMenu.MATERIAL_SLOTS; i++) {
                var stack = supplies.getItem(i);
                if (!stack.isEmpty()) items.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
            var required = new LinkedHashMap<Item, Integer>();
            var missing = new LinkedHashMap<Item, Integer>();
            var selectedCenter = items.keySet().stream().filter(item -> center(new ItemStack(item))).findFirst()
                    .orElse(BuiltInRegistries.ITEM.get(OccultismRecipes.id("golden_sacrificial_bowl")));
            required.put(selectedCenter, 1);
            if (items.getOrDefault(selectedCenter, 0) < 1) missing.put(selectedCenter, 1);
            var bowl = BuiltInRegistries.ITEM.get(BOWL);
            if (bowls > 0) required.put(bowl, bowls);
            if (items.getOrDefault(bowl, 0) < bowls) missing.put(bowl, bowls - items.getOrDefault(bowl, 0));
            var demands = new ArrayList<Requirement>();
            for (var part : parts) {
                if (part.reusable) {
                    var present = items.keySet().stream().filter(part.accepts::contains).findFirst().orElse(null);
                    required.putIfAbsent(present == null ? part.icon : present, 1);
                    if (present == null) missing.putIfAbsent(part.icon, 1);
                } else for (int i = 0; i < part.count; i++) demands.add(part);
            }
            var units = new ArrayList<Item>();
            items.forEach((item, count) -> {
                if (demands.stream().anyMatch(d -> d.accepts.contains(item))) {
                    for (int i = 0; i < Math.min(count, demands.size()); i++) units.add(item);
                }
            });
            int[] allocated = new int[units.size()];
            java.util.Arrays.fill(allocated, -1);
            boolean[] found = new boolean[demands.size()];
            for (int i = 0; i < demands.size(); i++) found[i] = assign(i, demands, units, allocated, new boolean[units.size()]);
            for (int i = 0; i < allocated.length; i++) if (allocated[i] >= 0) required.merge(units.get(i), 1, Integer::sum);
            for (int i = 0; i < found.length; i++) if (!found[i]) {
                var icon = demands.get(i).icon;
                required.merge(icon, 1, Integer::sum);
                missing.merge(icon, 1, Integer::sum);
            }
            return new Check(id, stacks(required), stacks(missing), !missing.containsKey(Items.AIR));
        }
    }

    private static List<ItemStack> stacks(Map<Item, Integer> amounts) {
        return amounts.entrySet().stream().filter(e -> e.getKey() != Items.AIR)
                .map(e -> new ItemStack(e.getKey(), e.getValue())).toList();
    }

    private static boolean assign(int requirement, List<Requirement> needs, List<Item> units, int[] allocated, boolean[] visited) {
        for (int i = 0; i < units.size(); i++) {
            if (visited[i] || !needs.get(requirement).accepts.contains(units.get(i))) continue;
            visited[i] = true;
            if (allocated[i] < 0 || assign(allocated[i], needs, units, allocated, visited)) {
                allocated[i] = requirement;
                return true;
            }
        }
        return false;
    }
}
