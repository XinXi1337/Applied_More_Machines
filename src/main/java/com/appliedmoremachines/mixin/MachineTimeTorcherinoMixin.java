package com.appliedmoremachines.mixin;

import com.appliedmoremachines.processing.MachineTime;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "torcherino.block.entity.TorcherinoBlockEntity", remap = false)
abstract class MachineTimeTorcherinoMixin {
    @Shadow private int speed;

    @Inject(method = "tickBlock", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/entity/BlockEntityTicker;tick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;)V"),
            cancellable = true, require = 0)
    private void ae2mm$combine(BlockPos pos, CallbackInfo ci, @Local BlockEntity target) {
        if (MachineTime.request(target, speed)) ci.cancel();
    }
}
