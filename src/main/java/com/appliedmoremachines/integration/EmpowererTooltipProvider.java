package com.appliedmoremachines.integration;

import appeng.api.integrations.igtooltip.ClientRegistration;
import appeng.api.integrations.igtooltip.CommonRegistration;
import appeng.api.integrations.igtooltip.TooltipProvider;
import appeng.integration.modules.igtooltip.blocks.GridNodeStateDataProvider;
import appeng.integration.modules.igtooltip.blocks.PowerStorageDataProvider;
import com.appliedmoremachines.ModBlockEntities;
import com.appliedmoremachines.EmpowererBlock;
import com.appliedmoremachines.EmpowererBlockEntity;
import net.minecraft.resources.ResourceLocation;

public final class EmpowererTooltipProvider implements TooltipProvider {
    private static final ResourceLocation POWER = ResourceLocation.parse("ae2mm:empowerer_power_storage");
    private static final ResourceLocation GRID = ResourceLocation.parse("ae2mm:empowerer_grid_node");

    @Override public void registerCommon(CommonRegistration registration) {
        if (ModBlockEntities.AE_EMPOWERER == null) return;
        registration.addBlockEntityData(POWER, EmpowererBlockEntity.class, new PowerStorageDataProvider());
        registration.addBlockEntityData(GRID, EmpowererBlockEntity.class, new GridNodeStateDataProvider());
    }

    @Override public void registerClient(ClientRegistration registration) {
        if (ModBlockEntities.AE_EMPOWERER == null) return;
        registration.addBlockEntityBody(EmpowererBlockEntity.class, EmpowererBlock.class, POWER, new PowerStorageDataProvider());
        registration.addBlockEntityBody(EmpowererBlockEntity.class, EmpowererBlock.class, GRID, new GridNodeStateDataProvider());
    }
}
