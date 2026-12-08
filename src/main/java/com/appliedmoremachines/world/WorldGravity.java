package com.appliedmoremachines.world;

import appeng.api.stacks.AEKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

public final class WorldGravity {
    public static final String MOD = "ae2_gvt";
    public static final int COLLECTOR = 1, DETECTOR = 2, BLACK = 4, FLUIX = 8, WHITE = 16;
    public static final int PARADOX_SETUP = BLACK | FLUIX | WHITE;
    public static final int ALL = COLLECTOR | DETECTOR | PARADOX_SETUP;
    public static final int BREAK_TICKS = 10, RESET_TICKS = 5;
    public static final int RESTORED_TICKS = 5;
    public static final ResourceLocation EXPLOSION = id("explosion"), CONVERSION = id("hole_conversion");

    public enum Operation {
        NONE(0, 0, 0), BLACK_COLLAPSE(0, BLACK, 128), WHITE_COLLAPSE(0, WHITE, 128),
        BLACK_GROW(DETECTOR, BLACK, 64), WHITE_GROW(DETECTOR, WHITE, 64),
        BLACK_CONVERT(DETECTOR, BLACK, 0), WHITE_CONVERT(DETECTOR, WHITE, 0),
        PARADOX(PARADOX_SETUP, BLACK | WHITE, 0), BLACK_FORM(0, BLACK, 0), WHITE_FORM(0, WHITE, 0);

        public final int required, holes, particles;
        Operation(int required, int holes, int particles) {
            this.required = required;
            this.holes = holes;
            this.particles = particles;
        }
        public boolean unlocked(int upgrades) { return (upgrades & required) == required; }
        public int produced(int upgrades) { return (upgrades & COLLECTOR) == 0 ? 0 : particles; }
        public boolean white() { return holes == WHITE; }
        public static Operation read(String name) {
            try { return valueOf(name); }
            catch (IllegalArgumentException ignored) { return NONE; }
        }
    }

    private WorldGravity() {}
    public static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath(MOD, name); }
    public static boolean loaded() { return ModList.get() != null && ModList.get().isLoaded(MOD); }
    public static ItemStack item(String name) { return WorldRecipes.item(MOD + ":" + name); }
    public static Optional<Block> block(String name) { return BuiltInRegistries.BLOCK.getOptional(id(name)); }

    public static int upgrade(ItemStack stack) {
        if (!loaded() || stack.isEmpty()) return 0;
        return switch (BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()) {
            case "ae2_gvt:graviton_collector" -> COLLECTOR;
            case "ae2_gvt:gravity_wave_detector" -> DETECTOR;
            case "ae2_gvt:black_hole" -> BLACK;
            case "ae2:fluix_block" -> FLUIX;
            case "ae2_gvt:white_hole" -> WHITE;
            default -> 0;
        };
    }

    public static AEKey key(boolean white) { return loaded() ? Keys.VALUES[white ? 1 : 0] : null; }

    private static final class Keys {
        static final AEKey[] VALUES = read();
        private static AEKey[] read() {
            try {
                var type = Class.forName("com.lumina.ae2_gvt.graviton.GravitonKey");
                return new AEKey[]{(AEKey) type.getField("GRAVITON").get(null), (AEKey) type.getField("ANTIGRAVITON").get(null)};
            } catch (ReflectiveOperationException | LinkageError | ClassCastException ex) {
                com.mojang.logging.LogUtils.getLogger().warn("Could not resolve Gravity Tech ME keys for the World Interaction Machine", ex);
                return new AEKey[2];
            }
        }
    }

    public static void addBuiltins(List<WorldRecipes.Entry> out) {
        if (!loaded()) return;
        add(out, "collapse_black_hole", WorldRecipes.Kind.EXPLOSION, item("black_hole"), 1,
                item("chaos_matter"), Operation.BLACK_COLLAPSE);
        add(out, "collapse_white_hole", WorldRecipes.Kind.EXPLOSION, item("white_hole"), 1,
                item("chaos_matter"), Operation.WHITE_COLLAPSE);
        add(out, "gravity_crystal", WorldRecipes.Kind.GRAVITY, WorldRecipes.item("minecraft:cobblestone"), 4,
                item("gravity_crystal"), Operation.BLACK_GROW);
        add(out, "antigravity_crystal", WorldRecipes.Kind.GRAVITY, WorldRecipes.item("minecraft:stone"), 4,
                item("antigravity_crystal"), Operation.WHITE_GROW);
        add(out, "budding_paradox", WorldRecipes.Kind.GRAVITY, item("paradox_crystal_seed"), 1,
                item("almost_flawless_budding_paradox"), Operation.PARADOX);
        var crystal = item("paradox_crystal");
        if (!crystal.isEmpty()) add(out, "paradox_crystal", WorldRecipes.Kind.GRAVITY,
                item("almost_flawless_budding_paradox"), 1, crystal.copyWithCount(8), Operation.NONE);
    }

    private static void add(List<WorldRecipes.Entry> out, String name, WorldRecipes.Kind kind, ItemStack input,
                            int count, ItemStack result, Operation operation) {
        if (input.isEmpty() || result.isEmpty() || operation.particles > 0 && key(operation.white()) == null) return;
        out.add(new WorldRecipes.Entry("ae2mm:gravity/" + name, kind,
                List.of(new WorldRecipes.Need(Ingredient.of(input), count, true, ItemStack.EMPTY)),
                List.of(result), null, 0, kind.cost, 0, operation));
    }

    @SuppressWarnings("unchecked")
    public static void collect(List<WorldRecipes.Entry> out, String id, Recipe<?> recipe, ResourceLocation type) {
        if (!loaded()) return;
        try {
            var api = recipe.getClass();
            if (EXPLOSION.equals(type)) {
                var needs = new ArrayList<WorldRecipes.Need>();
                needs.add(WorldRecipes.Need.of((Ingredient) api.getMethod("center").invoke(recipe)));
                for (var sized : (List<SizedIngredient>) api.getMethod("ingredients").invoke(recipe)) {
                    needs.add(new WorldRecipes.Need(sized.ingredient(), sized.count(), true, ItemStack.EMPTY));
                }
                var results = new ArrayList<>((List<ItemStack>) api.getMethod("results").invoke(recipe));
                var block = (Optional<ResourceLocation>) api.getMethod("block").invoke(recipe);
                var operation = Operation.NONE;
                if (block.isPresent()) {
                    var stack = WorldRecipes.item(block.get().toString());
                    if (stack.isEmpty()) return;
                    results.addFirst(stack);
                    if (block.get().equals(id("black_hole"))) operation = Operation.BLACK_FORM;
                    if (block.get().equals(id("white_hole"))) operation = Operation.WHITE_FORM;
                }
                if (needs.size() <= 9 && !results.isEmpty() && results.size() <= 3) out.add(new WorldRecipes.Entry(id,
                        WorldRecipes.Kind.EXPLOSION, List.copyOf(needs), List.copyOf(results), null,
                        (int) api.getMethod("priority").invoke(recipe), WorldRecipes.Kind.EXPLOSION.cost, 0, operation));
            } else if (CONVERSION.equals(type)) {
                var hole = ((Enum<?>) api.getMethod("hole").invoke(recipe)).name();
                var operation = switch (hole) {
                    case "BLACK" -> Operation.BLACK_CONVERT;
                    case "WHITE" -> Operation.WHITE_CONVERT;
                    default -> Operation.NONE;
                };
                if (operation == Operation.NONE) return;
                var kind = WorldRecipes.Kind.GRAVITY;
                out.add(new WorldRecipes.Entry(id, kind,
                        List.of(WorldRecipes.Need.of((Ingredient) api.getMethod("ingredient").invoke(recipe))),
                        List.of((ItemStack) api.getMethod("result").invoke(recipe)), null, 0, kind.cost, 0, operation));
            }
        } catch (ReflectiveOperationException | LinkageError | ClassCastException ex) {
            com.mojang.logging.LogUtils.getLogger().warn("Could not read Gravity Tech recipe {}", id, ex);
        }
    }
}
