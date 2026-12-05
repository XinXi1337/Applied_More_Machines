package com.appliedmoremachines.mixin;

import com.appliedmoremachines.quests.QuestDetectorItemRewardAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbquests.quest.reward.ItemReward", remap = false)
public interface QuestDetectorItemRewardMixin extends QuestDetectorItemRewardAccess {
    @Override @Accessor("onlyOne") boolean ae2mm$onlyOne();
    @Override @Accessor("randomBonus") int ae2mm$randomBonus();
}
