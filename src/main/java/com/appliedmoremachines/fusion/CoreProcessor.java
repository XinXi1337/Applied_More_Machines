package com.appliedmoremachines.fusion;

import com.appliedmoremachines.processing.MachineTime;
import com.appliedmoremachines.AdaptiveCompactFactoryBlockEntity;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.PowerUnit;
import appeng.api.networking.energy.IAEPowerStorage;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;

/** Paid work can exceed buffer capacity; never creates energy or pays again after save/load. */
public final class CoreProcessor {
    private List<CoreRecipe> orderedRecipes = List.of();
    private ResourceLocation recipeId;
    private NonNullList<ItemStack> snapshot;
    private List<CoreRecipe> matchedGeneration;
    private NonNullList<ItemStack> matchedInputs;
    private CoreRecipe matched;
    private int ticks, duration, copies;
    private double paidAE, costAE;
    public int ticks() { return ticks; }
    public int duration() { return duration; }
    public double paidAE() { return paidAE; }
    public boolean working() { return recipeId != null && (paidAE > 0 || ticks > 0); }

    public void tick(Container inventory, CoreEnergyStorage energy, List<CoreRecipe> recipes,
            Function<CoreRecipe, CoreRecipe.Plan> prepare, int requiredTicks,
            Consumer<CoreRecipe.Plan> complete, Runnable dirty) {
        tickBatch(inventory, energy, recipes, (recipe, limit) -> {
            var plan = prepare.apply(recipe);
            return plan == null ? null : new CoreRecipe.Batch(List.of(plan.result()), plan.materialsAfter(), plan.centerAfter());
        }, requiredTicks, 1, batch -> complete.accept(new CoreRecipe.Plan(batch.results().getFirst(),
                batch.materialsAfter(), batch.centerAfter())), dirty);
    }

    public void tickBatch(Container inventory, IAEPowerStorage energy, List<CoreRecipe> recipes,
            BiFunction<CoreRecipe, Integer, CoreRecipe.Batch> prepare, int requiredTicks, int limit,
            Consumer<CoreRecipe.Batch> complete, Runnable dirty) {
        int oldTicks = ticks, oldDuration = duration;
        double oldPaid = paidAE;
        ResourceLocation oldId = recipeId;
        advance(inventory, energy, recipes, prepare, requiredTicks, limit, complete);
        if (oldTicks != ticks || oldDuration != duration || oldPaid != paidAE || !Objects.equals(oldId, recipeId)) dirty.run();
    }

    private int matchedLimit;

    private void advance(Container inventory, IAEPowerStorage energy, List<CoreRecipe> recipes,
            BiFunction<CoreRecipe, Integer, CoreRecipe.Batch> prepare, int requiredTicks, int limit,
            Consumer<CoreRecipe.Batch> complete) {
        if (matchedGeneration != recipes || matchedLimit != limit || !same(matchedInputs, inventory)) {
            if (matchedGeneration != recipes) orderedRecipes = com.appliedmoremachines.processing.RecipeSpecificity.first(recipes, CoreRecipe::materialKinds);
            matchedGeneration = recipes;
            matchedLimit = limit;
            matchedInputs = copy(inventory);
            matched = orderedRecipes.stream().filter(recipe -> prepare.apply(recipe, limit) != null).findFirst().orElse(null);
        }
        if (matched == null) { reset(); return; }
        boolean sameWork = matched.id().equals(recipeId) && same(snapshot, inventory) && copies <= limit;
        var plan = prepare.apply(matched, sameWork ? copies : limit);
        if (plan == null) { reset(); matchedInputs = null; return; }
        if (!sameWork || plan.copies() != copies) {
            double requiredAE = PowerUnit.FE.convertTo(PowerUnit.AE, matched.energyFE()) * plan.copies();
            if (!Double.isFinite(requiredAE) || requiredAE < 0) { reset(); return; }
            reset(); recipeId = matched.id(); snapshot = copy(inventory); costAE = requiredAE; copies = plan.copies();
        }
        if (duration != requiredTicks) { duration = requiredTicks; ticks = 0; }
        int nextTick = MachineTime.advance(matched.id(), ticks, duration);
        double target = nextTick >= duration ? costAE : costAE * nextTick / duration;
        double due = Math.max(0, target - paidAE);
        if (due > 0) {
            double taken = energy.extractAEPower(due, Actionable.MODULATE, PowerMultiplier.ONE);
            paidAE += taken;
            if (taken < due) return;
            paidAE = Math.max(paidAE, target);
        }
        ticks = nextTick;
        if (ticks >= duration) {
            // Revalidated plan + exact full payment: commit once, preserving a100% frame.
            complete.accept(plan);
            MachineTime.completed(copies);
            recipeId = null; snapshot = null; paidAE = 0; costAE = 0; copies = 0; matchedInputs = null;
        }
    }

    /** A completed product waits in the shared center slot; it must not be crafted as another input. */
    public void idle(Runnable dirty) {
        if (recipeId != null || ticks != 0 || duration != 0) { reset(); dirty.run(); }
    }
    private void reset() { recipeId = null; snapshot = null; ticks = 0; duration = 0; copies = 0; paidAE = 0; costAE = 0; }
    private static boolean same(List<ItemStack> items, Container inventory) {
        if (items == null || items.size() != 18) return false;
        for (int i = 0; i < 18; i++) if (!ItemStack.matches(items.get(i), inventory.getItem(i))) return false;
        return true;
    }
    private static NonNullList<ItemStack> copy(Container inventory) {
        var items = NonNullList.withSize(18, ItemStack.EMPTY);
        for (int i = 0; i < 18; i++) items.set(i, inventory.getItem(i).copy());
        return items;
    }
    public CompoundTag save(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        if (recipeId != null) {
            tag.putString("Recipe", recipeId.toString()); tag.putInt("Ticks", ticks); tag.putInt("Duration", duration);
            tag.putDouble("PaidAE", paidAE); tag.putDouble("CostAE", costAE);
            tag.putInt("Copies", copies);
            if (snapshot.stream().anyMatch(stack -> stack.getCount() > stack.getMaxStackSize())) {
                var list = new ListTag();
                for (var stack : snapshot) list.add(AdaptiveCompactFactoryBlockEntity.saveStack(stack, registries));
                tag.put("ExpandedInputs", list);
            } else ContainerHelper.saveAllItems(tag, snapshot, registries);
        }
        return tag;
    }
    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        reset(); matchedGeneration = null; matchedInputs = null; matched = null;
        recipeId = ResourceLocation.tryParse(tag.getString("Recipe"));
        if (recipeId == null) return;
        duration = Math.clamp(tag.getInt("Duration"), 1, 160);
        copies = Math.clamp(tag.getInt("Copies"), 1, 8);
        ticks = Math.clamp(tag.getInt("Ticks"), 0, duration - 1);
        costAE = tag.getDouble("CostAE"); paidAE = tag.getDouble("PaidAE");
        if (!Double.isFinite(costAE) || !Double.isFinite(paidAE) || costAE < 0 || paidAE < 0 || paidAE > costAE) {
            reset(); return;
        }
        snapshot = NonNullList.withSize(18, ItemStack.EMPTY);
        if (tag.contains("ExpandedInputs", Tag.TAG_LIST)) {
            var list = tag.getList("ExpandedInputs", Tag.TAG_COMPOUND);
            if (list.size() != snapshot.size()) { reset(); return; }
            for (int i = 0; i < list.size(); i++) snapshot.set(i, AdaptiveCompactFactoryBlockEntity.loadStack(list.getCompound(i), registries));
        } else ContainerHelper.loadAllItems(tag, snapshot, registries);
    }
}
