package com.appliedmoremachines.mixin;

import com.appliedmoremachines.ParallelInscriberBlockEntity;
import com.appliedmoremachines.processing.MachineTime;
import com.jdte.common.integrations.ae2.ExtendedTimeAcceleratorAE2Integration;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.jdte.common.integrations.ae2.ExtendedTimeAcceleratorAE2Integration", remap = false)
abstract class MachineTimeJdteGridMixin {
    @Inject(method = "hasTickable", at = @At("HEAD"), cancellable = true, require = 0)
    private static void ae2mm$protected(ServerLevel level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (level.hasChunkAt(pos) && MachineTime.rejectsAcceleration(level.getBlockEntity(pos))) cir.setReturnValue(false);
    }

    @Inject(method = "accelerate", at = @At(value = "INVOKE", target =
            "Lappeng/api/networking/ticking/IGridTickable;tickingRequest(Lappeng/api/networking/IGridNode;I)Lappeng/api/networking/ticking/TickRateModulation;"),
            cancellable = true, require = 0)
    private static void ae2mm$combine(ServerLevel level, BlockPos pos, int extra,
            CallbackInfoReturnable<ExtendedTimeAcceleratorAE2Integration.Result> cir) {
        if (level.getBlockEntity(pos) instanceof ParallelInscriberBlockEntity machine && MachineTime.request(machine, extra)) {
            cir.setReturnValue(new ExtendedTimeAcceleratorAE2Integration.Result(extra, true, !machine.acceptsMachineTime()));
        }
    }
}
