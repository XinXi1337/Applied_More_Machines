package com.appliedmoremachines.mixin;

import com.appliedmoremachines.factory.FactoryJobContext;
import com.appliedmoremachines.integration.TwinStarOrderContext;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = "com.lumina.twinstar.algorithm.execution.HubState", remap = false)
public abstract class FactoryTwinStarJobMixin {
    @WrapMethod(method = "runJob(Lcom/lumina/twinstar/algorithm/execution/Job;Lcom/lumina/twinstar/algorithm/execution/ExecutionEnv;J)V")
    private void ae2mm$scopeJob(@Coerce Object job, @Coerce Object environment, long deadline, Operation<Void> original) {
        FactoryJobContext.run(TwinStarOrderContext.link(job), () -> original.call(job, environment, deadline));
    }
}
