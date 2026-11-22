package com.appliedmoremachines.adaptive;

import appeng.api.config.PowerUnit;
import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.storage.MEStorage;
import appeng.api.stacks.AEKey;
import com.moakiee.ae2lt.blockentity.LightningSimulationChamberBlockEntity;
import com.moakiee.ae2lt.machine.lightningchamber.LightningSimulationChamberInventory;
import com.moakiee.ae2lt.machine.lightningchamber.recipe.*;
import com.moakiee.ae2lt.me.key.LightningKey;
import com.moakiee.ae2lt.registry.ModRecipeTypes;
import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.neoforged.neoforge.fluids.FluidStack;

/** Loaded only for the optional AE2LT simulation room. */
public final class SimulationRoomNative {
    static final int CAPACITY_FE = LightningSimulationChamberBlockEntity.ENERGY_CAPACITY;
    public static final int SLOT_LIMIT = LightningSimulationChamberInventory.LARGE_SLOT_LIMIT;
    static final String RECIPE_CLASS = "com.moakiee.ae2lt.machine.lightningchamber.recipe.LightningSimulationRecipe";

    static List<NativeRecipes.Entry> recipes(RecipeManager manager) {
        var order = Comparator.<RecipeHolder<LightningSimulationRecipe>>comparingInt(h -> h.value().priority()).reversed()
                .thenComparing(h -> h.value().inputs().size(), Comparator.reverseOrder())
                .thenComparing(h -> h.value().totalInputCount(), Comparator.reverseOrder())
                .thenComparing(h -> h.id().toString());
        return manager.getAllRecipesFor(ModRecipeTypes.LIGHTNING_SIMULATION_TYPE.get()).stream()
                .filter(h -> !h.value().isIncomplete()).sorted(order).map(h -> {
                    var recipe = h.value();
                    return new NativeRecipes.Entry(h.id(), recipe, List.of(), f -> true, 0,
                            List.of(recipe.getResultStack().copy()), FluidStack.EMPTY,
                            PowerUnit.FE.convertTo(PowerUnit.AE, recipe.totalEnergy()), recipe.lightningCost(), recipe.lightningTier());
                }).toList();
    }

    static int[] match(Object value, List<ItemStack> slots, int copies) {
        var recipe = (LightningSimulationRecipe) value;
        var snapshot = new LightningSimulationChamberInventory(() -> {});
        for (int i = 0; i < slots.size(); i++) snapshot.setItemDirect(i, slots.get(i));
        int[] consumed = new int[3];
        for (int n = 0; n < copies; n++) {
            var match = recipe.planMatch(LightningSimulationRecipeInput.fromInventory(snapshot));
            if (match.isEmpty()) return null;
            for (int i = 0; i < consumed.length; i++) {
                int used = match.get().getConsumptionForSlot(i);
                consumed[i] += used;
                snapshot.getStackInSlot(i).shrink(used);
            }
        }
        return consumed;
    }

    public static Map<AEKey, Long> lightning(NativeRecipes.Entry recipe, ItemStack matrix, int copies, MEStorage storage, IActionSource source) {
        long high = storage.extract(LightningKey.HIGH_VOLTAGE, Long.MAX_VALUE, Actionable.SIMULATE, source);
        long extreme = storage.extract(LightningKey.EXTREME_HIGH_VOLTAGE, Long.MAX_VALUE, Actionable.SIMULATE, source);
        var inventory = new LightningSimulationChamberInventory(() -> {});
        inventory.setItemDirect(LightningSimulationChamberInventory.SLOT_CATALYST, matrix);
        var totals = new LinkedHashMap<AEKey, Long>();
        for (int n = 0; n < copies; n++) {
            var plan = LightningSimulationRecipeService.resolveLightningConsumption(inventory,
                    (LightningKey.Tier) recipe.tier(), recipe.lightning(), high, extreme);
            if (plan.isEmpty()) return null;
            var debit = plan.get();
            totals.merge(debit.key(), debit.amount(), Math::addExact);
            if (debit.key().equals(LightningKey.HIGH_VOLTAGE)) high -= debit.amount();
            else extreme -= debit.amount();
        }
        return totals;
    }
}
