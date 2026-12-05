package com.appliedmoremachines;

import appeng.api.stacks.AEItemKey;
import appeng.helpers.ICraftingGridMenu.AutoCraftEntry;
import appeng.menu.locator.MenuLocators;
import appeng.menu.me.crafting.CraftConfirmMenu;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;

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
        if (!display.canConfirmEnergyOrder(player)) return false;
        CraftConfirmMenu.openWithCraftingList(display, player, MenuLocators.forBlockEntity(display), requests(shortages));
        if (player.containerMenu instanceof CraftConfirmMenu confirm && confirm.getHost() == display) {
            display.rememberEnergyOrderPage(player, fromCards);
            return true;
        }
        return false;
    }
}
