package com.appliedmoremachines.beenest;

import com.appliedmoremachines.processing.MachineProcessingRecipe;
import com.appliedmoremachines.processing.MachineProcessingRecipes;
import cy.jdkdigital.productivebees.common.recipe.BeeSpawningRecipe;
import cy.jdkdigital.productivebees.init.ModRecipeTypes;
import cy.jdkdigital.productivebees.util.BeeCreator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.WeakHashMap;
import java.util.function.IntFunction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;

/** Loaded only by the Productive Bees gated machine. */
public final class BeeNestRecipes {
    public static final String MACHINE = MachineProcessingRecipe.BEE_NEST;
    public static final int BASE_TICKS = 160;
    public static final int FEE = 64_000;
    private static final ResourceLocation HONEY_TREAT = ResourceLocation.parse("productivebees:honey_treat");
    static final List<Item> FLOWERS = List.of(Items.ROSE_BUSH, Items.POPPY, Items.DANDELION, Items.BLUE_ORCHID,
            Items.OXEYE_DAISY, Items.CORNFLOWER, Items.LILY_OF_THE_VALLEY, Items.SUNFLOWER);
    private static final Map<RecipeManager, Snapshot> CACHE = new WeakHashMap<>();

    public record Entry(ResourceLocation id, List<Ingredient> inputs, List<Integer> amounts, ItemStack output, double fee,
                        boolean interchangeableParents) {
        public Entry(ResourceLocation id, List<Ingredient> inputs, List<Integer> amounts, ItemStack output, double fee) {
            this(id, inputs, amounts, output, fee, false);
        }
        public Entry {
            inputs = List.copyOf(inputs);
            amounts = List.copyOf(amounts);
            output = output.copy();
        }
        public boolean accepts(int slot, ItemStack stack) {
            return inputs.get(slot).test(stack) || interchangeableParents && slot < 2 && inputs.get(1 - slot).test(stack);
        }
        public boolean matches(IntFunction<ItemStack> inventory) {
            return matches(inventory, false) || interchangeableParents && matches(inventory, true);
        }
        private boolean matches(IntFunction<ItemStack> inventory, boolean swapped) {
            for (int slot = 0; slot < inputs.size(); slot++) {
                int input = swapped && slot < 2 ? 1 - slot : slot;
                var present = inventory.apply(slot);
                if (present.getCount() < amounts.get(input) || !inputs.get(input).test(present)) return false;
            }
            return true;
        }
        @Override public ItemStack output() { return output.copy(); }
    }

    private record Snapshot(Object loaded, List<Entry> entries) {}
    private record Source(ResourceLocation recipe, ResourceLocation nest, Ingredient bait, ResourceLocation species, ItemStack egg) {}
    private record Combination(ResourceLocation nest, ResourceLocation species, Ingredient bait) {}

    public static synchronized List<Entry> all(Level level) {
        if (level == null) return List.of();
        var manager = level.getRecipeManager();
        var loaded = manager.getRecipes();
        var cached = CACHE.get(manager);
        if (cached != null && cached.loaded() == loaded) return cached.entries();
        var rules = MachineProcessingRecipes.forMachine(level, MACHINE);
        var entries = new ArrayList<Entry>();
        for (var holder : rules.additions()) {
            var rule = holder.value();
            var inputs = rule.inputs().stream().map(MachineProcessingRecipe::item).toList();
            var output = MachineProcessingRecipe.item(rule.outputs().getFirst());
            entries.add(new Entry(holder.id(), rule.itemInputs(),
                    inputs.stream().map(ItemStack::getCount).toList(), output,
                    rule.energy() < 0 ? FEE : rule.energy()));
        }
        var defaults = new ArrayList<Entry>();
        if (BuiltInRegistries.ITEM.containsKey(HONEY_TREAT)) {
            defaults.add(vanillaBee());
            defaults.addAll(eggConversions());
        }
        if (ModRecipeTypes.BEE_SPAWNING_TYPE.isBound())
            defaults.addAll(nativeEntries(manager.getAllRecipesFor(ModRecipeTypes.BEE_SPAWNING_TYPE.get())));
        if (ModRecipeTypes.BEE_BREEDING_TYPE.isBound())
            defaults.addAll(BeeNestBreeding.breeding(manager.getAllRecipesFor(ModRecipeTypes.BEE_BREEDING_TYPE.get())));
        if (ModRecipeTypes.ITEM_CONVERSION_TYPE.isBound())
            defaults.addAll(BeeNestBreeding.pollination(manager.getAllRecipesFor(ModRecipeTypes.ITEM_CONVERSION_TYPE.get())));
        for (var entry : defaults) if (rules.allows(entry.id())) entries.add(new Entry(entry.id(), entry.inputs(), entry.amounts(),
                entry.output(), rules.energy(entry.id(), entry.fee()), entry.interchangeableParents()));
        var result = List.copyOf(entries);
        CACHE.put(manager, new Snapshot(loaded, result));
        return result;
    }

    static Entry vanillaBee() {
        return new Entry(ResourceLocation.parse("ae2mm:bee_nest/vanilla_bee"),
                List.of(Ingredient.of(Items.BEE_NEST), Ingredient.of(BuiltInRegistries.ITEM.get(HONEY_TREAT)),
                        Ingredient.of(Items.ROSE_BUSH)), List.of(1, 1, 1), new ItemStack(Items.BEE_SPAWN_EGG), FEE);
    }

    private static List<Entry> eggConversions() {
        var recipes = new ArrayList<Entry>();
        var egg = Ingredient.of(Items.BEE_SPAWN_EGG);
        var treat = Ingredient.of(BuiltInRegistries.ITEM.get(HONEY_TREAT));
        addConfigurableEgg(recipes, "skeletal", egg, Ingredient.of(Items.BONE), treat);
        addConfigurableEgg(recipes, "zombie", egg, Ingredient.of(Items.ROTTEN_FLESH), treat);
        addConfigurableEgg(recipes, "sugarbag", egg, Ingredient.of(Items.SUGAR), treat);
        addConfigurableEgg(recipes, "ribbeet", egg,
                Ingredient.of(Items.OCHRE_FROGLIGHT, Items.VERDANT_FROGLIGHT, Items.PEARLESCENT_FROGLIGHT), treat);
        addConfigurableEgg(recipes, "amber", egg, Ingredient.of(Items.HONEY_BLOCK), treat);
        addCuckooEgg(recipes, "blue_banded", "neon_cuckoo", treat);
        addCuckooEgg(recipes, "ashy_mining", "nomad", treat);
        return recipes;
    }

    private static void addConfigurableEgg(List<Entry> recipes, String species, Ingredient egg, Ingredient material, Ingredient treat) {
        var output = BeeCreator.getSpawnEgg(ResourceLocation.fromNamespaceAndPath("productivebees", species));
        if (output.isEmpty() || !BuiltInRegistries.ITEM.getKey(output.getItem())
                .equals(ResourceLocation.parse("productivebees:spawn_egg_configurable_bee"))) return;
        addEggConversion(recipes, species, List.of(egg, material, treat), output);
    }

    private static void addCuckooEgg(List<Entry> recipes, String host, String species, Ingredient treat) {
        var input = dedicatedEgg(host);
        var output = dedicatedEgg(species);
        if (!input.isEmpty() && !output.isEmpty()) addEggConversion(recipes, species,
                List.of(Ingredient.of(input), treat, Ingredient.of(ItemTags.FLOWERS)), output);
    }

    private static ItemStack dedicatedEgg(String species) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("productivebees", "spawn_egg_" + species + "_bee")));
    }

    private static void addEggConversion(List<Entry> recipes, String species, List<Ingredient> inputs, ItemStack output) {
        recipes.add(new Entry(ResourceLocation.fromNamespaceAndPath("ae2mm", "bee_nest/egg_conversion/" + species),
                inputs, List.of(1, 1, 1), output, FEE));
    }

    public static List<Entry> nativeEntries(List<RecipeHolder<BeeSpawningRecipe>> recipes) {
        return nativeEntries(recipes, BeeCreator::getSpawnEgg);
    }

    static List<Entry> nativeEntries(List<RecipeHolder<BeeSpawningRecipe>> recipes,
            java.util.function.Function<ResourceLocation, ItemStack> eggFactory) {
        var sources = new ArrayList<Source>();
        var speciesByNest = new HashMap<ResourceLocation, TreeSet<ResourceLocation>>();
        for (var holder : recipes) {
            var recipe = holder.value();
            var bait = recipe.spawnItem;
            if (bait.isEmpty()) {
                if (!BuiltInRegistries.ITEM.containsKey(HONEY_TREAT)) continue;
                bait = Ingredient.of(BuiltInRegistries.ITEM.get(HONEY_TREAT));
            }
            if (bait.hasNoItems()) continue;
            for (var result : recipe.output) {
                var bee = result.get();
                if (bee == null || bee.getBeeType() == null) continue;
                var species = bee.getBeeType();
                var egg = eggFactory.apply(species);
                if (egg.isEmpty()) continue;
                for (var nestStack : recipe.ingredient.getItems()) {
                    if (nestStack.isEmpty() || !recipe.ingredient.test(nestStack)) continue;
                    var nest = BuiltInRegistries.ITEM.getKey(nestStack.getItem());
                    sources.add(new Source(holder.id(), nest, bait, species, egg));
                    speciesByNest.computeIfAbsent(nest, ignored -> new TreeSet<>(Comparator.comparing(ResourceLocation::toString))).add(species);
                }
            }
        }
        var result = new ArrayList<Entry>();
        var seen = new HashSet<Combination>();
        var ids = new HashSet<ResourceLocation>();
        sources.sort(Comparator.comparing((Source s) -> s.nest().toString())
                .thenComparing(s -> s.species().toString()).thenComparing(s -> s.recipe().toString()));
        for (var source : sources) {
            int index = speciesByNest.get(source.nest()).headSet(source.species()).size();
            if (index >= FLOWERS.size() || !seen.add(new Combination(source.nest(), source.species(), source.bait()))) continue;
            var id = ResourceLocation.fromNamespaceAndPath("ae2mm", "bee_nest/" + path(source.recipe()) + "/nest/"
                    + path(source.nest()) + "/bee/" + path(source.species()));
            if (!ids.add(id)) continue;
            result.add(new Entry(id, List.of(Ingredient.of(BuiltInRegistries.ITEM.get(source.nest())), source.bait(),
                    Ingredient.of(FLOWERS.get(index))), List.of(1, 1, 1), source.egg(), FEE));
        }
        return List.copyOf(result);
    }

    private static String path(ResourceLocation id) { return id.getNamespace() + "/" + id.getPath(); }
    private BeeNestRecipes() {}
}
