package com.appliedmoremachines.client;

import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.world.WorldModulation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

@EventBusSubscriber(modid = AppliedMoreMachines.MOD_ID, value = Dist.CLIENT)
public final class WorldModulationClient {
    private static Biome.Precipitation weather;
    private WorldModulationClient() {}
    public static void receive(int id) {
        var mode = WorldModulation.Mode.byButton(id);
        weather = mode == null ? null : mode.precipitation;
    }
    public static Biome.Precipitation precipitation(ClientLevel level) {
        return level != null && level.dimension() == Level.OVERWORLD ? weather : null;
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { weather = null; }
}
