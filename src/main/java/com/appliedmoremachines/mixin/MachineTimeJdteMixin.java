package com.appliedmoremachines.mixin;

import com.appliedmoremachines.processing.MachineTime;
import com.jdte.common.blockentities.UltimateTimeWandTargetRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.jdte.common.blockentities.UltimateTimeWandTargetRuntime", remap = false)
abstract class MachineTimeJdteMixin {
    @Inject(method = "executeBlockEntity", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/entity/BlockEntityTicker;tick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;)V"),
            cancellable = true, require = 0)
    private static void ae2mm$combine(ServerLevel level, BlockPos pos, BlockEntity target, int extra,
            CallbackInfoReturnable<UltimateTimeWandTargetRuntime.Result> cir) {
        if (MachineTime.request(target, extra)) {
            // Retire this slice of the source's queue even when our per-machine cap drops work.
            var machine = (MachineTime.Target) target;
            cir.setReturnValue(new UltimateTimeWandTargetRuntime.Result(extra, true, !machine.acceptsMachineTime(), null));
        }
    }
}
