package com.appliedmoremachines.integration;

import appeng.api.integrations.igtooltip.ClientRegistration;
import appeng.api.integrations.igtooltip.CommonRegistration;
import appeng.api.integrations.igtooltip.TooltipProvider;
import appeng.integration.modules.igtooltip.blocks.GridNodeStateDataProvider;
import appeng.integration.modules.igtooltip.blocks.PowerStorageDataProvider;
import com.appliedmoremachines.ModBlockEntities;
import com.appliedmoremachines.TimeCrystalGrowerBlock;
import com.appliedmoremachines.TimeCrystalGrowerBlockEntity;
import net.minecraft.resources.ResourceLocation;

public final class TimeCrystalGrowerTooltipProvider implements TooltipProvider {
    private static final ResourceLocation POWER = ResourceLocation.parse("ae2mm:time_crystal_grower_power_storage");
    private static final ResourceLocation GRID = ResourceLocation.parse("ae2mm:time_crystal_grower_grid_node");

    @Override public void registerCommon(CommonRegistration registration) {
        if (ModBlockEntities.AE_TIME_CRYSTAL_GROWER == null) return;
        registration.addBlockEntityData(POWER, TimeCrystalGrowerBlockEntity.class, new PowerStorageDataProvider());
        registration.addBlockEntityData(GRID, TimeCrystalGrowerBlockEntity.class, new GridNodeStateDataProvider());
    }

    @Override public void registerClient(ClientRegistration registration) {
        if (ModBlockEntities.AE_TIME_CRYSTAL_GROWER == null) return;
        registration.addBlockEntityBody(TimeCrystalGrowerBlockEntity.class, TimeCrystalGrowerBlock.class, POWER, new PowerStorageDataProvider());
        registration.addBlockEntityBody(TimeCrystalGrowerBlockEntity.class, TimeCrystalGrowerBlock.class, GRID, new GridNodeStateDataProvider());
    }
}
