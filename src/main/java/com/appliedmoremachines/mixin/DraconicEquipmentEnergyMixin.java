package com.appliedmoremachines.mixin;

import com.appliedmoremachines.integration.DraconicEquipmentState;
import com.brandon3055.draconicevolution.api.DataComponentAccessor;
import com.brandon3055.draconicevolution.init.ItemData;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.brandon3055.draconicevolution.api.modules.lib.ModularOPStorage", remap = false)
public abstract class DraconicEquipmentEnergyMixin implements DraconicEquipmentState.EnergyState {
    @Unique private ItemStack amm$equipment;

    @Override public void amm$bindEquipment(ItemStack stack) { amm$equipment = stack; }

    @SuppressWarnings("rawtypes")
    @WrapOperation(method = "markDirty", at = @At(value = "INVOKE", target = "Lcom/brandon3055/draconicevolution/api/DataComponentAccessor$Setter;set(Ljava/util/function/Supplier;Ljava/lang/Object;)V"))
    private void amm$skipAbsentZeroEnergy(DataComponentAccessor.Setter setter, Supplier component, Object value, Operation<Void> original) {
        if (amm$equipment != null && component == ItemData.MODULAR_ENERGY_CAPABILITY && Long.valueOf(0).equals(value)
                && !amm$equipment.has(ItemData.MODULAR_ENERGY_CAPABILITY)) return;
        original.call(setter, component, value);
    }
}
