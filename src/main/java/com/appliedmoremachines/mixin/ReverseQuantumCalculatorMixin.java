package com.appliedmoremachines.mixin;

import appeng.me.cluster.implementations.QuantumCalculator;
import appeng.me.cluster.implementations.QuantumCluster;
import com.appliedmoremachines.quantum.ReverseQuantumCluster;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = QuantumCalculator.class, remap = false)
public abstract class ReverseQuantumCalculatorMixin {
    @Inject(method = "verifyInternalStructure", at = @At("HEAD"), cancellable = true)
    private void amm$verifyReversed(ServerLevel level, BlockPos min, BlockPos max, CallbackInfoReturnable<Boolean> cir) {
        if (ReverseQuantumCluster.matches(level, min, max)) cir.setReturnValue(true);
    }

    @Inject(method = "createCluster(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Lappeng/me/cluster/implementations/QuantumCluster;",
            at = @At("HEAD"), cancellable = true)
    private void amm$createReversed(ServerLevel level, BlockPos min, BlockPos max, CallbackInfoReturnable<QuantumCluster> cir) {
        if (ReverseQuantumCluster.matches(level, min, max)) cir.setReturnValue(new ReverseQuantumCluster(min, max));
    }
}
