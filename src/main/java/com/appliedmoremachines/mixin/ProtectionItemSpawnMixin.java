package com.appliedmoremachines.mixin;

import com.appliedmoremachines.protection.ProtectionService;
import com.appliedmoremachines.structure.StructureDismantle;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class ProtectionItemSpawnMixin {
    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void ae2mm$captureDrop(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        var level = (ServerLevel) (Object) this;
        if (StructureDismantle.capture(level, entity) || ProtectionService.captureEntity(level, entity)) cir.setReturnValue(true);
    }
}
