package com.appliedmoremachines.mixin;

import com.appliedmoremachines.protection.ProtectionService;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Useless Mod's normal strategy destroys blocks before its HIGHEST listener returns. */
@Pseudo
@Mixin(targets = "com.sorrowmist.useless.utils.mining.DefaultMiningStrategy", remap = false)
public abstract class ProtectionWandNormalBreakMixin {
    @Inject(method = "handleBreak", at = @At("HEAD"), cancellable = true)
    private void ae2mm$checkNormalBreak(BlockEvent.BreakEvent event, ItemStack tool,
            Player player, CallbackInfo ci) {
        // Reuse the native destroyBlock scope for zero-world-spawn AE collection.
        // Force and chain strategies do not call this strategy and remain untouched.
        ProtectionService.breaking(event);
        if (event.isCanceled()) ci.cancel();
    }
}
