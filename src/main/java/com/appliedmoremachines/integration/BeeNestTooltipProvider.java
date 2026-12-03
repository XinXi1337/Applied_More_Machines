package com.appliedmoremachines.integration;

import appeng.api.integrations.igtooltip.ClientRegistration;
import appeng.api.integrations.igtooltip.CommonRegistration;
import appeng.api.integrations.igtooltip.TooltipProvider;
import appeng.integration.modules.igtooltip.blocks.GridNodeStateDataProvider;
import appeng.integration.modules.igtooltip.blocks.PowerStorageDataProvider;
import com.appliedmoremachines.ModBlockEntities;
import com.appliedmoremachines.BeeNestBlock;
import com.appliedmoremachines.BeeNestBlockEntity;
import net.minecraft.resources.ResourceLocation;

public final class BeeNestTooltipProvider implements TooltipProvider {
    private static final ResourceLocation POWER = ResourceLocation.parse("ae2mm:bee_nest_power_storage");
    private static final ResourceLocation GRID = ResourceLocation.parse("ae2mm:bee_nest_grid_node");

    @Override public void registerCommon(CommonRegistration registration) {
        if (ModBlockEntities.AE_BEE_NEST == null) return;
        registration.addBlockEntityData(POWER, BeeNestBlockEntity.class, new PowerStorageDataProvider());
        registration.addBlockEntityData(GRID, BeeNestBlockEntity.class, new GridNodeStateDataProvider());
    }

    @Override public void registerClient(ClientRegistration registration) {
        if (ModBlockEntities.AE_BEE_NEST == null) return;
        registration.addBlockEntityBody(BeeNestBlockEntity.class, BeeNestBlock.class, POWER, new PowerStorageDataProvider());
        registration.addBlockEntityBody(BeeNestBlockEntity.class, BeeNestBlock.class, GRID, new GridNodeStateDataProvider());
    }
}
