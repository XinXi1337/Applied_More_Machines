package com.appliedmoremachines.reconstructor;

import appeng.api.config.PowerUnit;
import appeng.api.stacks.AEItemKey;
import de.ellpeck.actuallyadditions.mod.AASounds;
import de.ellpeck.actuallyadditions.mod.crafting.ActuallyRecipes;
import de.ellpeck.actuallyadditions.mod.crafting.LaserRecipe;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

/** Only reached by the Actually Additions gated machine. */
public final class ReconstructorRecipes {
    public record Match(ResourceLocation id, ItemStack output, int energyFe) {
        public double energyAe() { return PowerUnit.FE.convertTo(PowerUnit.AE, energyFe); }
    }

    public record Display(ResourceLocation id, Match match, List<ItemStack> inputs) {}
    private record DisplayGroup(Match match, List<ItemStack> inputs) {}

    private ReconstructorRecipes() {}

    public static Match find(Level level, ItemStack stack) {
        if (level == null || stack.isEmpty()) return null;
        return find(level, stack, loadedRecipes(level));
    }

    private static List<RecipeHolder<LaserRecipe>> loadedRecipes(Level level) {
        return level.getRecipeManager().getAllRecipesFor(ActuallyRecipes.Types.LASER.get());
    }

    private static Match find(Level level, ItemStack stack, List<RecipeHolder<LaserRecipe>> recipes) {
        for (var holder : recipes) {
            var recipe = holder.value();
            if (!recipe.matches(stack)) continue;
            var result = recipe.assemble(new SingleRecipeInput(stack.copyWithCount(1)), level.registryAccess());
            if (result.isEmpty() || recipe.getEnergy() < 0) continue;
            return new Match(holder.id(), result, recipe.getEnergy());
        }
        return null;
    }

    public static List<Display> forJei(Level level) {
        if (level == null) return List.of();
        var recipes = loadedRecipes(level);
        var groups = new LinkedHashMap<ResourceLocation, List<DisplayGroup>>();
        var visited = new HashSet<AEItemKey>();
        for (var holder : recipes) {
            for (var stack : holder.value().getInput().getItems()) {
                if (stack.isEmpty() || !visited.add(AEItemKey.of(stack))) continue;
                var sample = stack.copyWithCount(1);
                // Resolve overlapping ingredients in the same order as processing.
                var match = find(level, sample, recipes);
                if (match == null) continue;
                var variants = groups.computeIfAbsent(match.id(), ignored -> new ArrayList<>());
                var group = variants.stream().filter(v -> v.match().energyFe() == match.energyFe()
                        && ItemStack.matches(v.match().output(), match.output())).findFirst().orElse(null);
                if (group == null) {
                    group = new DisplayGroup(match, new ArrayList<>());
                    variants.add(group);
                }
                group.inputs().add(sample);
            }
        }
        var displays = new ArrayList<Display>();
        groups.forEach((id, variants) -> {
            for (int i = 0; i < variants.size(); i++) {
                var variant = variants.get(i);
                var displayId = i == 0 ? id : ResourceLocation.fromNamespaceAndPath("ae2mm",
                        "reconstructor_variant/" + id.getNamespace() + "/" + id.getPath() + "/" + i);
                displays.add(new Display(displayId, variant.match(), List.copyOf(variant.inputs())));
            }
        });
        return List.copyOf(displays);
    }

    public static void playLaser(Level level, BlockPos pos) {
        level.playSound(null, pos, AASounds.RECONSTRUCTOR.get(), SoundSource.BLOCKS, 0.35F, 1F);
    }
}
