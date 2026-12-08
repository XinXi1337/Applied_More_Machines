package com.appliedmoremachines.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

final class EnergyHubItemGhosts {
    private static final int SIZE = 32;
    private final Map<Item, Optional<ResourceLocation>> icons = new IdentityHashMap<>();
    private final int opacity;
    private TextureTarget target;

    EnergyHubItemGhosts() { this(64); }
    EnergyHubItemGhosts(int opacity) { this.opacity = opacity; }

    void draw(Minecraft minecraft, GuiGraphics graphics, ItemStack stack, int x, int y) {
        var icon = icons.computeIfAbsent(stack.getItem(), unused -> capture(minecraft, graphics, stack));
        if (icon.isEmpty()) {
            graphics.renderFakeItem(stack, x, y);
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(icon.get(), x, y, 16, 16, 0, 0, SIZE, SIZE, SIZE, SIZE);
        RenderSystem.disableBlend();
    }

    private Optional<ResourceLocation> capture(Minecraft minecraft, GuiGraphics graphics, ItemStack stack) {
        graphics.flush();
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        var projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var sorting = RenderSystem.getVertexSorting();
        var modelView = RenderSystem.getModelViewStack();
        var color = RenderSystem.getShaderColor().clone();
        modelView.pushMatrix();
        try (var memory = MemoryStack.stackPush()) {
            var viewport = memory.mallocInt(4);
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
            try {
                if (target == null) target = new TextureTarget(SIZE, SIZE, true, Minecraft.ON_OSX);
                target.setClearColor(0, 0, 0, 0);
                target.clear(Minecraft.ON_OSX);
                target.bindWrite(true);
                RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, 16, 16, 0, -1000, 1000), VertexSorting.ORTHOGRAPHIC_Z);
                modelView.identity();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setShaderColor(1, 1, 1, 1);
                RenderSystem.enableDepthTest();
                var iconGraphics = new GuiGraphics(minecraft, minecraft.renderBuffers().bufferSource());
                iconGraphics.renderItem(stack.copyWithCount(1), 0, 0);
                iconGraphics.flush();
                return readIcon(minecraft);
            } finally {
                GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
                GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
                RenderSystem.viewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
            }
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projection, sorting);
            RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
        }
    }

    private Optional<ResourceLocation> readIcon(Minecraft minecraft) {
        var image = new NativeImage(SIZE, SIZE, false);
        boolean ownedByTexture = false;
        try {
            target.bindRead();
            try {
                image.downloadTexture(0, false);
            } finally {
                target.unbindRead();
            }
            image.flipY();
            boolean drawn = false;
            for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
                int pixel = ghostPixel(image.getPixelRGBA(x, y), opacity);
                drawn |= pixel >>> 24 != 0;
                image.setPixelRGBA(x, y, pixel);
            }
            if (!drawn) return Optional.empty();
            var id = minecraft.getTextureManager().register("ae2mm_energy_hub_ghost", new DynamicTexture(image));
            ownedByTexture = true;
            return Optional.of(id);
        } finally {
            if (!ownedByTexture) image.close();
        }
    }

    static int ghostPixel(int abgr) {
        return ghostPixel(abgr, 64);
    }

    static int ghostPixel(int abgr, int opacity) {
        int gray = ((abgr & 255) * 54 + (abgr >>> 8 & 255) * 183 + (abgr >>> 16 & 255) * 19) >>> 8;
        int alpha = ((abgr >>> 24) * opacity + 50) / 100;
        return (alpha << 24) | gray * 0x010101;
    }

    void close(Minecraft minecraft) {
        icons.values().forEach(icon -> icon.ifPresent(minecraft.getTextureManager()::release));
        icons.clear();
        if (target != null) {
            target.destroyBuffers();
            target = null;
        }
    }
}
