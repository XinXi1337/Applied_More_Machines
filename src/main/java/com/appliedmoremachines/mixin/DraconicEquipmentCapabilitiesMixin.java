package com.appliedmoremachines.mixin;

import com.appliedmoremachines.integration.DraconicEquipmentState;
import com.brandon3055.draconicevolution.api.modules.lib.ModularOPStorage;
import com.brandon3055.draconicevolution.api.modules.lib.ModuleHostImpl;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.brandon3055.draconicevolution.init.CapabilityData", remap = false)
public abstract class DraconicEquipmentCapabilitiesMixin {
    @Inject(method = "getItemHostCap", at = @At("RETURN"))
    private static void amm$ignoreConstructionDirtyFlag(ItemStack stack, CallbackInfoReturnable<ModuleHostImpl> cir) {
        if (DraconicEquipmentState.isEquipment(stack)
                && cir.getReturnValue() instanceof DraconicEquipmentState.HostState host) host.amm$bindEquipment(stack);
    }

    @Inject(method = "getEnergyCap", at = @At("RETURN"))
    private static void amm$bindEnergyToStack(ItemStack stack, CallbackInfoReturnable<ModularOPStorage> cir) {
        if (DraconicEquipmentState.isEquipment(stack)
                && cir.getReturnValue() instanceof DraconicEquipmentState.EnergyState storage) storage.amm$bindEquipment(stack);
    }
}
