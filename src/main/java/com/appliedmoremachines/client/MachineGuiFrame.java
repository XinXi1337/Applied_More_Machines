package com.appliedmoremachines.client;

import com.appliedmoremachines.AppliedMoreMachines;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

final class MachineGuiFrame {
    private static final ResourceLocation BASE = ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, "textures/gui/ae_gui.png");
    private static final ResourceLocation SLOTS = ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID,
            "textures/gui/ae_adaptive_compact_factory/ae_adaptive_compact_factory_gui.png");
    private MachineGuiFrame() {}

    static void panel(GuiGraphics g, int x, int y, int width, int height) {
        if (height <= 0) return;
        g.fill(x, y, x + width, y + height, 0xff413f54);
        g.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xfff2f2f2);
        g.fill(x + 2, y + 2, x + width - 2, y + height - 2, 0xffcbccd4);
    }

    static void slot(GuiGraphics g, int itemX, int itemY) {
        g.blit(SLOTS, itemX - 1, itemY - 1, 150, 6, 18, 18, 256, 256);
    }

    static void playerInventory(GuiGraphics g, int left, int inventoryTop, int hotbarTop) {
        g.blit(BASE, left + 7, inventoryTop, 7, 99, 162, 54, 256, 256);
        g.blit(BASE, left + 7, hotbarTop, 7, 157, 162, 18, 256, 256);
    }
}
