package com.appliedmoremachines.mixin;

import com.appliedmoremachines.client.WorldModulationClient;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class WorldModulationWeatherRendererMixin {
    @Shadow private ClientLevel level;

    @WrapOperation(method = "renderSnowAndRain", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;hasPrecipitation()Z"))
    private boolean ae2mm$hasPrecipitation(Biome biome, Operation<Boolean> original) {
        var forced = WorldModulationClient.precipitation(level);
        return forced == null ? original.call(biome) : forced != Biome.Precipitation.NONE;
    }

    @WrapOperation(method = {"renderSnowAndRain", "tickRain"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Biome.Precipitation ae2mm$weatherType(Biome biome, BlockPos pos, Operation<Biome.Precipitation> original) {
        var forced = WorldModulationClient.precipitation(level);
        return forced != null ? forced : original.call(biome, pos);
    }
}
