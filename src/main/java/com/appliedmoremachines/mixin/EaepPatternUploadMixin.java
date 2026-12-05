package com.appliedmoremachines.mixin;

import appeng.helpers.patternprovider.PatternContainer;
import com.appliedmoremachines.integration.EaepPatternHost;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Use the stable block location instead of EAEP's transient list index for our assemblies. */
@Pseudo
@Mixin(targets = "com.extendedae_plus.util.uploadPattern.ProviderUploadUtil", remap = false)
public abstract class EaepPatternUploadMixin {
    @Inject(method = "getHostLocator(Lappeng/helpers/patternprovider/PatternContainer;)Lcom/extendedae_plus/util/uploadPattern/ProviderUploadUtil$HostLocator;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void ae2mm$assemblyLocator(PatternContainer container, CallbackInfoReturnable<Object> callback) {
        var locator = EaepPatternHost.locator(container);
        if (locator != null) callback.setReturnValue(locator);
    }
}