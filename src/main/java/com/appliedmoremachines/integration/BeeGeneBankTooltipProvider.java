package com.appliedmoremachines.integration;

import appeng.api.integrations.igtooltip.ClientRegistration;
import appeng.api.integrations.igtooltip.CommonRegistration;
import appeng.api.integrations.igtooltip.TooltipProvider;
import appeng.integration.modules.igtooltip.blocks.GridNodeStateDataProvider;
import appeng.integration.modules.igtooltip.blocks.PowerStorageDataProvider;
import com.appliedmoremachines.ModBlockEntities;
import com.appliedmoremachines.BeeGeneBankBlock;
import com.appliedmoremachines.BeeGeneBankBlockEntity;
import net.minecraft.resources.ResourceLocation;

public final class BeeGeneBankTooltipProvider implements TooltipProvider {
    private static final ResourceLocation POWER = ResourceLocation.parse("ae2mm:bee_gene_bank_power_storage");
    private static final ResourceLocation GRID = ResourceLocation.parse("ae2mm:bee_gene_bank_grid_node");

    @Override public void registerCommon(CommonRegistration registration) {
        if (ModBlockEntities.AE_BEE_GENE_BANK == null) return;
        registration.addBlockEntityData(POWER, BeeGeneBankBlockEntity.class, new PowerStorageDataProvider());
        registration.addBlockEntityData(GRID, BeeGeneBankBlockEntity.class, new GridNodeStateDataProvider());
    }

    @Override public void registerClient(ClientRegistration registration) {
        if (ModBlockEntities.AE_BEE_GENE_BANK == null) return;
        registration.addBlockEntityBody(BeeGeneBankBlockEntity.class, BeeGeneBankBlock.class, POWER, new PowerStorageDataProvider());
        registration.addBlockEntityBody(BeeGeneBankBlockEntity.class, BeeGeneBankBlock.class, GRID, new GridNodeStateDataProvider());
    }
}
