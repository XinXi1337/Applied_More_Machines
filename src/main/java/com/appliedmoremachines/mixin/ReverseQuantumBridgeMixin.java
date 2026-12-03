package com.appliedmoremachines.mixin;

import appeng.blockentity.qnb.QuantumBridgeBlockEntity;
import appeng.me.cluster.implementations.QuantumCluster;
import com.appliedmoremachines.quantum.ReverseQuantumCluster;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = QuantumBridgeBlockEntity.class, remap = false)
public abstract class ReverseQuantumBridgeMixin {
    @Shadow public abstract QuantumCluster getCluster();

    @Inject(method = "serverTick", at = @At("TAIL"))
    private void amm$recheckReversed(CallbackInfo ci) {
        var part = (QuantumBridgeBlockEntity) (Object) this;
        if (getCluster() instanceof ReverseQuantumCluster reverse && reverse.getCenter() == part
                && part.getLevel() instanceof ServerLevel level && Math.floorMod(level.getGameTime(), 160) == 0) {
            part.neighborUpdate(part.getBlockPos());
        }
    }
}
