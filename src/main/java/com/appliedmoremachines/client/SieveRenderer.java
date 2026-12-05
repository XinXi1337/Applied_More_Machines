package com.appliedmoremachines.client;

import com.appliedmoremachines.SieveBlock;
import com.appliedmoremachines.SieveBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

public final class SieveRenderer implements BlockEntityRenderer<SieveBlockEntity> {
    private static final Map<String, RenderType> LAYERS = java.util.stream.Stream.of(
            "string_mesh", "flint_mesh", "iron_mesh", "golden_mesh", "diamond_mesh", "netherite_mesh")
            .collect(java.util.stream.Collectors.toUnmodifiableMap(key -> key, key -> RenderType.entityCutoutNoCull(
                    ResourceLocation.fromNamespaceAndPath("exdeorum", "textures/item/mesh/" + key + ".png"))));
    public SieveRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public void render(SieveBlockEntity machine, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay) {
        var mesh = machine.visualMesh();
        if (mesh.isEmpty()) return;
        var layer = LAYERS.get(BuiltInRegistries.ITEM.getKey(mesh.getItem()).getPath());
        if (layer == null) return;
        pose.pushPose();
        pose.translate(.5, 8.5 / 16, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-machine.getBlockState().getValue(SieveBlock.FACING).toYRot() + 180));
        var out = buffers.getBuffer(layer);
        quad(out, pose.last(), -.375F, -.375F, 0, 0, light, overlay);
        quad(out, pose.last(), -.375F, .375F, 0, 1, light, overlay);
        quad(out, pose.last(), .375F, .375F, 1, 1, light, overlay);
        quad(out, pose.last(), .375F, -.375F, 1, 0, light, overlay);
        pose.popPose();
    }
    private static void quad(VertexConsumer out, PoseStack.Pose pose, float x, float z, float u, float v, int light, int overlay) {
        out.addVertex(pose, x, 0, z).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(overlay)
                .setLight(light).setNormal(pose, 0, 1, 0);
    }
}