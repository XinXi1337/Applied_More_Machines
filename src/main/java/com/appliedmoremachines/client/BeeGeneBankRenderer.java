package com.appliedmoremachines.client;

import com.appliedmoremachines.BeeGeneBankBlock;
import com.appliedmoremachines.BeeGeneBankBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Bee;

public final class BeeGeneBankRenderer implements BlockEntityRenderer<BeeGeneBankBlockEntity> {
    private static final ResourceLocation PLATE = ResourceLocation.parse("ae2:block/inscriber_inside");
    private Bee preview;

    public BeeGeneBankRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public void render(BeeGeneBankBlockEntity bank, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay) {
        var level = bank.getLevel();
        if (level == null) return;
        int phase = bank.visualPhase();
        float press = phase == 2 ? Math.max(0, (level.getGameTime() - bank.pressStart()) + partialTick) : 0;
        phase = displayPhase(phase, bank.visualSample(), press);
        if (phase == 0) return;
        if (phase == 1) press = 0;
        float death = Math.max(0, press - BeeGeneBankBlockEntity.PRESS_HALF_TICKS);
        float compression = pressAmount(press);
        float offset = .20F * (1 - compression);
        var mc = Minecraft.getInstance();
        pose.pushPose();
        try {
            pose.translate(.5, .5, .5);
            pose.mulPose(Axis.YP.rotationDegrees(-180 - bank.getBlockState().getValue(BeeGeneBankBlock.FACING).toYRot()));
            pose.translate(-.5, -.5, -.5);
            var vertex = buffers.getBuffer(RenderType.solid());
            var sprite = mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(PLATE);
            plate(vertex, pose.last(), sprite, .52F + offset, true, light, overlay);
            plate(vertex, pose.last(), sprite, .52F - offset, false, light, overlay);
            if (preview == null || preview.level() != level) preview = EntityType.BEE.create(level);
            if (preview != null) {
                float squeeze = Math.clamp(compression, 0, 1);
                pose.translate(.5, .34 + .17 * squeeze, .5);
                pose.mulPose(Axis.YP.rotationDegrees(180));
                if (death > 0) pose.mulPose(Axis.ZP.rotationDegrees(90F * Math.min(1F, death / 5)));
                pose.scale(.43F, .43F * (1 - .96F * squeeze), .43F);
                preview.tickCount = (int) level.getGameTime();
                mc.getEntityRenderDispatcher().render(preview, 0, 0, 0, 0, partialTick, pose, buffers, light);
            }
        } finally {
            pose.popPose();
        }
    }

    static int displayPhase(int phase, boolean sample, float elapsed) {
        // A press may finish on the client before the next server update arrives.
        return phase == 2 && elapsed >= BeeGeneBankBlockEntity.PRESS_TICKS ? (sample ? 1 : 0) : phase;
    }

    // AE2 uses an ease-out-back press followed by an ease-in-quint release.
    static float pressAmount(float elapsed) {
        float phase = Math.clamp(elapsed / BeeGeneBankBlockEntity.PRESS_HALF_TICKS, 0, 2);
        if (phase <= 1) {
            float t = phase - 1;
            return 1 + 2.70158F * t * t * t + 1.70158F * t * t;
        }
        float t = phase - 1;
        return 1 - t * t * t * t * t;
    }

    private static void plate(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite sprite, float y,
            boolean upper, int light, int overlay) {
        float min = .125F, max = .875F;
        var normal = upper ? Direction.DOWN : Direction.UP;
        float z0 = upper ? min : max, z1 = upper ? max : min;
        vertex(out, pose, min, y, z0, sprite.getU(max), sprite.getV(min), normal, light, overlay);
        vertex(out, pose, max, y, z0, sprite.getU(min), sprite.getV(min), normal, light, overlay);
        vertex(out, pose, max, y, z1, sprite.getU(min), sprite.getV(max), normal, light, overlay);
        vertex(out, pose, min, y, z1, sprite.getU(max), sprite.getV(max), normal, light, overlay);

        float hidden = upper ? .92F : .12F;
        float low = upper ? y : hidden, high = upper ? hidden : y;
        float vTop = sprite.getV(upper ? min + hidden - y : min);
        float vBottom = sprite.getV(upper ? min : min + y - hidden);
        for (var side : new Direction[]{Direction.NORTH, Direction.SOUTH}) {
            float z = side == Direction.NORTH ? min : max;
            float x0 = side == Direction.NORTH ? min : max, x1 = side == Direction.NORTH ? max : min;
            vertex(out, pose, x0, low, z, sprite.getU(max), vBottom, side, light, overlay);
            vertex(out, pose, x0, high, z, sprite.getU(max), vTop, side, light, overlay);
            vertex(out, pose, x1, high, z, sprite.getU(min), vTop, side, light, overlay);
            vertex(out, pose, x1, low, z, sprite.getU(min), vBottom, side, light, overlay);
        }
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z, float u, float v,
            Direction normal, int light, int overlay) {
        out.addVertex(pose, x, y, z).setColor(255, 255, 255, 255).setUv(u, v)
                .setOverlay(overlay).setLight(light).setNormal(pose, normal.getStepX(), normal.getStepY(), normal.getStepZ());
    }
}
