package com.appliedmoremachines.adaptive;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEItemKey;
import com.moakiee.ae2lt.machine.crystalcatalyzer.recipe.CrystalCatalyzerRecipe;
import com.moakiee.ae2lt.machine.crystalcatalyzer.recipe.CrystalCatalyzerRecipeInput;
import com.moakiee.ae2lt.machine.crystalcatalyzer.recipe.Mode;
import com.moakiee.ae2lt.me.key.LightningKey;
import com.moakiee.ae2lt.registry.ModRecipeTypes;
import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;

/** Only used when the installed item is the ordinary AE2LT catalyzer. */
public final class CrystalCatalyzerRecipes {
    public static final int CATALYST_LIMIT = 256, OUTPUT_LIMIT = 16_384, FLUID_CAPACITY = 16_000;
    public static final int ENERGY_CAPACITY_FE = 1_000_000, MATRIX_MULTIPLIER = 8;
    public static final long MAX_FE_PER_TICK = 200_000;

    private CrystalCatalyzerRecipes() {}

    public record Recipe(ItemStack output, FluidStack fluid, int perCatalyst, int energyFe,
                         AEKey lightningKey, int lightning, int ticks) {}

    private static List<RecipeHolder<CrystalCatalyzerRecipe>> loaded(Level level) {
        if (level == null || !ModRecipeTypes.CRYSTAL_CATALYZER_TYPE.isBound()) return List.of();
        var rules = com.appliedmoremachines.processing.MachineProcessingRecipes.forMachine(level, "adaptive/catalyzer");
        return level.getRecipeManager().getAllRecipesFor(ModRecipeTypes.CRYSTAL_CATALYZER_TYPE.get()).stream()
                .filter(h -> rules.allows(h.id())).toList();
    }

    public static boolean known(Level level, ItemStack stack) {
        return !stack.isEmpty() && loaded(level).stream().map(RecipeHolder::value).anyMatch(r ->
                r.catalyst().isPresent() && r.catalyst().get().test(stack) && !r.getOutputTemplate().isEmpty());
    }

    public static List<ItemStack> choices(Level level) {
        var choices = new LinkedHashMap<AEItemKey, ItemStack>();
        loaded(level).stream().sorted(Comparator.comparing(RecipeHolder::id)).map(RecipeHolder::value).forEach(r -> {
            if (!r.getOutputTemplate().isEmpty()) r.catalyst().ifPresent(ingredient -> {
                for (var stack : ingredient.getItems()) if (!stack.isEmpty() && ingredient.test(stack)) {
                    choices.putIfAbsent(AEItemKey.of(stack), stack.copyWithCount(1));
                }
            });
        });
        return List.copyOf(choices.values());
    }

    public static Recipe find(Level level, ItemStack catalyst, boolean dust, FluidStack preferredFluid) {
        return find(level, catalyst, dust, preferredFluid, false);
    }

    public static Recipe matching(Level level, ItemStack catalyst, boolean dust, FluidStack fluid) {
        if (fluid.isEmpty()) return null;
        return find(level, catalyst, dust, fluid, true);
    }

    private static Recipe find(Level level, ItemStack catalyst, boolean dust, FluidStack preferredFluid, boolean requireInputs) {
        var mode = dust ? Mode.DUST : Mode.CRYSTAL;
        var input = requireInputs ? new CrystalCatalyzerRecipeInput(catalyst, preferredFluid) : null;
        for (var holder : loaded(level)) {
            var nativeRecipe = holder.value();
            if (nativeRecipe.mode() != mode || nativeRecipe.catalyst().isEmpty() != catalyst.isEmpty()
                    || !catalyst.isEmpty() && !nativeRecipe.catalyst().orElseThrow().test(catalyst)
                    || requireInputs && !nativeRecipe.matches(input, level)
                    || !preferredFluid.isEmpty() && !FluidStack.isSameFluidSameComponents(nativeRecipe.fluidInput(), preferredFluid)) continue;
            var output = nativeRecipe.getOutputTemplate();
            var fluid = nativeRecipe.fluidInput();
            if (output.isEmpty() || fluid.isEmpty()) continue;
            var rules = com.appliedmoremachines.processing.MachineProcessingRecipes.forMachine(level, "adaptive/catalyzer");
            int fee = (int)Math.min(Integer.MAX_VALUE, rules.fe(holder.id(), nativeRecipe.energyPerCycle()));
            return new Recipe(output.copy(), fluid.copy(), nativeRecipe.catalystCount(), fee,
                    LightningKey.of(nativeRecipe.lightningTier()), nativeRecipe.lightningCost(), mode.getMinProcessTicks());
        }
        return null;
    }

    public static int copies(int participants, int catalystCount, int perCatalyst, int unitsPerCopy, long outputRoom) {
        if (participants <= 0 || unitsPerCopy <= 0) return 0;
        int perMachine = OUTPUT_LIMIT / unitsPerCopy;
        if (perCatalyst > 0) perMachine = Math.min(perMachine, CATALYST_LIMIT / perCatalyst);
        // The stacked factory shares one non-consuming catalyst slot across its machines.
        // Each participating machine receives the same catalyst qualification for this batch.
        long byCatalyst = perCatalyst > 0 ? (long) (catalystCount / perCatalyst) * participants : participants;
        return (int) Math.min(Math.min(byCatalyst, (long) perMachine * participants), outputRoom / unitsPerCopy);
    }

    public static int duration(int baseTicks, int reductionPercent) {
        return Math.max(1, (baseTicks * (100 - Math.clamp(reductionPercent, 0, 80)) + 99) / 100);
    }
}
