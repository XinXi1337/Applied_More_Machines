package com.appliedmoremachines.client;

import com.appliedmoremachines.ReconstructorBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;

public final class ReconstructorRenderer implements BlockEntityRenderer<ReconstructorBlockEntity> {
    private static final ResourceLocation BEAM = ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");
    public static final float BEAM_BOTTOM = 3F / 16, BEAM_TOP = 14F / 16;
    private final ItemRenderer items;

    public ReconstructorRenderer(BlockEntityRendererProvider.Context context) { items = context.getItemRenderer(); }

    public static float opacity(long until, long now, float partial) {
        return Math.clamp((until - now - partial) / ReconstructorBlockEntity.BEAM_TICKS, 0F, 1F);
    }

    @Override public void render(ReconstructorBlockEntity machine, float partial, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        var level = machine.getLevel();
        if (level == null || machine.effectsDisabled()) return;
        long now = level.getGameTime();
        float phase = now % 240 + partial;
        float alpha = opacity(machine.beamUntil(), now, partial);
        if (machine.beamUntil() != 0 && alpha > 0) {
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            var vertices = buffers.getBuffer(RenderType.beaconBeam(BEAM, true));
            layer(pose, vertices, 0.20F, phase, (int) (72 * alpha));
            pose.mulPose(Axis.YP.rotationDegrees(phase * 4F));
            layer(pose, vertices, 0.13F, phase, (int) (255 * alpha));
            pose.popPose();
            return;
        }
        var stack = machine.displayedMaterial();
        if (stack.isEmpty()) return;
        pose.pushPose();
        pose.translate(0.5, 0.47 + Math.sin(phase * Math.PI / 20) * 0.035, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(phase * 4.5F));
        pose.scale(0.72F, 0.72F, 0.72F);
        items.renderStatic(stack, ItemDisplayContext.GROUND, light, overlay, pose, buffers, level, (int) machine.getBlockPos().asLong());
        pose.popPose();
    }

    private static void layer(PoseStack pose, VertexConsumer vertices, float r, float phase, int alpha) {
        if (alpha <= 0) return;
        float v = -(phase % 20F) / 20F;
        quad(pose.last(), vertices, -r, -r, r, -r, v, alpha);
        quad(pose.last(), vertices, r, -r, r, r, v, alpha);
        quad(pose.last(), vertices, r, r, -r, r, v, alpha);
        quad(pose.last(), vertices, -r, r, -r, -r, v, alpha);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer vertices,
            float x0, float z0, float x1, float z1, float v, int alpha) {
        float high = v + BEAM_TOP - BEAM_BOTTOM;
        vertex(pose, vertices, x0, BEAM_TOP, z0, 0, v, alpha);
        vertex(pose, vertices, x1, BEAM_TOP, z1, 1, v, alpha);
        vertex(pose, vertices, x1, BEAM_BOTTOM, z1, 1, high, alpha);
        vertex(pose, vertices, x0, BEAM_BOTTOM, z0, 0, high, alpha);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer vertices,
            float x, float y, float z, float u, float v, int alpha) {
        vertices.addVertex(pose, x, y, z).setColor(255, 255, 255, alpha).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }
}
