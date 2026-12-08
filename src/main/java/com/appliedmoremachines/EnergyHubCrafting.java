package com.appliedmoremachines;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.helpers.ICraftingGridMenu.AutoCraftEntry;
import appeng.menu.locator.MenuLocators;
import appeng.menu.me.crafting.CraftConfirmMenu;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Hand the finished-item shortage to AE2 without planning or submitting it in the hub. */
final class EnergyHubCrafting {
    private EnergyHubCrafting() {}

    static List<AutoCraftEntry> requests(Map<AEItemKey, Long> shortages) {
        return shortages.entrySet().stream().filter(entry -> entry.getValue() > 0)
                .map(entry -> new AutoCraftEntry(entry.getKey(), Collections.nCopies(Math.toIntExact(entry.getValue()), 0)))
                .toList();
    }

    static boolean open(MultiblockDisplayBlockEntity display, ServerPlayer player, Map<AEItemKey, Long> shortages,
            boolean fromCards) {
        if (open(display, player, shortages)) {
            display.rememberEnergyOrderPage(player, fromCards);
            return true;
        }
        return false;
    }

    static <T extends BlockEntity & MaterialOrderHost> boolean open(T host, ServerPlayer player, Map<AEItemKey, Long> shortages) {
        if (!host.canConfirmMaterialOrder(player)) return false;
        var node = host.getActionableNode();
        if (node == null || node.getGrid() == null) return false;
        var crafting = node.getGrid().getCraftingService();
        var missing = shortages.entrySet().stream().filter(e -> e.getValue() > 0 && !crafting.isCraftable(e.getKey()))
                .map(Map.Entry::getKey).toList();
        if (!missing.isEmpty()) {
            missingPatterns(player, missing);
            return false;
        }
        var queue = requests(shortages);
        if (queue.isEmpty()) return false;
        CraftConfirmMenu.openWithCraftingList(host, player, MenuLocators.forBlockEntity(host), queue);
        return player.containerMenu instanceof CraftConfirmMenu confirm && confirm.getHost() == host;
    }

    static void missingPatterns(Player player, List<? extends AEKey> missing) {
        missing.stream().distinct().forEach(key -> player.displayClientMessage(
                Component.translatable("gui.ae2mm.material_order.pattern", key.getDisplayName()).withStyle(ChatFormatting.RED), false));
    }
}
