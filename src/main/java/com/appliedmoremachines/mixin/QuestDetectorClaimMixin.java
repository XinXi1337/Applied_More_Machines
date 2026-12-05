package com.appliedmoremachines.mixin;

import com.appliedmoremachines.quests.FtbQuestDetector;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbquests.quest.TeamData", remap = false)
abstract class QuestDetectorClaimMixin {
    @WrapOperation(method = "checkAutoCompletion", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbquests/quest/TeamData;claimReward(Lnet/minecraft/server/level/ServerPlayer;Ldev/ftb/mods/ftbquests/quest/reward/Reward;Z)V"))
    private void ae2mm$routeReward(TeamData data, ServerPlayer player, Reward reward, boolean toast, Operation<Void> original) {
        if (!FtbQuestDetector.handlesAutomaticClaim(data, reward)) original.call(data, player, reward, toast);
    }
}
