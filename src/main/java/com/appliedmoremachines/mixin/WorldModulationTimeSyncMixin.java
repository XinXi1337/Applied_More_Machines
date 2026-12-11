package com.appliedmoremachines.mixin;

import com.appliedmoremachines.world.WorldModulation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MinecraftServer.class)
abstract class WorldModulationTimeSyncMixin {
    @WrapOperation(method = "synchronizeTime", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"))
    private boolean ae2mm$clientDaylight(GameRules rules, GameRules.Key<GameRules.BooleanValue> key, Operation<Boolean> original, ServerLevel level) {
        return !WorldModulation.locks(level, key) && original.call(rules, key);
    }
}
