package com.appliedmoremachines.mixin;

import com.appliedmoremachines.production.MachineUpgradeRules;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RecipeManager.class)
abstract class UpgradeRecipeSyncMixin {
    @Inject(method = {"apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", "replaceRecipes"}, at = @At("RETURN"))
    private void ae2mm$invalidateUpgradeRules(CallbackInfo ci) {
        MachineUpgradeRules.invalidate((RecipeManager) (Object) this);
    }
}
