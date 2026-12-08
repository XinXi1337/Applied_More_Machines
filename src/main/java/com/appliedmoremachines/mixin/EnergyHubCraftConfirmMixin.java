package com.appliedmoremachines.mixin;

import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.security.IActionSource;
import appeng.menu.me.crafting.CraftConfirmMenu;
import com.appliedmoremachines.MaterialOrderHost;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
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
        return menu.getHost() instanceof MaterialOrderHost ? CalculationStrategy.REPORT_MISSING_ITEMS : strategy;
    }

    @Inject(method = {"broadcastChanges", "startJob"}, at = @At("HEAD"), cancellable = true)
    private void ae2mm$validateConfirmationHost(CallbackInfo ci) {
        var menu = (CraftConfirmMenu) (Object) this;
        if (menu.getHost() instanceof MaterialOrderHost host
                && menu.getPlayer() instanceof ServerPlayer player && !host.canConfirmMaterialOrder(player)) {
            menu.setValidMenu(false);
            ci.cancel();
        }
    }

    @WrapOperation(method = "startJob", at = @At(value = "INVOKE", target = "Lappeng/api/networking/crafting/ICraftingService;submitJob(Lappeng/api/networking/crafting/ICraftingPlan;Lappeng/api/networking/crafting/ICraftingRequester;Lappeng/api/networking/crafting/ICraftingCPU;ZLappeng/api/networking/security/IActionSource;)Lappeng/api/networking/crafting/ICraftingSubmitResult;"))
    private ICraftingSubmitResult ae2mm$deliverToRequester(ICraftingService service, ICraftingPlan plan,
            ICraftingRequester requester, ICraftingCPU cpu, boolean prioritizePower, IActionSource source,
            Operation<ICraftingSubmitResult> original) {
        var menu = (CraftConfirmMenu) (Object) this;
        if (!(menu.getHost() instanceof MaterialOrderHost host) || host.materialOrderRequester() == null)
            return original.call(service, plan, requester, cpu, prioritizePower, source);
        var delivery = host.materialOrderRequester();
        var result = original.call(service, plan, delivery, cpu, prioritizePower, source);
        if (result.successful()) host.trackMaterialOrder(result.link());
        return result;
    }
}
