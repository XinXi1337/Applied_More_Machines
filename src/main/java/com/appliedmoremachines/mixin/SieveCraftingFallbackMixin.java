package com.appliedmoremachines.mixin;

import com.appliedmoremachines.processing.SieveCraftingFallback;
import net.minecraft.server.ReloadableServerResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ReloadableServerResources.class)
abstract class SieveCraftingFallbackMixin {
    @Inject(method = "updateRegistryTags", at = @At("RETURN"))
    private void ae2mm$applySieveCraftingFallback(CallbackInfo ci) {
        var resources = (ReloadableServerResources) (Object) this;
        SieveCraftingFallback.apply(resources.getRecipeManager(), resources.fullRegistries().get());
    }
}
