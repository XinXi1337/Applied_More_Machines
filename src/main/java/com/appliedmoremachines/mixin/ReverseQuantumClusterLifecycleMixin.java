package com.appliedmoremachines.mixin;

import appeng.me.cluster.implementations.QuantumCluster;
import com.appliedmoremachines.quantum.ReverseQuantumCluster;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.neoforged.bus.api.IEventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = QuantumCluster.class, remap = false)
public abstract class ReverseQuantumClusterLifecycleMixin {
    @WrapOperation(method = "setCenter", at = @At(value = "INVOKE", target = "Lnet/neoforged/bus/api/IEventBus;register(Ljava/lang/Object;)V"))
    private void amm$registerUnload(IEventBus bus, Object cluster, Operation<Void> original) {
        if (cluster instanceof ReverseQuantumCluster reverse) reverse.registerUnload(bus);
        else original.call(bus, cluster);
    }

    @WrapOperation(method = "destroy", at = @At(value = "INVOKE", target = "Lnet/neoforged/bus/api/IEventBus;unregister(Ljava/lang/Object;)V"))
    private void amm$unregisterUnload(IEventBus bus, Object cluster, Operation<Void> original) {
        if (cluster instanceof ReverseQuantumCluster reverse) reverse.unregisterUnload(bus);
        else original.call(bus, cluster);
    }
}
