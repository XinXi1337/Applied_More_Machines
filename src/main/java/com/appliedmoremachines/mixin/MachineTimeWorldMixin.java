package com.appliedmoremachines.mixin;

import com.appliedmoremachines.processing.MachineTime;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
abstract class MachineTimeWorldMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/entity/BlockEntityTicker;tick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;)V"))
    private void ae2mm$scheduled(BlockEntityTicker<?> ticker, Level level, BlockPos pos, BlockState state,
            BlockEntity entity, Operation<Void> original) {
        if (level instanceof ServerLevel && entity instanceof MachineTime.Target) {
            MachineTime.scheduled(entity, null, () -> original.call(ticker, level, pos, state, entity));
        } else original.call(ticker, level, pos, state, entity);
    }
}
