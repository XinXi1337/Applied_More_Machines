package com.appliedmoremachines.client;

import com.appliedmoremachines.WorldModulationBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.data.ModelData;

public final class WorldModulationRenderer implements BlockEntityRenderer<WorldModulationBlockEntity> {
    private final BlockRenderDispatcher renderer;
    private final BlockState pigmee;
    private final RandomSource random = RandomSource.create(42L);

    public WorldModulationRenderer(BlockEntityRendererProvider.Context context) {
        renderer = context.getBlockRenderDispatcher();
        pigmee = BuiltInRegistries.BLOCK.getOptional(WorldModulationBlockEntity.PIGMEE).map(block -> block.defaultBlockState()).orElse(null);
    }

    @Override public void render(WorldModulationBlockEntity machine, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        var level = machine.getLevel();
        if (pigmee == null || level == null || !machine.displaysPigmee()) return;
        float rotation = ((level.getGameTime() % 240) + partialTick) * 1.5F;
        pose.pushPose();
        try {
            pose.translate(0.5, 0.5, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(rotation));
            pose.scale(0.72F, 0.72F, 0.72F);
            pose.translate(-0.5, -5.0 / 16.0, -0.5);
            // ENTITYBLOCK_ANIMATED bypasses baked geometry in renderSingleBlock.
            var model = renderer.getBlockModel(pigmee);
            random.setSeed(42L);
            for (var layer : model.getRenderTypes(pigmee, random, ModelData.EMPTY)) {
                renderer.getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderTypeHelper.getEntityRenderType(layer, false)),
                        pigmee, model, 1, 1, 1, light, overlay, ModelData.EMPTY, layer);
            }
        } finally {
            pose.popPose();
        }
    }
}
