package com.appliedmoremachines.mixin;

import com.appliedmoremachines.WorldInteractionBlock;
import com.appliedmoremachines.WorldInteractionBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LightningBolt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightningBolt.class)
abstract class WorldNearbyLightningMixin {
    @Shadow private boolean visualOnly;
    @Shadow private BlockPos getStrikePosition() { throw new AssertionError(); }

    @Inject(method = "powerLightningRod", at = @At("TAIL"))
    private void ae2mm$nearbyRod(CallbackInfo ci) {
        var bolt = (LightningBolt)(Object)this;
        if (visualOnly || !(bolt.level() instanceof ServerLevel level)) return;
        var hit = getStrikePosition();
        // Vanilla already called the attached rod and its exact-hit handler.
        if (WorldInteractionBlock.attached(level, hit)) return;
        var rod = WorldInteractionBlock.nearestRod(level, hit, bolt.position());
        if (rod != null && level.getBlockEntity(rod.below()) instanceof WorldInteractionBlockEntity machine) machine.onRodStrike();
    }
}
