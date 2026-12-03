package com.appliedmoremachines.dissolution;

import java.util.*;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import com.appliedmoremachines.processing.MachineProcessingRecipe;
import com.appliedmoremachines.processing.MachineProcessingRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.DataComponentFluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

/** Imports only loaded Industrial Foregoing and supported addon recipes. */
public final class DissolutionRecipes {
    public record Input(Ingredient ingredient, int count) {}

    /** A null fluid means no fluid is required (precision crafting). */
    public record Entry(ResourceLocation id, List<Ingredient> inputs, SizedFluidIngredient fluid,
                        ItemStack output, FluidStack outputFluid, double energy) {
        public Entry(ResourceLocation id, List<Ingredient> inputs, SizedFluidIngredient fluid, ItemStack output, FluidStack outputFluid) {
            this(id, inputs, fluid, output, outputFluid, DissolutionProcessor.COST);
        }
        public Entry {
            inputs = List.copyOf(inputs); output = output.copy(); outputFluid = outputFluid.copy();
        }
        /** Presentation only: preserve complete predicates and split at native stack limits. */
        public List<Input> displayInputs() {
            List<Input> result = new ArrayList<>();
            for (Ingredient ingredient : inputs) {
                int limit = Arrays.stream(ingredient.getItems()).filter(ingredient::test)
                        .mapToInt(stack -> Math.min(64, stack.getMaxStackSize())).min().orElse(1);
                boolean merged = false;
                for (int i = 0; i < result.size(); i++) {
                    Input existing = result.get(i);
                    if (existing.count < limit && existing.ingredient.equals(ingredient)) {
                        result.set(i, new Input(existing.ingredient, existing.count + 1));
                        merged = true; break;
                    }
                }
                if (!merged) result.add(new Input(ingredient, 1));
            }
            return List.copyOf(result);
        }
        public CompoundTag definition(HolderLookup.Provider lookup) {
            CompoundTag tag = new CompoundTag();
            tag.putString("Id", id.toString());
            if (energy != DissolutionProcessor.COST) tag.putDouble("Energy", energy);
            ListTag ingredients = new ListTag();
            for (Ingredient ingredient : inputs) {
                ListTag choices = new ListTag();
                for (ItemStack stack : ingredient.getItems()) choices.add(stack.save(lookup));
                ingredients.add(choices);
            }
            tag.put("Inputs", ingredients);
            tag.put("Predicates", Ingredient.CODEC.listOf().encodeStart(
                    lookup.createSerializationContext(NbtOps.INSTANCE), inputs).getOrThrow());
            if (fluid != null) {
                tag.put("FluidPredicate", SizedFluidIngredient.FLAT_CODEC.encodeStart(
                        lookup.createSerializationContext(NbtOps.INSTANCE), fluid).getOrThrow());
                ListTag fluids = new ListTag();
                for (FluidStack stack : fluid.getFluids()) fluids.add(stack.save(lookup));
                tag.put("Fluids", fluids);
            }
            if (!output.isEmpty()) tag.put("Output", output.save(lookup));
            if (!outputFluid.isEmpty()) tag.put("OutputFluid", outputFluid.save(lookup));
            return tag;
        }
    }
    private record Cache(RecipeManager manager, Object loaded, List<Entry> entries) {}
    private static final Map<Level, Cache> CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final String IFEU = "net.yxiao233.ifeu.common.recipe.";
    private static final String EXTRA = "net.yxiao233.industrialforegoingextra.common.recipes.";
    private static final Set<ResourceLocation> AIR = Set.of(
            ResourceLocation.parse("ifeu:air"), ResourceLocation.parse("industrialforegoingextra:air"));
    public static void invalidate() { CACHE.clear(); }
    public static List<Entry> all(Level level) {
        if (level == null) return List.of();
        Cache cache = CACHE.get(level);
        var manager = level.getRecipeManager();
        var loaded = manager.getRecipes();
        if (cache != null && cache.manager == manager && cache.loaded == loaded) return cache.entries;
        var rules = MachineProcessingRecipes.forMachine(level, "dissolution");
        List<Entry> entries = new ArrayList<>();
        for (var holder : rules.additions()) {
            var rule = holder.value();
            var input = fluid(rule.inputs());
            var item = rule.outputs().stream().filter(s -> s.what() instanceof AEItemKey).findFirst()
                    .map(MachineProcessingRecipe::item).orElse(ItemStack.EMPTY);
            entries.add(new Entry(holder.id(), rule.itemInputs(), input.isEmpty() ? null : fluid(input), item, fluid(rule.outputs()),
                    rule.energy() < 0 ? DissolutionProcessor.COST : rule.energy()));
        }
        for (var entry : decode(loaded)) if (rules.allows(entry.id())) entries.add(new Entry(entry.id(), entry.inputs(), entry.fluid(),
                entry.output(), entry.outputFluid(), rules.energy(entry.id(), entry.energy())));
        var result = List.copyOf(entries);
        CACHE.put(level, new Cache(manager, loaded, result));
        return result;
    }
    private static FluidStack fluid(List<appeng.api.stacks.GenericStack> stacks) {
        return stacks.stream().filter(s -> s.what() instanceof AEFluidKey).findFirst()
                .map(s -> ((AEFluidKey)s.what()).toStack((int)s.amount())).orElse(FluidStack.EMPTY);
    }
    public static List<Entry> decode(Collection<? extends RecipeHolder<?>> recipes) {
        List<Entry> entries = new ArrayList<>();
        for (RecipeHolder<?> holder : recipes) {
            try {
                Entry entry = read(holder);
                if (entry == null || entry.inputs.size() > 8 * 64
                        || entry.inputs.isEmpty() && entry.fluid == null
                        || entry.inputs.stream().anyMatch(i -> i.isEmpty() || i.hasNoItems())
                        || entry.fluid != null && (entry.fluid.amount() <= 0
                            || entry.fluid.amount() > DissolutionProcessor.CAPACITY || entry.fluid.getFluids().length == 0)
                        || entry.output.isEmpty() && entry.outputFluid.isEmpty()
                        || entry.outputFluid.getAmount() > DissolutionProcessor.CAPACITY
                        || !entry.output.isEmpty() && entry.output.getCount() > 3 * Math.min(64, entry.output.getMaxStackSize())) continue;
                entries.add(entry);
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Incompatible optional APIs must not create fallback recipes or prevent machine loading.
            }
        }
        entries.sort(Comparator.comparing(e -> e.id.toString()));
        return List.copyOf(entries);
    }
    private static Entry read(RecipeHolder<?> holder) throws ReflectiveOperationException {
        Object recipe = holder.value();
        String type = recipe.getClass().getName();
        if (type.equals("com.buuz135.industrial.recipe.DissolutionChamberRecipe")) {
            var item = (Optional<?>) field(recipe, "output");
            var liquid = (Optional<?>) field(recipe, "outputFluid");
            return new Entry(holder.id(), ingredients(recipe, "input"), (SizedFluidIngredient) field(recipe, "inputFluid"),
                    item.orElse(null) instanceof ItemStack stack ? stack : ItemStack.EMPTY,
                    liquid.orElse(null) instanceof FluidStack stack ? stack : FluidStack.EMPTY);
        }
        if (type.equals(IFEU + "InfuserRecipe") || type.equals(EXTRA + "InfuserRecipe")) {
            ItemStack input = (ItemStack) field(recipe, "input");
            if (input.isEmpty() || input.getCount() > 8 * 64) return null;
            return new Entry(holder.id(), Collections.nCopies(input.getCount(), Ingredient.of(input.copyWithCount(1))),
                    fluid((FluidStack) field(recipe, "inputFluid")), (ItemStack) field(recipe, "output"), FluidStack.EMPTY);
        }
        boolean precision = type.equals(IFEU + "PrecisionShapedRecipe") || type.equals(IFEU + "PrecisionShapelessRecipe");
        boolean fluidCrafting = type.equals(IFEU + "ShapedRecipe") || type.equals(IFEU + "ShapelessRecipe")
                || type.equals(EXTRA + "ShapedRecipe") || type.equals(EXTRA + "ShapelessRecipe");
        if (!precision && !fluidCrafting) return null;
        List<Ingredient> inputs = ingredients(recipe, "inputs").stream().filter(i -> !placeholder(i)).toList();
        // The machine deliberately treats precision crafting as 100% successful.
        return new Entry(holder.id(), inputs, precision ? null : fluid((FluidStack) field(recipe, "inputFluid")),
                (ItemStack) field(recipe, "output"), FluidStack.EMPTY);
    }
    private static Object field(Object recipe, String name) throws ReflectiveOperationException {
        return recipe.getClass().getField(name).get(recipe);
    }
    @SuppressWarnings("unchecked")
    private static List<Ingredient> ingredients(Object recipe, String field) throws ReflectiveOperationException {
        return (List<Ingredient>) field(recipe, field);
    }
    private static SizedFluidIngredient fluid(FluidStack stack) {
        return new SizedFluidIngredient(DataComponentFluidIngredient.of(true, stack), stack.getAmount());
    }
    private static boolean placeholder(Ingredient ingredient) {
        if (ingredient.isEmpty()) return true;
        ItemStack[] choices = ingredient.getItems();
        return choices.length > 0 && Arrays.stream(choices)
                .allMatch(stack -> stack.isEmpty() || AIR.contains(BuiltInRegistries.ITEM.getKey(stack.getItem())));
    }
    private DissolutionRecipes() {}
}
