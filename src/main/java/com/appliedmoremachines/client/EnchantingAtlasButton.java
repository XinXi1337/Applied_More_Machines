package com.appliedmoremachines.client;

import java.util.function.IntSupplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class EnchantingAtlasButton extends Button {
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/gui/ae_enchanting_table.png");
    private final IntSupplier spriteRow;
    private boolean pressed;

    EnchantingAtlasButton(int x, int y, int width, int height, IntSupplier spriteRow, Component message, Runnable action) {
        super(x, y, width, height, message, button -> action.run(), DEFAULT_NARRATION);
        this.spriteRow = spriteRow;
    }

    @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int column = !active || pressed ? 2 : isHoveredOrFocused() ? 1 : 0;
        graphics.blit(TEXTURE, getX(), getY(), getWidth(), getHeight(),
                192.0F + column * 16, spriteRow.getAsInt(), 16, 16, 256, 256);
    }

    @Override public void onClick(double mouseX, double mouseY, int button) {
        pressed = true;
        super.onClick(mouseX, mouseY, button);
    }

    boolean releasePress() {
        boolean wasPressed = pressed;
        pressed = false;
        return wasPressed;
    }
}
