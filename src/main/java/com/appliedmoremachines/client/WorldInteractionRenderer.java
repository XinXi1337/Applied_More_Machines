package com.appliedmoremachines.client;

import com.appliedmoremachines.WorldInteractionBlock;
import com.appliedmoremachines.WorldInteractionBlockEntity;
import com.appliedmoremachines.world.WorldRecipes;
import com.appliedmoremachines.world.WorldGravity;
import com.appliedmoremachines.world.WorldRecipes.Kind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.TntMinecartRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class WorldInteractionRenderer implements BlockEntityRenderer<WorldInteractionBlockEntity> {
    private static final ResourceLocation BUBBLE = particle("bubble");
    private static final ResourceLocation[] SMOKE = frames("big_smoke_", 12);
    private static final ResourceLocation[] BLAST = frames("explosion_", 16);

    public WorldInteractionRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(WorldInteractionBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (be.getLevel() == null || be.effectsDisabled()) return;
        var mc = Minecraft.getInstance();
        float time = be.getLevel().getGameTime() % 36000 + partial;
        Kind active = be.animating() ? be.displayKind() : null;
        float age = be.effectAge(partial);
        boolean flux = be.lastEffect() == Kind.FLUX && age < 80;
        boolean explosion = be.lastEffect() == Kind.EXPLOSION && age < 10;
        float yaw = switch (be.getBlockState().getValue(WorldInteractionBlock.FACING)) {
            case EAST -> -90;
            case SOUTH -> 180;
            case WEST -> 90;
            default -> 0;
        };
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.translate(-.5, 0, -.5);
        if (active == Kind.WATER || active == Kind.LAVA) renderBasin(be, active, time, yaw, pose, buffers, light, overlay);
        else if (active != null && active != Kind.FLUX && active != Kind.CUSTOM && !explosion
                && be.gravityOperation().holes == 0) {
            var stacks = be.displayItems();
            for (int i = 0; i < stacks.size(); i++) {
                double a = time * Math.PI / 90 + 2 * Math.PI * i / stacks.size();
                renderItem(be, stacks.get(i), pose, buffers, light, overlay, .5 + .21 * Math.cos(a),
                        active == Kind.EXPLOSION ? .70 : .60, .5 + .21 * Math.sin(a), stacks.size() == 1 ? .30f : .21f,
                        time * 2, false);
            }
        }
        if (active == Kind.FLUX || active == null && flux) renderFlux(be, age, pose, buffers, light, overlay);
        if (be.displayKind() == Kind.FIRE && !(be.lastEffect() == Kind.FIRE && age < 4)) {
            pose.pushPose();
            pose.translate(.12, .25, .12);
            pose.scale(.76f, .54f, .76f);
            mc.getBlockRenderer().renderSingleBlock(Blocks.FIRE.defaultBlockState(), pose, buffers, LightTexture.FULL_BRIGHT, overlay);
            pose.popPose();
        }
        if (explosion) {
            sprite(pose, buffers, LightTexture.FULL_BRIGHT, BLAST[Math.min(15, (int) (age * 1.6f))],
                    .5, .57, .5, .31f + .017f * age, 255, yaw);
        } else if (active == Kind.EXPLOSION) {
            float swell = Math.max(0, (be.animationProgress(partial) - .82f) / .18f);
            float size = .31f + .14f * swell * swell;
            pose.pushPose();
            pose.translate(.5 - size / 2, .32, .5 - size / 2);
            pose.scale(size, size, size);
            TntMinecartRenderer.renderWhiteSolidBlock(mc.getBlockRenderer(), Blocks.TNT.defaultBlockState(), pose, buffers,
                    light, (int) (time / 4) % 2 == 0);
            pose.popPose();
        }
        if (be.displayKind() == Kind.BEE && !be.beeEgg().isEmpty()) {
            pose.pushPose();
            WorldBeeRenderer.draw(be, pose, buffers, light, partial);
            pose.popPose();
        }
        if (WorldGravity.loaded()) WorldGravityVisuals.draw(be, partial, time, pose, buffers, light, overlay);
        pose.popPose();
    }

    private static void renderBasin(WorldInteractionBlockEntity be, Kind kind, float time, float yaw, PoseStack pose,
                                    MultiBufferSource buffers, int light, int overlay) {
        var stacks = be.activeItems();
        for (int i = 0; i < stacks.size(); i++) {
            double a = time * Math.PI / 90 + 2 * Math.PI * i / stacks.size();
            double x = (kind == Kind.WATER ? .265625 : .734375) + .07 * Math.cos(a);
            double z = .5 + .22 * Math.sin(a);
            double y = .216 + .025 * Math.sin(time * .12 + i);
            renderItem(be, stacks.get(i), pose, buffers, light, overlay, x, y, z, .25f, time * 2, false);
            // Vanilla sprites are drawn in the block renderer so their entire lifetime remains inside the chamber.
            int count = kind == Kind.WATER ? 7 : 4;
            for (int p = 0; p < count; p++) {
                float phase = ((time / (kind == Kind.WATER ? 18 : 34)) + (float) p / count + i * .17f) % 1;
                double drift = Math.sin(p * 2.4 + phase * 3);
                if (kind == Kind.WATER) {
                    sprite(pose, buffers, light, BUBBLE, x + .023 * drift, y + (.88 - y) * phase, z + .018 * drift,
                            .032f + .014f * phase, (int) (210 * Math.min(1, (1 - phase) * 6)), yaw);
                } else {
                    sprite(pose, buffers, light, SMOKE[Math.min(SMOKE.length - 1, (int) (phase * SMOKE.length))],
                            x + .03 * drift, .26 + .53 * phase, z + .042 * drift,
                            .075f + .08f * phase, (int) (160 * Math.min(phase * 8, 1 - phase)), yaw);
                }
            }
        }
    }

    private static void renderFlux(WorldInteractionBlockEntity be, float age, PoseStack pose, MultiBufferSource buffers,
                                   int light, int overlay) {
        boolean struck = be.lastEffect() == Kind.FLUX && age < 20;
        var dust = struck ? WorldRecipes.item("fluxnetworks:flux_dust") : new ItemStack(Items.REDSTONE);
        renderItem(be, dust, pose, buffers, light, overlay, .5, .286, .5, .19f, 0, true);
        float size = .22f;
        pose.pushPose();
        // The lower face of the impact cube is above the 4.5/16 partition, even at the lowest frame.
        pose.translate(.5 - size / 2, struck && age < 10 ? .299 : .62, .5 - size / 2);
        pose.scale(size, size, size);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                (struck ? Blocks.COBBLESTONE : Blocks.OBSIDIAN).defaultBlockState(), pose, buffers, light, overlay);
        pose.popPose();
    }

    private static void renderItem(WorldInteractionBlockEntity be, ItemStack stack, PoseStack pose, MultiBufferSource buffers,
                                   int light, int overlay, double x, double y, double z, float scale, float angle, boolean flat) {
        if (stack.isEmpty()) return;
        pose.pushPose();
        pose.translate(x, y, z);
        pose.scale(scale, scale, scale);
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        if (flat) pose.mulPose(Axis.XP.rotationDegrees(-90));
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, flat ? ItemDisplayContext.NONE : ItemDisplayContext.FIXED,
                light, overlay, pose, buffers, be.getLevel(), 0);
        pose.popPose();
    }

    private static ResourceLocation[] frames(String prefix, int count) {
        return IntStream.range(0, count).mapToObj(i -> particle(prefix + i)).toArray(ResourceLocation[]::new);
    }

    private static ResourceLocation particle(String name) {
        return ResourceLocation.withDefaultNamespace("textures/particle/" + name + ".png");
    }

    private static void sprite(PoseStack pose, MultiBufferSource buffers, int light, ResourceLocation texture,
                               double x, double y, double z, float size, int alpha, float yaw) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        var vertex = buffers.getBuffer(RenderType.entityTranslucent(texture));
        float r = size / 2;
        for (int i = 0; i < 4; i++) {
            float u = i == 0 || i == 3 ? 0 : 1;
            float v = i < 2 ? 1 : 0;
            vertex.addVertex(pose.last(), u == 0 ? -r : r, v == 1 ? -r : r, 0)
                    .setColor(255, 255, 255, alpha).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light).setNormal(pose.last(), 0, 0, 1);
        }
        pose.popPose();
    }
}
