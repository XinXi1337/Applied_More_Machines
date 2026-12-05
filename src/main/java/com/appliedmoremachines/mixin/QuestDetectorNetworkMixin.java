package com.appliedmoremachines.mixin;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.me.storage.NetworkStorage;
import com.appliedmoremachines.quests.QuestDetectorSignals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = NetworkStorage.class, remap = false)
abstract class QuestDetectorNetworkMixin {
    @Inject(method = "insert", at = @At("RETURN"))
    private void ae2mm$received(AEKey key, long requested, Actionable mode, IActionSource source, CallbackInfoReturnable<Long> cir) {
        if (mode == Actionable.MODULATE && cir.getReturnValueJ() > 0 && key instanceof AEItemKey item) {
            QuestDetectorSignals.receivedInStorage((MEStorage) this, item, cir.getReturnValueJ());
        }
    }
    @Inject(method = "extract", at = @At("RETURN"))
    private void ae2mm$seenOnExtraction(AEKey key, long requested, Actionable mode, IActionSource source, CallbackInfoReturnable<Long> cir) {
        if (mode == Actionable.MODULATE && cir.getReturnValueJ() > 0 && key instanceof AEItemKey item) {
            QuestDetectorSignals.receivedInStorage((MEStorage) this, item, cir.getReturnValueJ());
        }
    }
    @Inject(method = "mount", at = @At("RETURN"))
    private void ae2mm$mounted(int priority, MEStorage storage, CallbackInfo ci) {
        QuestDetectorSignals.mountsChanged((MEStorage) this);
    }
}
