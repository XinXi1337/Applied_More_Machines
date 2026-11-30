package com.appliedmoremachines.mixin;

import com.appliedmoremachines.integration.DraconicEquipmentState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.brandon3055.draconicevolution.items.equipment.IModularTieredItem", remap = false)
public interface DraconicEquipmentAttributesMixin {
    @WrapOperation(method = "handleTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;set(Ljava/util/function/Supplier;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object amm$keepBlankAttributesOutOfStack(ItemStack stack, Supplier<?> component, Object data, Operation<Object> original) {
        return DraconicEquipmentState.isBlank(stack) ? null : original.call(stack, component, data);
    }

    @WrapOperation(method = "getDefaultAttributeModifiers", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;get(Ljava/util/function/Supplier;)Ljava/lang/Object;"))
    private Object amm$readBlankAttributes(ItemStack stack, Supplier<?> component, Operation<Object> original) {
        var data = original.call(stack, component);
        return data == null ? DraconicEquipmentState.blankAttributes(stack) : data;
    }
}
