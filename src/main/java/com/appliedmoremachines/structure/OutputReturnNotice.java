package com.appliedmoremachines.structure;

import appeng.api.networking.IManagedGridNode;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.core.definitions.AEItems;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/** Warn once per distinct result while it remains in the completed-output ledger. */
public final class OutputReturnNotice {
    private final Set<CompoundTag> notified = new HashSet<>();

    public static void collect(Set<CompoundTag> blocked, ListTag outputs) {
        for (var value : outputs) {
            if (value instanceof CompoundTag row && row.getLong("Amount") > 0 && row.contains("Key", Tag.TAG_COMPOUND))
                blocked.add(row.getCompound("Key"));
        }
    }

    public void observe(ServerLevel level, IManagedGridNode managed, Consumer<Set<CompoundTag>> collect) {
        observe(collect, () -> {
            var node = managed.getNode();
            var owner = node == null ? null : node.getOwningPlayerProfileId();
            var players = owner == null ? null : level.getServer().getPlayerList();
            var player = players == null ? null : players.getPlayer(owner);
            return player == null ? null : tag -> player.displayClientMessage(message(tag, level.registryAccess()), false);
        });
    }

    void observe(Consumer<Set<CompoundTag>> collect, java.util.function.Supplier<Consumer<CompoundTag>> recipient) {
        Set<CompoundTag> blocked = new LinkedHashSet<>();
        collect.accept(blocked);
        notified.retainAll(blocked);
        if (notified.containsAll(blocked)) return;
        var send = recipient.get();
        if (send == null) return;
        for (var key : blocked) {
            if (notified.add(key.copy())) send.accept(key);
        }
    }

    private static Component message(CompoundTag tag, HolderLookup.Provider registries) {
        try {
            var key = AEKey.fromTagGeneric(registries, tag);
            if (key != null && !(key instanceof AEItemKey item && item.is(AEItems.MISSING_CONTENT))) {
                return blockedMessage(key.getDisplayName());
            }
        } catch (RuntimeException ignored) {
            // Missing optional content remains in the ledger under its serialized key.
        }
        String id = tag.getString("id");
        return blockedMessage(id.isEmpty() ? Component.translatable("chat.ae2mm.unknown_output") : Component.literal(id));
    }

    private static Component blockedMessage(Component name) {
        return Component.translatable("chat.ae2mm.output_return_blocked", name).withStyle(ChatFormatting.RED);
    }
}
