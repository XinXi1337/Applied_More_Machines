package com.appliedmoremachines.mixin;

import com.appliedmoremachines.protection.ProtectionService;
import com.appliedmoremachines.structure.StructureDismantle;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Containers.class)
public abstract class ProtectionContainerDropsMixin {
    // Capture the entire stack before vanilla creates dozens or millions of split ItemEntities.
    @Inject(method = "dropItemStack", at = @At("HEAD"), cancellable = true)
    private static void ae2mm$captureContents(Level level, double x, double y, double z, ItemStack stack, CallbackInfo ci) {
        if (StructureDismantle.capture(level, stack) || ProtectionService.captureStack(level, x, y, z, stack)) ci.cancel();
    }
}
