package com.appliedmoremachines.mixin;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import com.appliedmoremachines.factory.FactoryAmounts;
import com.appliedmoremachines.factory.FactoryJobContext;
import com.appliedmoremachines.factory.ProcessingCraftingProvider;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.lumina.twinstar.api.PushBatchers", remap = false)
abstract class FactoryTwinStarBatchMixin {
    @Inject(method = "maxRuns", at = @At("HEAD"), cancellable = true)
    private static void ae2mm$factoryCapacity(ICraftingProvider provider, IPatternDetails pattern, long requested,
            CallbackInfoReturnable<Long> cir) {
        if (provider instanceof ProcessingCraftingProvider factory) {
            cir.setReturnValue(Math.max(1L, Math.min(requested, factory.batchCapacity(pattern))));
        }
    }

    @Inject(method = "push", at = @At("HEAD"), cancellable = true)
    private static void ae2mm$deliverBatch(ICraftingProvider provider, IPatternDetails pattern, KeyCounter[] inputs,
            long copies, CallbackInfoReturnable<Boolean> cir) {
        if (copies <= 1 || !(provider instanceof ProcessingCraftingProvider factory)) return;
        var link = FactoryJobContext.current();
        if (link == null || link.isCanceled()) {
            cir.setReturnValue(false);
            return;
        }
        Map<AEKey, Long> total;
        try {
            // TwinStar has already scaled and withdrawn the entire batch.
            total = FactoryAmounts.of(inputs);
        } catch (ArithmeticException | IllegalArgumentException rejected) {
            cir.setReturnValue(false);
            return;
        }
        cir.setReturnValue(factory.acceptBatch(pattern, total, copies, link.getCraftingID()));
    }
}
