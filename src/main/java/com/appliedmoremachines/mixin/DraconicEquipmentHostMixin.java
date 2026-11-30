package com.appliedmoremachines.mixin;

import com.appliedmoremachines.integration.DraconicEquipmentState;
import com.brandon3055.draconicevolution.api.modules.lib.ModuleEntity;
import com.brandon3055.draconicevolution.api.modules.lib.ModuleHostImpl;
import com.brandon3055.draconicevolution.init.ItemData;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.brandon3055.draconicevolution.api.modules.lib.ModuleHostImpl", remap = false)
public abstract class DraconicEquipmentHostMixin implements DraconicEquipmentState.HostState {
    @Shadow private boolean isDirty;
    @Shadow public abstract List<ModuleEntity<?>> getModuleEntities();
    @Unique private ItemStack amm$equipment;

    @Override public void amm$bindEquipment(ItemStack stack) {
        amm$equipment = stack;
        if (!DraconicEquipmentState.hasHostData(stack) && getModuleEntities().isEmpty()) isDirty = false;
    }

    @Override public void amm$persistSelection(UUID identity) {
        if (amm$equipment != null && !amm$equipment.has(ItemData.PROVIDER_IDENTITY)) {
            amm$equipment.set(ItemData.PROVIDER_IDENTITY, identity);
        }
    }

    @Inject(method = "regenIdentity", at = @At("TAIL"))
    private void amm$saveExplicitIdentityChange(CallbackInfo ci) {
        if (amm$equipment != null) isDirty = true;
    }

    @Inject(method = "transferModules", at = @At("TAIL"))
    private void amm$saveInheritedModules(ModuleHostImpl source, CallbackInfo ci) {
        if (amm$equipment != null && !getModuleEntities().isEmpty()) isDirty = true;
    }
}
