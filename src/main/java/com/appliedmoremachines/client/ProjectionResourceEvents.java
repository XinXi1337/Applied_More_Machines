package com.appliedmoremachines.client;

import com.appliedmoremachines.AppliedMoreMachines;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

@EventBusSubscriber(modid = AppliedMoreMachines.MOD_ID, value = Dist.CLIENT)
final class ProjectionResourceEvents {
    @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new EnergyHubWallAnimation());
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {
            ProjectionMeshCache.modelsReloaded();
            MysticOccultismPreview.modelsReloaded();
        });
    }
}
