package com.appliedmoremachines.integration;

import appeng.api.integrations.igtooltip.ClientRegistration;
import appeng.api.integrations.igtooltip.TooltipProvider;
import com.appliedmoremachines.MultiblockDisplayBlock;
import com.appliedmoremachines.MultiblockDisplayBlockEntity;
import net.minecraft.resources.ResourceLocation;

public final class MultiblockDisplayTooltipProvider implements TooltipProvider {
    @Override public void registerClient(ClientRegistration registration) {
        registration.addBlockEntityName(MultiblockDisplayBlockEntity.class, MultiblockDisplayBlock.class,
                ResourceLocation.parse("ae2mm:multiblock_display_name"), (display, context) -> display.getName());
    }
}
