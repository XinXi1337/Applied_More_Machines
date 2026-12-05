package com.appliedmoremachines.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

public final class ImmersiveTowerThumbnail {
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/ae_immer.png");
    private static final int SOURCE_WIDTH = 295, SOURCE_HEIGHT = 354;

    private ImmersiveTowerThumbnail() {}

    public static void draw(GuiGraphics graphics, int x, int y, int width, int height) {
        int drawWidth = Math.max(1, Math.min(width, height * SOURCE_WIDTH / SOURCE_HEIGHT));
        int drawHeight = Math.max(1, Math.min(height, width * SOURCE_HEIGHT / SOURCE_WIDTH));
        graphics.blit(TEXTURE, x + (width - drawWidth) / 2, y + (height - drawHeight) / 2,
                drawWidth, drawHeight, 0, 0, SOURCE_WIDTH, SOURCE_HEIGHT, SOURCE_WIDTH, SOURCE_HEIGHT);
    }
}
