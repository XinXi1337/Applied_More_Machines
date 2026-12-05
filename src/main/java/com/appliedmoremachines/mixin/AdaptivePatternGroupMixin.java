package com.appliedmoremachines.mixin;

import appeng.api.implementations.blockentities.PatternContainerGroup;
import com.appliedmoremachines.AdaptiveCompactFactoryBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PatternContainerGroup.class, remap = false)
public abstract class AdaptivePatternGroupMixin {
    @Inject(method = "fromMachine", at = @At("HEAD"), cancellable = true)
    private static void ae2mm$useInstalledMachine(Level level, BlockPos pos, Direction side,
            CallbackInfoReturnable<PatternContainerGroup> callback) {
        if (level.getBlockEntity(pos) instanceof AdaptiveCompactFactoryBlockEntity factory) {
            var group = factory.installedMachineGroup();
            if (group != null) callback.setReturnValue(group);
        }
    }
}