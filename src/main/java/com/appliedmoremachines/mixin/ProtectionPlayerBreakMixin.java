package com.appliedmoremachines.mixin;

import com.appliedmoremachines.protection.ProtectionService;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import org.spongepowered.asm.mixin.*;

@Mixin(ServerPlayerGameMode.class)
public abstract class ProtectionPlayerBreakMixin {
    @Shadow @Final protected ServerPlayer player;
    @WrapMethod(method = "destroyBlock")
    private boolean ae2mm$breakScope(BlockPos pos, Operation<Boolean> original) {
        return ProtectionService.breakingScope(player, pos, () -> original.call(pos));
    }
}
