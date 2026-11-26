package com.appliedmoremachines.brewing;

import java.util.*;
import appeng.api.stacks.AEItemKey;
import com.appliedmoremachines.processing.MachineProcessingRecipe;
import com.appliedmoremachines.processing.MachineProcessingRecipes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.Level;

/** Uses the same world-owned brewing service as the vanilla brewing stand. */
public final class BrewingRecipes {
    public record Entry(ResourceLocation id, ItemStack input, ItemStack ingredient, ItemStack output, boolean free, double energy) {
        public Entry(ResourceLocation id, ItemStack input, ItemStack ingredient, ItemStack output, boolean free) {
            this(id, input, ingredient, output, free, free ? 0 : BrewingProcessor.COST);
        }
    }
    private record Snapshot(MachineProcessingRecipes.Catalog rules, List<Entry> entries) {}
    private static final Map<Level, Snapshot> CACHE = new WeakHashMap<>();

    public static boolean bottle(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof PotionItem || stack.is(Items.GLASS_BOTTLE));
    }
    public static boolean accepts(PotionBrewing brewing, int slot, ItemStack stack) {
        if (slot >= 0 && slot < 3) return bottle(stack);
        return slot == 3 && !stack.isEmpty() && !bottle(stack) && brewing.isIngredient(stack);
    }
    public static ItemStack water() { return PotionContents.createItemStack(Items.POTION, Potions.WATER); }
    public static boolean accepts(Level level, int slot, ItemStack stack) {
        if (accepts(level.potionBrewing(), slot, stack)) return true;
        if (slot != 3 || stack.isEmpty() || bottle(stack)) return false;
        var key = AEItemKey.of(stack);
        return MachineProcessingRecipes.forMachine(level, "brewing").additions().stream().anyMatch(h ->
                h.value().inputs().size() == 2 && h.value().inputs().get(1).what().equals(key));
    }
    public static ItemStack result(PotionBrewing brewing, ItemStack input, ItemStack ingredient) {
        if (!bottle(input) || input.getCount() != 1) return ItemStack.EMPTY;
        if (input.is(Items.GLASS_BOTTLE)) return ingredient.isEmpty() ? water() : ItemStack.EMPTY;
        if (!accepts(brewing, 3, ingredient) || ingredient.getCount() != 1 || !brewing.hasMix(input, ingredient)) return ItemStack.EMPTY;
        ItemStack result = brewing.mix(ingredient.copy(), input.copy());
        // The machine's bottle outputs never silently discard an oversized/custom recipe result.
        return !result.isEmpty() && result.getCount() == 1 && result.getItem() instanceof PotionItem ? result.copy() : ItemStack.EMPTY;
    }
    public static List<Entry> all(Level level) {
        if (level == null) return List.of();
        synchronized (CACHE) {
            var rules = MachineProcessingRecipes.forMachine(level, "brewing");
            var cached = CACHE.get(level);
            if (cached == null || cached.rules() != rules) {
                cached = new Snapshot(rules, collect(level, rules));
                CACHE.put(level, cached);
            }
            return cached.entries();
        }
    }
    public static Entry find(Level level, ItemStack input, ItemStack ingredient) {
        var rules = MachineProcessingRecipes.forMachine(level, "brewing");
        if (!bottle(input) || input.getCount() != 1 || ingredient.getCount() > 1) return null;
        for (var holder : rules.additions()) {
            var entry = custom(holder, level);
            if (ItemStack.matches(input, entry.input()) && ItemStack.matches(ingredient, entry.ingredient())) return entry;
        }
        var output = result(level.potionBrewing(), input, ingredient);
        if (output.isEmpty()) return null;
        if (input.is(Items.GLASS_BOTTLE)) return nativeEntry(rules, id("fill_water"), input, ingredient, output, true);
        var contents = input.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        var potion = contents == null ? null : contents.potion().flatMap(net.minecraft.core.Holder::unwrapKey).orElse(null);
        var id = potion == null ? id("unregistered_mix") : potionId(input, ingredient, potion.location());
        return nativeEntry(rules, id, input, ingredient, output, false);
    }
    private static Entry custom(net.minecraft.world.item.crafting.RecipeHolder<MachineProcessingRecipe> holder, Level level) {
        var rule = holder.value();
        var input = MachineProcessingRecipe.item(rule.inputs().getFirst());
        var ingredient = rule.inputs().size() == 2 ? MachineProcessingRecipe.item(rule.inputs().get(1)) : ItemStack.EMPTY;
        boolean filling = input.is(Items.GLASS_BOTTLE) && ingredient.isEmpty();
        return new Entry(holder.id(), input, ingredient, rule.getResultItem(level.registryAccess()), filling,
                rule.energy() < 0 ? (filling ? 0 : BrewingProcessor.COST) : rule.energy());
    }
    private static ResourceLocation potionId(ItemStack input, ItemStack ingredient, ResourceLocation potion) {
        return id(BuiltInRegistries.ITEM.getKey(input.getItem()).getPath() + "/" + potion.toString().replace(':', '/')
                + "/" + BuiltInRegistries.ITEM.getKey(ingredient.getItem()).toString().replace(':', '/'));
    }
    private static Entry nativeEntry(MachineProcessingRecipes.Catalog rules, ResourceLocation id, ItemStack input,
            ItemStack ingredient, ItemStack output, boolean filling) {
        return rules.allows(id) ? new Entry(id, input, ingredient, output, filling,
                rules.energy(id, filling ? 0 : BrewingProcessor.COST)) : null;
    }
    private static List<Entry> collect(Level level, MachineProcessingRecipes.Catalog rules) {
        PotionBrewing brewing = level.potionBrewing();
        List<ItemStack> ingredients = BuiltInRegistries.ITEM.stream().filter(i -> i.isEnabled(level.enabledFeatures()))
                .map(ItemStack::new).filter(s -> accepts(brewing, 3, s)).toList();
        List<Entry> entries = new ArrayList<>();
        rules.additions().forEach(holder -> entries.add(custom(holder, level)));
        var filling = nativeEntry(rules, id("fill_water"), new ItemStack(Items.GLASS_BOTTLE), ItemStack.EMPTY, water(), true);
        if (filling != null) entries.add(filling);
        var potions = level.registryAccess().registryOrThrow(Registries.POTION);
        for (var potion : potions.holders().toList()) {
            for (Item container : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION)) {
                ItemStack input = PotionContents.createItemStack(container, potion);
                for (ItemStack ingredient : ingredients) {
                    ItemStack output = result(brewing, input, ingredient);
                    if (output.isEmpty()) continue;
                    var entry = nativeEntry(rules, potionId(input, ingredient, potion.key().location()), input.copy(), ingredient.copy(), output, false);
                    if (entry != null) entries.add(entry);
                }
            }
        }
        return List.copyOf(entries);
    }
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("ae2mm", "brewing/" + path); }
    public static void invalidate() { synchronized (CACHE) { CACHE.clear(); } }
    private BrewingRecipes() {}
}
