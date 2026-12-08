package com.appliedmoremachines;

import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.security.IActionHost;
import appeng.api.storage.ISubMenuHost;
import net.minecraft.world.entity.player.Player;

public interface MaterialOrderHost extends IActionHost, ISubMenuHost {
    boolean canConfirmMaterialOrder(Player player);
    default ICraftingRequester materialOrderRequester() { return null; }
    default void trackMaterialOrder(ICraftingLink link) {}
}
