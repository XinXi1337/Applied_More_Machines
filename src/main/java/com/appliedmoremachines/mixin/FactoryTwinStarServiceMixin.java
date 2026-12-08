package com.appliedmoremachines.mixin;

import com.appliedmoremachines.integration.TwinStarOrderContext;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(targets = "com.lumina.twinstar.service.TwinStarService", remap = false)
public abstract class FactoryTwinStarServiceMixin {
    @Shadow public abstract List<?> getWorkingCpus();

    @WrapMethod(method = "tickHub()V")
    private void ae2mm$scopeCpuLinks(Operation<Void> original) {
        TwinStarOrderContext.run(getWorkingCpus(), () -> original.call());
    }
}
