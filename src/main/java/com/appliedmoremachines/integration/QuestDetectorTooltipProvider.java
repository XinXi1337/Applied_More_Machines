package com.appliedmoremachines.integration;

import appeng.api.integrations.igtooltip.ClientRegistration;
import appeng.api.integrations.igtooltip.CommonRegistration;
import appeng.api.integrations.igtooltip.TooltipProvider;
import appeng.integration.modules.igtooltip.blocks.GridNodeStateDataProvider;
import com.appliedmoremachines.ModBlockEntities;
import com.appliedmoremachines.QuestDetectorBlock;
import com.appliedmoremachines.QuestDetectorBlockEntity;
import net.minecraft.resources.ResourceLocation;

public final class QuestDetectorTooltipProvider implements TooltipProvider {
    private static final ResourceLocation GRID = ResourceLocation.parse("ae2mm:quest_detector_grid_node");

    @Override public void registerCommon(CommonRegistration registration) {
        if (ModBlockEntities.AE_QUESTS_DETECTOR == null) return;
        registration.addBlockEntityData(GRID, QuestDetectorBlockEntity.class, new GridNodeStateDataProvider());
    }

    @Override public void registerClient(ClientRegistration registration) {
        if (ModBlockEntities.AE_QUESTS_DETECTOR == null) return;
        registration.addBlockEntityBody(QuestDetectorBlockEntity.class, QuestDetectorBlock.class, GRID, new GridNodeStateDataProvider());
    }
}
