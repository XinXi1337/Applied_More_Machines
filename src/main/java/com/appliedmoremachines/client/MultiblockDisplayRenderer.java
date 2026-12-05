package com.appliedmoremachines.client;

import com.appliedmoremachines.FactoryPatternMenu;
import com.appliedmoremachines.MultiblockDisplayBlock;
import com.appliedmoremachines.MultiblockDisplayBlockEntity;
import com.appliedmoremachines.MysticProjectionOperations;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.AABB;

public final class MultiblockDisplayRenderer implements BlockEntityRenderer<MultiblockDisplayBlockEntity> {
    private static final int TITLE = 0xffd5a9ff;
    private static final int GREEN = 0xff55ff55;
    private static final int YELLOW = 0xffffff55;
    private static final int BLUE = 0xff348aff;
    private static final int RED = 0xffff5555;
    private final Font font;

    public MultiblockDisplayRenderer(BlockEntityRendererProvider.Context context) { font = context.getFont(); }

    @Override public AABB getRenderBoundingBox(MultiblockDisplayBlockEntity screen) {
        var pos = screen.getBlockPos();
        var front = screen.displayWallFront();
        if (showsEnergyAnimation(screen)) {
            var right = screen.getBlockState().getValue(MultiblockDisplayBlock.FACING).getCounterClockWise();
            return AABB.encapsulatingFullBlocks(pos, pos.relative(right).above(2)).inflate(.05);
        }
        if (front == null) return new AABB(pos);
        var right = front.getCounterClockWise();
        return AABB.encapsulatingFullBlocks(pos.relative(right.getOpposite()), pos.relative(right, 3).above(3)).inflate(.05);
    }

    static boolean showsEnergyAnimation(MultiblockDisplayBlockEntity screen) {
        return screen.formed() && screen.role() == MultiblockDisplayBlockEntity.Role.ENERGY_HUB_CONTROLLER;
    }

    @Override public void render(MultiblockDisplayBlockEntity screen, float partial, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        var player = Minecraft.getInstance().player;
        if (screen.displayWallFront() != null) renderWall(screen, pose, buffers);
        if (showsEnergyAnimation(screen) && screen.getLevel() != null) {
            double elapsedMs = (screen.getLevel().getGameTime() - screen.energyAnimationStart() + partial) * 50.0;
            EnergyHubWallAnimation.render(screen.getBlockState().getValue(MultiblockDisplayBlock.FACING), elapsedMs, pose, buffers);
        }
        boolean highlight = screen.canBecomePattern() && player != null && !player.isSpectator()
                && (MysticProjectionOperations.isAssignmentTool(player.getMainHandItem())
                || MysticProjectionOperations.isAssignmentTool(player.getOffhandItem()));
        if (!highlight && screen.role() == MultiblockDisplayBlockEntity.Role.NONE) return;
        pose.pushPose();
        try {
            pose.translate(.5, .5, .5);
            pose.mulPose(Axis.YP.rotationDegrees(-screen.getBlockState().getValue(MultiblockDisplayBlock.FACING).toYRot()));
            pose.translate(0, 0, .502);
            if (highlight) {
                var vertices = buffers.getBuffer(RenderType.debugQuads());
                float edge = .49f;
                float inner = .463f;
                bar(vertices, pose.last(), -edge, inner, edge, edge);
                bar(vertices, pose.last(), -edge, -edge, edge, -inner);
                bar(vertices, pose.last(), -edge, -inner, -inner, inner);
                bar(vertices, pose.last(), inner, -inner, edge, inner);
            } else if (screen.role() == MultiblockDisplayBlockEntity.Role.ENERGY_HUB_CONTROLLER) {
                line(Component.translatable("gui.ae2mm.mystic_projection.screen_controller"), -.28f, TITLE, pose, buffers);
                line(Component.translatable(screen.formed() ? "gui.ae2mm.mystic_projection.good"
                        : "gui.ae2mm.mystic_projection.unformed"), -.14f, screen.formed() ? GREEN : YELLOW, pose, buffers);
                line(Component.translatable("gui.ae2mm.energy_hub.generation",
                        AdaptiveCompactFactoryScreen.formatTeslaCount(screen.energyGeneration())), 0, GREEN, pose, buffers);
                line(Component.translatable("gui.ae2mm.energy_hub.balance",
                        AdaptiveCompactFactoryScreen.formatTeslaCount(screen.energyBalance())), .14f, GREEN, pose, buffers);
                line(Component.translatable(screen.energyConnected() ? "gui.ae2mm.energy_hub.connected" : "gui.ae2mm.energy_hub.disconnected"),
                        .28f, screen.energyConnected() ? GREEN : YELLOW, pose, buffers);
            } else if (screen.role() == MultiblockDisplayBlockEntity.Role.IMMERSIVE_TOWER_CONTROLLER) {
                line(Component.translatable("gui.ae2mm.mystic_projection.screen_controller"), -.28f, TITLE, pose, buffers);
                line(Component.translatable(screen.formed() ? "gui.ae2mm.mystic_projection.good"
                        : "gui.ae2mm.mystic_projection.unformed"), -.14f, screen.formed() ? GREEN : YELLOW, pose, buffers);
                line(Component.translatable("gui.ae2mm.mystic_projection.parallel", screen.clientParallel()), 0, GREEN, pose, buffers);
                line(Component.translatable("gui.ae2mm.mystic_projection.speed", screen.clientDuration()), .14f, GREEN, pose, buffers);
                line(Component.translatable(screen.clientConnected() ? "gui.ae2mm.mystic_projection.connected"
                        : "gui.ae2mm.mystic_projection.disconnected"), .28f, screen.clientConnected() ? GREEN : YELLOW, pose, buffers);
            } else if (screen.role() == MultiblockDisplayBlockEntity.Role.ENERGY_HUB_UPGRADE) {
                line(Component.translatable("gui.ae2mm.energy_hub.upgrade"), -.055f, TITLE, pose, buffers);
                line(Component.translatable("gui.ae2mm.energy_hub.open_upgrade"), .065f, GREEN, pose, buffers);
            } else if (screen.role() == MultiblockDisplayBlockEntity.Role.CONTROLLER) {
                line(Component.translatable("gui.ae2mm.mystic_projection.screen_controller"), -.28f, TITLE, pose, buffers);
                line(Component.translatable(screen.formed() ? "gui.ae2mm.mystic_projection.good"
                        : "gui.ae2mm.mystic_projection.unformed"), -.14f, screen.formed() ? GREEN : YELLOW, pose, buffers);
                line(Component.translatable("gui.ae2mm.mystic_projection.parallel", screen.clientParallel()), 0, GREEN, pose, buffers);
                line(Component.translatable("gui.ae2mm.mystic_projection.speed", screen.clientDuration()), .14f, GREEN, pose, buffers);
                line(Component.translatable(screen.clientConnected() ? "gui.ae2mm.mystic_projection.connected"
                        : "gui.ae2mm.mystic_projection.disconnected"), .28f, screen.clientConnected() ? GREEN : YELLOW, pose, buffers);
            } else if (screen.role() == MultiblockDisplayBlockEntity.Role.PROJECTION_SLOT) {
                line(Component.translatable("gui.ae2mm.mystic_projection.screen_slot"), -.055f, TITLE, pose, buffers);
                line(Component.translatable("gui.ae2mm.mystic_projection.screen_slot_prompt"), .065f, GREEN, pose, buffers);
            } else {
                line(Component.translatable("gui.ae2mm.mystic_projection.screen_pattern"), -.055f, TITLE, pose, buffers);
                line(Component.literal(screen.usedPatterns() + "/" + FactoryPatternMenu.PATTERN_SLOT_COUNT),
                        .065f, GREEN, pose, buffers);
                int illegal = Long.bitCount(screen.mysticIllegalSlots());
                if (illegal > 0) line(Component.translatable("gui.ae2mm.mystic_projection.illegal", illegal), .195f, RED, pose, buffers);
            }
        } finally {
            pose.popPose();
        }
    }

    private void renderWall(MultiblockDisplayBlockEntity screen, PoseStack pose, MultiBufferSource buffers) {
        pose.pushPose();
        try {
            pose.translate(.5, .5, .5);
            pose.mulPose(Axis.YP.rotationDegrees(-screen.displayWallFront().toYRot()));
            pose.translate(-1.5, .5, .506);
            if (screen.clientRitualTakesPriority()) {
                var mesh = screen.effectsDisabled() ? null : MysticOccultismPreview.mesh(screen.clientRitual());
                if (mesh != null) {
                    pose.pushPose();
                    pose.translate(2.5, 1.5, 0);
                    float scale = (float)Math.min(4.8 / Math.max(1, mesh.bounds().getXsize()), 2.8 / Math.max(1, mesh.bounds().getZsize()));
                    pose.scale(scale, scale, .022f / (float)Math.max(1, mesh.bounds().getYsize()));
                    pose.mulPose(Axis.XP.rotationDegrees(90));
                    var center = mesh.center();
                    pose.translate(-center.x, -mesh.bounds().minY, -center.z);
                    MysticOccultismPreview.render(mesh, pose.last(), buffers);
                    pose.popPose();
                }
                return;
            }
            var missing = screen.clientMissing();
            if (!missing.isEmpty()) {
                wallLabel(Component.translatable("gui.ae2mm.mystic_projection.order_materials"), 1.5, .5, GREEN, pose, buffers);
                wallLabel(Component.translatable("gui.ae2mm.mystic_projection.bookmark_materials"), .5, .13, YELLOW, pose, buffers);
                var unavailable = screen.materialPatternMissing();
                if (!unavailable.isEmpty()) {
                    var patternNames = Component.empty();
                    for (var stack : unavailable) {
                        if (!patternNames.getSiblings().isEmpty()) patternNames.append("  ");
                        patternNames.append(stack.getHoverName());
                    }
                    wallLabel(Component.translatable("gui.ae2mm.mystic_projection.missing_patterns"), .5, .88, RED, pose, buffers);
                    List<net.minecraft.util.FormattedCharSequence> rows = font.split(patternNames, 80);
                    int last = Math.max(0, rows.size() - 4);
                    int first = last == 0 || screen.getLevel() == null ? 0 : (int)(screen.getLevel().getGameTime() / 45 % (last + 1));
                    pose.pushPose();
                    pose.translate(.075, .74, .002);
                    pose.scale(.0105f, -.0105f, .0105f);
                    for (int row = first; row < Math.min(first + 4, rows.size()); row++)
                        font.drawInBatch(rows.get(row), 0, (row - first) * 11, RED, false, pose.last().pose(), buffers,
                                Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                    pose.popPose();
                }
                var text = Component.empty();
                for (var stack : missing) {
                    if (!text.getSiblings().isEmpty()) text.append("  ");
                    text.append(Component.translatable("gui.ae2mm.mystic_projection.material_amount", stack.getHoverName(), stack.getCount()));
                }
                var rows = font.split(text, 123);
                int last = Math.max(0, rows.size() - 5);
                int first = last == 0 || screen.getLevel() == null ? 0 : (int)(screen.getLevel().getGameTime() / 45 % (last + 1));
                pose.pushPose();
                pose.translate(2.06, .9, .002);
                pose.scale(.015f, -.015f, .015f);
                for (int row = first; row < Math.min(first + 5, rows.size()); row++)
                    font.drawInBatch(rows.get(row), 0, (row - first) * 10, RED, false, pose.last().pose(), buffers,
                            Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                pose.popPose();
            }
            var renderer = Minecraft.getInstance().getItemRenderer();
            for (int i = 0; i < Math.min(16, missing.size()); i++) {
                pose.pushPose();
                pose.translate(4.155 + i % 4 * .23, .853 - i / 4 * .23, .008);
                pose.scale(.19f, .19f, .12f);
                renderer.renderStatic(missing.get(i), ItemDisplayContext.GUI, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, pose, buffers, screen.getLevel(), i);
                pose.popPose();
            }
        } finally { pose.popPose(); }
    }

    private void wallLabel(Component text, double x, double y, int color, PoseStack pose, MultiBufferSource buffers) {
        int width = font.width(text);
        float scale = Math.min(.017f, .86f / Math.max(1, width));
        pose.pushPose();
        pose.translate(x, y, .002);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(text, -width / 2f, -font.lineHeight / 2f, color, false,
                pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private void line(Component text, float y, int color, PoseStack pose, MultiBufferSource buffers) {
        int width = font.width(text);
        float scale = Math.min(.009f, .90f / Math.max(1, width));
        pose.pushPose();
        pose.translate(0, -y, 0);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(text, -width / 2f, -font.lineHeight / 2f, color, false,
                pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private static void bar(VertexConsumer out, PoseStack.Pose pose, float left, float bottom, float right, float top) {
        out.addVertex(pose, left, bottom, 0).setColor(BLUE);
        out.addVertex(pose, right, bottom, 0).setColor(BLUE);
        out.addVertex(pose, right, top, 0).setColor(BLUE);
        out.addVertex(pose, left, top, 0).setColor(BLUE);
    }
}
