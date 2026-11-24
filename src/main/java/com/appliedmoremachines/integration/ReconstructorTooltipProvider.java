package com.appliedmoremachines.integration;

import appeng.api.integrations.igtooltip.ClientRegistration;
import appeng.api.integrations.igtooltip.CommonRegistration;
import appeng.api.integrations.igtooltip.TooltipProvider;
import appeng.integration.modules.igtooltip.blocks.GridNodeStateDataProvider;
import appeng.integration.modules.igtooltip.blocks.PowerStorageDataProvider;
import com.appliedmoremachines.ModBlockEntities;
import com.appliedmoremachines.ReconstructorBlock;
import com.appliedmoremachines.ReconstructorBlockEntity;
import net.minecraft.resources.ResourceLocation;

public final class ReconstructorTooltipProvider implements TooltipProvider {
    private static final ResourceLocation POWER = ResourceLocation.parse("ae2mm:atomic_reconstructor_power_storage");
    private static final ResourceLocation GRID = ResourceLocation.parse("ae2mm:atomic_reconstructor_grid_node");

    @Override public void registerCommon(CommonRegistration registration) {
        if (ModBlockEntities.AE_ATOMIC_RECONSTRUCTOR == null) return;
        registration.addBlockEntityData(POWER, ReconstructorBlockEntity.class, new PowerStorageDataProvider());
        registration.addBlockEntityData(GRID, ReconstructorBlockEntity.class, new GridNodeStateDataProvider());
    }

    @Override public void registerClient(ClientRegistration registration) {
        if (ModBlockEntities.AE_ATOMIC_RECONSTRUCTOR == null) return;
        registration.addBlockEntityBody(ReconstructorBlockEntity.class, ReconstructorBlock.class, POWER, new PowerStorageDataProvider());
        registration.addBlockEntityBody(ReconstructorBlockEntity.class, ReconstructorBlock.class, GRID, new GridNodeStateDataProvider());
    }
}
