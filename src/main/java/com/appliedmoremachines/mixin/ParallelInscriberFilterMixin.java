package com.appliedmoremachines.mixin;

import appeng.blockentity.misc.InscriberBlockEntity;
import appeng.recipes.handlers.InscriberRecipe;
import com.appliedmoremachines.ParallelInscriberBlockEntity;
import com.appliedmoremachines.inscriber.ParallelInscriberRecipes;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "appeng.blockentity.misc.InscriberBlockEntity$BaseFilter", remap = false)
public abstract class ParallelInscriberFilterMixin {
    @Shadow @Final private InscriberBlockEntity this$0;

    @WrapOperation(method = "allowInsert", at = @At(value = "INVOKE", target =
            "Lappeng/blockentity/misc/InscriberRecipes;getRecipes(Lnet/minecraft/world/level/Level;)Ljava/lang/Iterable;"))
    private Iterable<RecipeHolder<InscriberRecipe>> amm$machineRecipes(Level level, Operation<Iterable<RecipeHolder<InscriberRecipe>>> original) {
        var recipes = original.call(level);
        return this$0 instanceof ParallelInscriberBlockEntity machine
                ? ParallelInscriberRecipes.filter(level, machine.processingRules(level), recipes) : recipes;
    }
}
