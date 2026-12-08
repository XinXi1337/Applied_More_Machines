package com.appliedmoremachines.world;

import net.minecraft.world.entity.EntityType;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.ServerChatEvent;

public final class ChatLightning {
    private static final String TRIGGER = "\u6211\u662f\u841d\u8389\u63a7";
    private static final String TRIGGER_TRADITIONAL = "\u6211\u662f\u863f\u8389\u63a7";
    // The weather spawn path uses this mark before AE2LT's entity-join handler.
    private static final String NATURAL_WEATHER = "ae2lt.natural_weather_lightning";

    private ChatLightning() {}

    public static void onChat(ServerChatEvent event) {
        var text = event.getRawText();
        if (!(TRIGGER.equals(text) || TRIGGER_TRADITIONAL.equals(text)) || !ModList.get().isLoaded("ae2lt")) return;
        var player = event.getPlayer();
        var level = player.serverLevel();
        var bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(player.getX(), player.getY(), player.getZ());
        bolt.getPersistentData().putBoolean(NATURAL_WEATHER, true);
        level.addFreshEntity(bolt);
    }
}
