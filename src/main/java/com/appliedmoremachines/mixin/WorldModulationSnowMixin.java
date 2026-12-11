package com.appliedmoremachines.mixin;

import com.appliedmoremachines.world.WorldModulation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Biome.class)
abstract class WorldModulationSnowMixin {
    @WrapOperation(method = "shouldSnow", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;warmEnoughToRain(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean ae2mm$snowTemperature(Biome biome, BlockPos pos, Operation<Boolean> original, LevelReader world) {
        if (world instanceof ServerLevel level) {
            var forced = WorldModulation.precipitation(level);
            if (forced != null) return forced != Biome.Precipitation.SNOW;
        }
        return original.call(biome, pos);
    }
}
