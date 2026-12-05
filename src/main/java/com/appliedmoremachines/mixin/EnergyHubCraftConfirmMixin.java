package com.appliedmoremachines.mixin;

import appeng.api.networking.crafting.CalculationStrategy;
import appeng.menu.me.crafting.CraftConfirmMenu;
import com.appliedmoremachines.MultiblockDisplayBlockEntity;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CraftConfirmMenu.class, remap = false)
abstract class EnergyHubCraftConfirmMixin {
    @ModifyVariable(method = "planJob", at = @At("HEAD"), argsOnly = true)
    private CalculationStrategy ae2mm$reportMissingMaterials(CalculationStrategy strategy) {
        var menu = (CraftConfirmMenu) (Object) this;
        // The native multi-item queue defaults to crafting a smaller amount when stock is short.
        return menu.getHost() instanceof MultiblockDisplayBlockEntity ? CalculationStrategy.REPORT_MISSING_ITEMS : strategy;
    }

    @Inject(method = {"broadcastChanges", "startJob"}, at = @At("HEAD"), cancellable = true)
    private void ae2mm$validateConfirmationHost(CallbackInfo ci) {
        var menu = (CraftConfirmMenu) (Object) this;
        if (menu.getHost() instanceof MultiblockDisplayBlockEntity display
                && menu.getPlayer() instanceof ServerPlayer player && !display.canConfirmEnergyOrder(player)) {
            menu.setValidMenu(false);
            ci.cancel();
        }
    }
}
