package com.appliedmoremachines.mixin;

import com.appliedmoremachines.world.WorldModulation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Level.class)
abstract class WorldModulationRainQueryMixin {
    @WrapOperation(method = "isRainingAt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Biome.Precipitation ae2mm$rainQuery(Biome biome, BlockPos pos, Operation<Biome.Precipitation> original) {
        if ((Object) this instanceof ServerLevel level) {
            var forced = WorldModulation.precipitation(level);
            if (forced != null) return forced;
        }
        return original.call(biome, pos);
    }
}
