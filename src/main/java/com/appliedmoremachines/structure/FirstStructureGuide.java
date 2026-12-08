package com.appliedmoremachines.structure;

import appeng.items.tools.GuideItem;
import guideme.GuidesCommon;
import guideme.PageAnchor;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.ServerChatEvent;

public final class FirstStructureGuide extends SavedData {
    private static final long MINUTE_MS = 60_000;
    private boolean seen;
    private UUID recipient;
    private long expires;
    private String page = "";

    private static FirstStructureGuide data(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(FirstStructureGuide::new, FirstStructureGuide::load), "ae2mm_first_structure_guide");
    }

    public static void formed(ServerLevel level, UUID owner, String page) {
        if (owner == null || level.getServer() == null || level.getServer().getPlayerList() == null) return;
        var data = data(level.getServer());
        if (data.seen) return;
        data.seen = true;
        data.setDirty();
        var player = level.getServer().getPlayerList().getPlayer(owner);
        if (player == null) {
            data.recipient = owner;
            data.page = page;
        } else data.prompt(player, page);
    }

    private void prompt(ServerPlayer player, String page) {
        recipient = player.getUUID();
        this.page = page;
        expires = System.currentTimeMillis() + MINUTE_MS;
        setDirty();
        player.displayClientMessage(Component.translatable("chat.ae2mm.first_structure_guide").withStyle(ChatFormatting.LIGHT_PURPLE), false);
    }

    public static void login(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.getServer() == null) return;
        var data = data(player.getServer());
        if (player.getUUID().equals(data.recipient) && data.expires == 0 && !data.page.isEmpty()) data.prompt(player, data.page);
    }

    public static void reply(ServerChatEvent event) {
        if (!"\u6211\u4e0d\u77e5\u9053".equals(event.getRawText()) || event.getPlayer().getServer() == null) return;
        var player = event.getPlayer();
        var data = data(player.getServer());
        if (!player.getUUID().equals(data.recipient) || data.expires <= System.currentTimeMillis() || data.page.isEmpty()) return;
        var page = data.page;
        data.recipient = null;
        data.page = "";
        data.setDirty();
        GuidesCommon.openGuide(player, GuideItem.GUIDE_ID, PageAnchor.page(ResourceLocation.fromNamespaceAndPath("ae2mm", page + ".md")));
    }

    private static FirstStructureGuide load(CompoundTag tag, HolderLookup.Provider registries) {
        var result = new FirstStructureGuide();
        result.seen = tag.getBoolean("Seen");
        result.recipient = tag.hasUUID("Recipient") ? tag.getUUID("Recipient") : null;
        result.page = tag.getString("Page");
        result.expires = tag.getLong("Expires");
        return result;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("Seen", seen);
        if (recipient != null) {
            tag.putUUID("Recipient", recipient);
            tag.putString("Page", page);
            tag.putLong("Expires", expires);
        }
        return tag;
    }
}
