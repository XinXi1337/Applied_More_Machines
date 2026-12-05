package com.appliedmoremachines.mixin;

import appeng.api.networking.energy.IEnergyService;
import appeng.me.service.CraftingService;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.security.IActionSource;
import com.appliedmoremachines.quests.QuestDetectorSignals;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.appliedmoremachines.factory.FactoryJobContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {
        "cn.dancingsnow.neoecoae.crafting.execution.ECOCraftingCPULogic",
        "cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPULogic"
}, remap = false)
public abstract class FactoryEcoCpuMixin {
    @Shadow public abstract ICraftingLink getLastLink();

    @WrapMethod(method = "tickCraftingLogic")
    private void amm$tick(IEnergyService energy, CraftingService crafting, Operation<Void> original) {
        FactoryJobContext.run(getLastLink(), () -> original.call(energy, crafting));
    }

    @Inject(method = "trySubmitJob", at = @At("RETURN"), require = 0)
    private void ae2mm$questOrder(IGrid grid, ICraftingPlan plan, IActionSource source, ICraftingRequester requester,
            CallbackInfoReturnable<ICraftingSubmitResult> cir) {
        QuestDetectorSignals.submitted(grid, plan, cir.getReturnValue(), getLastLink());
    }

    @WrapMethod(method = "finishJob")
    private void ae2mm$questOutcome(boolean success, Operation<Void> original) {
        var link = getLastLink();
        original.call(success);
        QuestDetectorSignals.finished(link, success);
    }

    @Inject(method = "finishJob", at = @At("HEAD"))
    private void amm$finish(boolean success, CallbackInfo ci) {
        if (!success) FactoryJobContext.cancel(getLastLink());
    }
}
