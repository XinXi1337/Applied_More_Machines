package com.appliedmoremachines.mixin;

import com.appliedmoremachines.quests.FtbQuestDetector;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbquests.quest.task.Task;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbquests.net.SubmitTaskMessage", remap = false)
abstract class QuestDetectorSubmitMixin {
    @WrapOperation(method = "lambda$handle$0", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbquests/quest/task/Task;submitTask(Ldev/ftb/mods/ftbquests/quest/TeamData;Lnet/minecraft/server/level/ServerPlayer;)V"))
    private static void ae2mm$submitFromME(Task task, TeamData data, ServerPlayer player, Operation<Void> original) {
        original.call(task, data, player);
        if (task instanceof ItemTask item) FtbQuestDetector.submitFromNetwork(data, item, player);
    }
}
