package com.appliedmoremachines.integration.jei;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import java.util.List;
import java.util.function.Function;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

final class StructurePreviewWidget<T> implements IRecipeWidget {
    private final List<T> cells;
    private final BlockPos size;
    private final Function<T, BlockPos> offsets;
    private final Function<T, BlockState> states;
    private final ReactorPreviewRotation rotation;
    private final ScreenPosition position;
    private final int width;
    private final int height;

    StructurePreviewWidget(List<T> cells, BlockPos size, Function<T, BlockPos> offsets,
            Function<T, BlockState> states, ReactorPreviewRotation rotation,
            int x, int y, int width, int height) {
        this.cells = cells;
        this.size = size;
        this.offsets = offsets;
        this.states = states;
        this.rotation = rotation;
        this.position = new ScreenPosition(x, y);
        this.width = width;
        this.height = height;
    }

    @Override public ScreenPosition getPosition() { return position; }

    @Override
    public void drawWidget(GuiGraphics graphics, double mouseX, double mouseY) {
        graphics.flush();
        RenderSystem.enableDepthTest();
        var pose = graphics.pose();
        pose.pushPose();
        try {
            pose.translate(width / 2.0, height / 2.0, 120.0);
            float scale = (float) (Math.min(width, height) / Math.sqrt(size.distSqr(BlockPos.ZERO)));
            pose.scale(scale, -scale, scale);
            pose.mulPose(Axis.XP.rotationDegrees(rotation.pitch));
            pose.mulPose(Axis.YP.rotationDegrees(rotation.yaw));
            pose.translate(-size.getX() / 2.0, -size.getY() / 2.0, -size.getZ() / 2.0);

            var minecraft = Minecraft.getInstance();
            BlockRenderDispatcher renderer = minecraft.getBlockRenderer();
            MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
            for (T cell : cells) {
                BlockState state = states.apply(cell);
                pose.pushPose();
                var offset = offsets.apply(cell);
                pose.translate(offset.getX(), offset.getY(), offset.getZ());
                renderer.renderSingleBlock(state, pose, buffers, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
            buffers.endBatch();
        } finally {
            pose.popPose();
            RenderSystem.disableDepthTest();
        }
    }
}
