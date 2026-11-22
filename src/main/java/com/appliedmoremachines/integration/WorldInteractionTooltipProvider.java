package com.appliedmoremachines.integration;

import appeng.api.integrations.igtooltip.ClientRegistration;
import appeng.api.integrations.igtooltip.CommonRegistration;
import appeng.api.integrations.igtooltip.TooltipProvider;
import appeng.integration.modules.igtooltip.blocks.GridNodeStateDataProvider;
import appeng.integration.modules.igtooltip.blocks.PowerStorageDataProvider;
import com.appliedmoremachines.WorldInteractionBlock;
import com.appliedmoremachines.WorldInteractionBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class WorldInteractionTooltipProvider implements TooltipProvider {
    private static final ResourceLocation POWER = ResourceLocation.parse("ae2mm:world_machine_power");
    private static final ResourceLocation GRID = ResourceLocation.parse("ae2mm:world_machine_grid");
    private static final ResourceLocation ROD = ResourceLocation.parse("ae2mm:world_machine_rod");

    @Override public void registerCommon(CommonRegistration registration) {
        registration.addBlockEntityData(POWER, WorldInteractionBlockEntity.class, new PowerStorageDataProvider());
        registration.addBlockEntityData(GRID, WorldInteractionBlockEntity.class, new GridNodeStateDataProvider());
        registration.addBlockEntityData(ROD, WorldInteractionBlockEntity.class, (player, machine, tag) ->
                tag.putBoolean("AE2MMWorldRod", machine.getBlockState().getValue(WorldInteractionBlock.ROD)));
    }

    @Override public void registerClient(ClientRegistration registration) {
        registration.addBlockEntityBody(WorldInteractionBlockEntity.class, WorldInteractionBlock.class, POWER, new PowerStorageDataProvider());
        registration.addBlockEntityBody(WorldInteractionBlockEntity.class, WorldInteractionBlock.class, GRID, new GridNodeStateDataProvider());
        registration.addBlockEntityBody(WorldInteractionBlockEntity.class, WorldInteractionBlock.class, ROD,
                (machine, context, tooltip) -> {
                    boolean rod = context.serverData().contains("AE2MMWorldRod") ? context.serverData().getBoolean("AE2MMWorldRod")
                            : machine.getBlockState().getValue(WorldInteractionBlock.ROD);
                    tooltip.addLine(Component.translatable("gui.ae2mm.world_machine.rod_" + (rod ? "installed" : "absent")));
                });
    }
}
