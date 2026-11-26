package com.appliedmoremachines.mixin;

import com.appliedmoremachines.processing.MachineTime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.direwolf20.justdirethings.util.MiscTools", remap = false)
abstract class MachineTimeJdtMixin {
    @Inject(method = "isValidTickAccelBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private static void ae2mm$protected(ServerLevel level, BlockState state, BlockEntity target,
            CallbackInfoReturnable<Boolean> cir) {
        if (MachineTime.rejectsAcceleration(target)) cir.setReturnValue(false);
    }

    @Inject(method = "doExtraTicks", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/entity/BlockEntityTicker;tick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;)V"),
            cancellable = true, require = 0)
    private static void ae2mm$combine(ServerLevel level, BlockPos pos, double extra, CallbackInfo ci) {
        if (MachineTime.request(level.getBlockEntity(pos), (int) Math.ceil(extra))) ci.cancel();
    }
}
