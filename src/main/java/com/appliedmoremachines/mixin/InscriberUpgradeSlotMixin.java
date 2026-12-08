package com.appliedmoremachines.mixin;

import appeng.menu.slot.AppEngSlot;
import com.appliedmoremachines.inscriber.InscriberUpgradeInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AppEngSlot.class, remap = false)
abstract class InscriberUpgradeSlotMixin {
    @Inject(method = "isSlotEnabled", at = @At("RETURN"), cancellable = true)
    private void ae2mm$hideDisabledUpgradeSlots(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue() && ((AppEngSlot) (Object) this).getInventory() instanceof InscriberUpgradeInventory inventory)
            cir.setReturnValue(inventory.hasAllowedCard());
    }
}
