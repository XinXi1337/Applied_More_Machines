package com.appliedmoremachines.mixin;

import com.appliedmoremachines.world.WorldModulation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class WorldModulationServerLevelMixin {
    @Inject(method = "advanceWeatherCycle", at = @At("HEAD"))
    private void ae2mm$enforceWeather(CallbackInfo ci) {
        var level = (ServerLevel) (Object) this;
        var data = WorldModulation.get(level);
        if (data != null) data.enforceWeather(level);
    }

    @Inject(method = "tickTime", at = @At("RETURN"))
    private void ae2mm$enforceTime(CallbackInfo ci) {
        var level = (ServerLevel) (Object) this;
        var data = WorldModulation.get(level);
        if (data != null) data.enforceTime(level);
    }

    @WrapOperation(method = {"advanceWeatherCycle", "tickTime", "tick"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"))
    private boolean ae2mm$preserveLocks(GameRules rules, GameRules.Key<GameRules.BooleanValue> key, Operation<Boolean> original) {
        return !WorldModulation.locks((ServerLevel) (Object) this, key) && original.call(rules, key);
    }

    @WrapOperation(method = "tickPrecipitation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Biome.Precipitation ae2mm$precipitation(Biome biome, BlockPos pos, Operation<Biome.Precipitation> original) {
        var forced = WorldModulation.precipitation((ServerLevel) (Object) this);
        return forced != null ? forced : original.call(biome, pos);
    }
}
