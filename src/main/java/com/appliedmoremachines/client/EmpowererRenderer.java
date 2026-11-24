package com.appliedmoremachines.client;

import com.appliedmoremachines.EmpowererBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;

public final class EmpowererRenderer implements BlockEntityRenderer<EmpowererBlockEntity> {
    private final ItemRenderer items;

    public EmpowererRenderer(BlockEntityRendererProvider.Context context) { items = context.getItemRenderer(); }

    @Override public void render(EmpowererBlockEntity machine, float partial, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        var level = machine.getLevel();
        if (level == null || machine.effectsDisabled()) return;
        var materials = machine.displayedMaterials();
        float phase = level.getGameTime() % 240 + partial;
        double radius = materials.size() > 1 ? .21 : 0;
        for (int i = 0; i < materials.size(); i++) {
            double angle = i * Math.PI * 2 / materials.size();
            pose.pushPose();
            pose.translate(.5 + Math.cos(angle) * radius, .53 + Math.sin(phase * Math.PI / 20 + i) * .024,
                    .5 + Math.sin(angle) * radius);
            pose.mulPose(Axis.YP.rotationDegrees(phase * 4.5F + i * 29));
            pose.scale(.59F, .59F, .59F);
            items.renderStatic(materials.get(i), ItemDisplayContext.GROUND, light, overlay, pose,
                    buffers, level, (int) machine.getBlockPos().asLong() + i);
            pose.popPose();
        }
    }
}
