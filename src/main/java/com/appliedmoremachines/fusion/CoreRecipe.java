package com.appliedmoremachines.fusion;

import com.appliedmoremachines.CraftingCoreBlockEntity;
import com.appliedmoremachines.processing.IngredientAllocation;
import com.appliedmoremachines.processing.SeedRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;

/** A loaded fusion recipe, with all optional API calls confined to its result callback. */
public record CoreRecipe(ResourceLocation id, Ingredient catalyst, int catalystCount, int tier,
        long energyFE, List<Part> parts, ResultFactory factory) {
    public CoreRecipe { parts = List.copyOf(parts); }
    public int materialKinds() {
        return com.appliedmoremachines.processing.RecipeSpecificity.kinds(java.util.stream.Stream.concat(
                java.util.stream.Stream.of(catalyst), parts.stream().map(Part::ingredient)));
    }
    public record Part(Ingredient ingredient, int count, boolean consume) {}
    public record Plan(ItemStack result, List<ItemStack> materialsAfter, ItemStack centerAfter) {}
    public record Batch(List<ItemStack> results, List<ItemStack> materialsAfter, ItemStack centerAfter) {
        public int copies() { return results.size(); }
    }
    private record Step(ItemStack result, List<ItemStack> materialsAfter, ItemStack centerAfter,
            List<ItemStack> returns) {}
    @FunctionalInterface public interface ResultFactory {
        ItemStack assemble(Level level, HolderLookup.Provider registries, ItemStack center, List<ItemStack> materials, int tier);
    }

    public static boolean accepts(Ingredient ingredient, int count, ItemStack stack) {
        return count > 0 && SeedRecipe.acceptsIngredient(ingredient, stack.copyWithCount(count));
    }

    private static boolean available(Ingredient ingredient, int count) {
        return count > 0 && count <= 64 && !ingredient.hasNoItems()
                && java.util.Arrays.stream(ingredient.getItems()).anyMatch(stack -> accepts(ingredient, count, stack));
    }

    public boolean available() {
        return tier >= 0 && tier <= 3 && energyFE >= 0
                && available(catalyst, catalystCount)
                && parts.stream().allMatch(part -> available(part.ingredient, part.count));
    }

    /** Compact source recipes for JEI only; source matching still receives every original entry. */
    public List<Part> displayParts() {
        List<Part> display = new ArrayList<>();
        for (Part part : parts) {
            int remaining = part.count;
            int limit = java.util.Arrays.stream(part.ingredient.getItems())
                    .filter(stack -> accepts(part.ingredient, part.count, stack))
                    .mapToInt(ItemStack::getMaxStackSize).min().orElse(1);
            for (int i = 0; i < display.size() && remaining > 0; i++) {
                Part existing = display.get(i);
                // Full predicate equality preserves tags, custom components and consume behavior.
                if (existing.consume == part.consume && existing.ingredient.equals(part.ingredient)) {
                    int move = Math.min(remaining, Math.max(0, limit - existing.count));
                    if (move > 0) {
                        display.set(i, new Part(existing.ingredient, existing.count + move, existing.consume));
                        remaining -= move;
                    }
                }
            }
            while (remaining > 0) {
                int move = Math.min(remaining, limit);
                display.add(new Part(part.ingredient, move, part.consume));
                remaining -= move;
            }
        }
        return List.copyOf(display);
    }

    public Plan prepare(Level level, HolderLookup.Provider registries, Container inventory) {
        var step = prepareStep(level, registries, inventory);
        if (step == null) return null;
        int unlocked = CoreInjectors.unlocked(inventory.getItem(CraftingCoreBlockEntity.INJECTOR_SLOT));
        int machines = inventory instanceof CoreInventory core ? core.parallelLimit() : 1;
        for (var stack : step.returns()) if (!returnRemainder(step.materialsAfter(), stack, unlocked, machines)) return null;
        return new Plan(step.result(), List.copyOf(step.materialsAfter()), step.centerAfter());
    }

    public Batch prepareBatch(Level level, HolderLookup.Provider registries, Container inventory, int limit, int machines) {
        if (limit == 1) {
            var plan = prepare(level, registries, inventory);
            return plan == null ? null : new Batch(List.of(plan.result()), plan.materialsAfter(), plan.centerAfter());
        }
        var view = workingInventory(inventory);
        int unlocked = CoreInjectors.unlocked(view.getItem(CraftingCoreBlockEntity.INJECTOR_SLOT));
        var results = new ArrayList<ItemStack>();
        var returns = new ArrayList<ItemStack>();
        Batch batch = null;
        for (int copy = 0; copy < limit; copy++) {
            var step = prepareStep(level, registries, view);
            if (step == null) break;
            // Containers returned by a fusion are not inputs to another copy of the same batch.
            var after = new ArrayList<>(step.materialsAfter().stream().map(ItemStack::copy).toList());
            returns.addAll(step.returns());
            results.add(step.result());
            boolean fits = true;
            for (var stack : returns) if (!returnRemainder(after, stack, unlocked, machines)) { fits = false; break; }
            if (fits) batch = new Batch(List.copyOf(results), List.copyOf(after), step.centerAfter());
            for (int slot = 0; slot < CraftingCoreBlockEntity.INPUT_COUNT; slot++) view.setItem(slot, step.materialsAfter().get(slot));
            view.setItem(CraftingCoreBlockEntity.CENTER_SLOT, step.centerAfter());
        }
        return batch;
    }

    private static SimpleContainer workingInventory(Container inventory) {
        var view = new SimpleContainer(CraftingCoreBlockEntity.INVENTORY_SIZE) {
            @Override public int getMaxStackSize(ItemStack stack) { return Integer.MAX_VALUE; }
        };
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) view.setItem(slot, inventory.getItem(slot).copy());
        return view;
    }

    private Step prepareStep(Level level, HolderLookup.Provider registries, Container inventory) {
        ItemStack equipment = inventory.getItem(CraftingCoreBlockEntity.INJECTOR_SLOT);
        int unlocked = CoreInjectors.unlocked(equipment);
        int installedTier = CoreInjectors.tier(equipment);
        ItemStack center = inventory.getItem(CraftingCoreBlockEntity.CENTER_SLOT);
        // Injectors unlock physical slots. Repeated recipe entries may share a stack;
        // quantity allocation below decides whether the unlocked inventory is sufficient.
        if (!available() || installedTier < tier
                || center.getCount() < catalystCount || !accepts(catalyst, catalystCount, center)) return null;
        int[] counts = new int[unlocked];
        for (int i = 0; i < counts.length; i++) counts[i] = inventory.getItem(i).getCount();
        List<boolean[]> predicates = new ArrayList<>();
        List<Integer> positions = new ArrayList<>();
        for (int partIndex = 0; partIndex < parts.size(); partIndex++) {
            Part part = parts.get(partIndex);
            boolean[] matches = new boolean[unlocked];
            for (int slot = 0; slot < unlocked; slot++) matches[slot] = accepts(part.ingredient, part.count, inventory.getItem(slot));
            for (int unit = 0; unit < part.count; unit++) { predicates.add(matches); positions.add(partIndex); }
        }
        int[] assigned = IngredientAllocation.find(counts, predicates.toArray(boolean[][]::new));
        if (assigned == null) return null;
        List<ItemStack> selected = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) selected.add(ItemStack.EMPTY);
        List<ItemStack> after = new ArrayList<>();
        for (int slot = 0; slot < 16; slot++) after.add(inventory.getItem(slot).copy());
        for (int unit = 0; unit < assigned.length; unit++) {
            int position = positions.get(unit), slot = assigned[unit];
            ItemStack stack = inventory.getItem(slot);
            if (selected.get(position).isEmpty()) selected.set(position, stack.copyWithCount(1));
            else if (ItemStack.isSameItemSameComponents(selected.get(position), stack)) selected.get(position).grow(1);
            else return null;
            if (parts.get(position).consume) after.get(slot).shrink(1);
        }
        ItemStack result = factory.assemble(level, registries, center.copyWithCount(catalystCount), selected, installedTier);
        if (result.isEmpty() || result.getCount() > result.getMaxStackSize()) return null;
        var returns = new ArrayList<ItemStack>();
        for (int part = 0; part < parts.size(); part++) {
            ItemStack used = selected.get(part);
            if (parts.get(part).consume && used.hasCraftingRemainingItem()) {
                for (int unit = 0; unit < used.getCount(); unit++) {
                    returns.add(used.copyWithCount(1).getCraftingRemainingItem());
                }
            }
        }
        if (center.hasCraftingRemainingItem()) {
            for (int unit = 0; unit < catalystCount; unit++) {
                returns.add(center.copyWithCount(1).getCraftingRemainingItem());
            }
        }
        ItemStack centerAfter = center.copyWithCount(center.getCount() - catalystCount);
        return new Step(result.copy(), after, centerAfter, returns);
    }

    /** Resolve an automatic batch, not the first globally known catalyst (which may be another recipe's material). */
    public List<ItemStack> automaticLayout(Level level, HolderLookup.Provider registries, Container inventory) {
        int machines = inventory instanceof CoreInventory core ? core.parallelLimit() : 1;
        int unlocked = CoreInjectors.unlocked(inventory.getItem(CraftingCoreBlockEntity.INJECTOR_SLOT));
        if (CoreInjectors.tier(inventory.getItem(CraftingCoreBlockEntity.INJECTOR_SLOT)) < tier) return null;
        List<ItemStack> supplied = new ArrayList<>();
        for (int slot = 0; slot < unlocked; slot++) supplied.add(inventory.getItem(slot).copy());
        supplied.add(inventory.getItem(CraftingCoreBlockEntity.CENTER_SLOT).copy());
        for (ItemStack candidate : supplied) {
            if (!accepts(catalyst, catalystCount, candidate) || catalystCount > candidate.getMaxStackSize()) continue;
            int matching = supplied.stream().filter(stack -> ItemStack.isSameItemSameComponents(candidate, stack))
                    .mapToInt(ItemStack::getCount).sum();
            int maximum = Math.min(machines, Math.min(matching, CoreInventory.materialLimit(candidate, machines)) / catalystCount);
            for (int copies = maximum; copies > 0; copies--) {
                var layout = automaticLayout(level, registries, inventory, candidate, supplied, unlocked, machines, copies * catalystCount);
                if (layout != null) return layout;
            }
        }
        return null;
    }

    private List<ItemStack> automaticLayout(Level level, HolderLookup.Provider registries, Container inventory,
            ItemStack candidate, List<ItemStack> supplied, int unlocked, int machines, int count) {
        List<ItemStack> remaining = supplied.stream().map(ItemStack::copy).toList();
        int needed = count;
        for (ItemStack stack : remaining) {
            if (needed > 0 && ItemStack.isSameItemSameComponents(candidate, stack)) {
                int take = Math.min(needed, stack.getCount()); stack.shrink(take); needed -= take;
            }
        }
        if (needed != 0) return null;
        List<ItemStack> packed = new ArrayList<>();
        for (int slot = 0; slot < unlocked; slot++) packed.add(ItemStack.EMPTY);
        for (ItemStack stack : remaining) if (!returnRemainder(packed, stack, unlocked, machines)) return null;
        var view = workingInventory(inventory);
        for (int slot = 0; slot < unlocked; slot++) view.setItem(slot, packed.get(slot).copy());
        view.setItem(CraftingCoreBlockEntity.CENTER_SLOT, candidate.copyWithCount(count));
        var step = prepareStep(level, registries, view);
        if (step == null) return null;
        for (var stack : step.returns()) if (!returnRemainder(step.materialsAfter(), stack, unlocked, machines)) return null;
        List<ItemStack> layout = new ArrayList<>();
        for (int slot = 0; slot <= CraftingCoreBlockEntity.CENTER_SLOT; slot++) layout.add(view.getItem(slot).copy());
        return List.copyOf(layout);
    }

    private static boolean returnRemainder(List<ItemStack> after, ItemStack offered, int unlocked, int machines) {
        ItemStack remaining = offered.copy();
        for (int pass = 0; pass < 2; pass++) for (int slot = 0; slot < unlocked && !remaining.isEmpty(); slot++) {
            ItemStack existing = after.get(slot);
            if (pass == 0 && !existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, remaining)) {
                int move = Math.max(0, Math.min(remaining.getCount(), CoreInventory.materialLimit(existing, machines) - existing.getCount()));
                existing.grow(move); remaining.shrink(move);
            } else if (pass == 1 && existing.isEmpty()) {
                int move = Math.min(remaining.getCount(), CoreInventory.materialLimit(remaining, machines));
                after.set(slot, remaining.copyWithCount(move)); remaining.shrink(move);
            }
        }
        return remaining.isEmpty();
    }
}
