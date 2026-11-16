package com.appliedmoremachines.mixin;

import com.appliedmoremachines.client.FakeCoreAppearance;
import com.appliedmoremachines.items.FakeCoreItem;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

/** Borrow both model and render stack, including tint, overrides and custom item renderers. */
@Mixin(ItemRenderer.class)
public abstract class FakeCoreItemRendererMixin {
    @WrapMethod(method = "getModel")
    private BakedModel amm$borrowModel(ItemStack stack, Level level, LivingEntity entity, int seed,
            Operation<BakedModel> original) {
        return original.call(FakeCoreAppearance.display(stack), level, entity, seed);
    }

    @WrapMethod(method = "render")
    private void amm$borrowAppearance(ItemStack stack, ItemDisplayContext context, boolean leftHand,
            PoseStack pose, MultiBufferSource buffers, int light, int overlay, BakedModel model,
            Operation<Void> original) {
        if (!FakeCoreItem.isCore(stack)) {
            original.call(stack, context, leftHand, pose, buffers, light, overlay, model);
            return;
        }
        var display = FakeCoreAppearance.display(stack);
        if (FakeCoreItem.isCore(display)) {
            original.call(stack, context, leftHand, pose, buffers, light, overlay, model);
            return;
        }
        FakeCoreAppearance.renderBorrowed(() -> original.call(display, context, leftHand, pose, buffers, light, overlay, model));
    }
}
