package com.appliedmoremachines.laser;

import java.util.*;
import appeng.api.stacks.AEFluidKey;
import com.appliedmoremachines.processing.MachineProcessingRecipe;
import com.appliedmoremachines.processing.MachineProcessingRecipes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.minecraft.core.registries.BuiltInRegistries;

/** Imports only loaded IF fluid-drill recipes; catalyst structures replace entity/environment checks. */
public final class FluidLaserRecipes {
    public record Entry(ResourceLocation id, int lane, FluidStack fluid, double energy, Ingredient lens) {
        public Entry { fluid = fluid.copy(); }
        public Entry(ResourceLocation id, int lane, FluidStack fluid) {
            this(id, lane, fluid.copyWithAmount(10), FluidLaserProcessor.COST, Ingredient.EMPTY);
        }
        @Override public FluidStack fluid() { return fluid.copy(); }
    }
    private record Cache(RecipeManager manager, Object loaded, List<Entry> entries) {}
    private static final Map<Level, Cache> CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    public static void invalidate() { CACHE.clear(); }
    public static List<Entry> all(Level level) {
        if (level == null) return List.of();
        Cache cached = CACHE.get(level);
        var manager = level.getRecipeManager();
        var loaded = manager.getRecipes();
        if (cached != null && cached.manager == manager && cached.loaded == loaded) return cached.entries;
        var catalog = MachineProcessingRecipes.forMachine(level, "fluid_laser");
        var entries = new ArrayList<Entry>();
        for (var holder : catalog.additions()) {
            var rule = holder.value();
            var stack = rule.outputs().getFirst();
            entries.add(new Entry(holder.id(), Integer.parseInt(rule.operation()), ((AEFluidKey)stack.what()).toStack((int) stack.amount()),
                    rule.energy() < 0 ? FluidLaserProcessor.COST : rule.energy(), MachineProcessingRecipe.ingredient(rule.inputs().getFirst())));
        }
        for (var entry : decode(loaded)) if (catalog.allows(entry.id())) entries.add(new Entry(entry.id(), entry.lane(), entry.fluid(),
                catalog.energy(entry.id(), entry.energy()), entry.lens()));
        var result = List.copyOf(entries);
        CACHE.put(level, new Cache(manager, loaded, result));
        return result;
    }
    public static List<Entry> decode(Collection<? extends RecipeHolder<?>> recipes) {
        List<Entry> entries = new ArrayList<>();
        for (var holder : recipes) {
            Object value = holder.value();
            if (!value.getClass().getName().equals("com.buuz135.industrial.recipe.LaserDrillFluidRecipe")) continue;
            try {
                Ingredient catalyst = (Ingredient) value.getClass().getField("catalyst").get(value);
                SizedFluidIngredient output = (SizedFluidIngredient) value.getClass().getField("output").get(value);
                FluidStack[] fluids = output.getFluids();
                // A fluid tag with multiple alternatives is not a deterministic output.
                if (fluids.length != 1 || fluids[0].isEmpty()) continue;
                for (int lane = 0; lane < 3; lane++) {
                    var id = FluidLaserSlots.expected(FluidLaserSlots.LENS + lane);
                    if (BuiltInRegistries.ITEM.containsKey(id)
                            && catalyst.test(new ItemStack(BuiltInRegistries.ITEM.get(id))))
                        entries.add(new Entry(holder.id(), lane, fluids[0]));
                }
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Optional IF API mismatch produces no fallback recipe and no hard class linkage.
            }
        }
        entries.sort(Comparator.comparing(e -> e.id().toString()));
        return List.copyOf(entries);
    }
    private FluidLaserRecipes() {}
}
