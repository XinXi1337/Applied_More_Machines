package com.appliedmoremachines.mixin;

import com.appliedmoremachines.world.WorldModulation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerList.class)
abstract class WorldModulationPlayerTimeMixin {
    @WrapOperation(method = "sendLevelInfo", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"))
    private boolean ae2mm$initialDaylight(GameRules rules, GameRules.Key<GameRules.BooleanValue> key, Operation<Boolean> original,
            ServerPlayer player, ServerLevel level) {
        return !WorldModulation.locks(level, key) && original.call(rules, key);
    }
}
