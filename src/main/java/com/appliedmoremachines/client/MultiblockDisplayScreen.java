package com.appliedmoremachines.client;

import appeng.client.gui.Icon;
import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.MultiblockDisplayMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class MultiblockDisplayScreen extends AbstractContainerScreen<MultiblockDisplayMenu> {
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(
            AppliedMoreMachines.MOD_ID, "textures/gui/ae_big_gui.png");
    private static final int TOOLBAR_SIZE = 24;

    public MultiblockDisplayScreen(MultiblockDisplayMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 184;
    }

    @Override protected void init() {
        super.init();
        var guide = addRenderableWidget(new AltarIconButton(leftPos - 20, topPos + 4,
                () -> Component.literal("GuideME"), button -> {}, () -> false, () -> Icon.HELP, null));
        guide.active = false;
    }

    @Override protected void renderBg(GuiGraphics graphics, float tick, int x, int y) {
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        graphics.fill(leftPos - TOOLBAR_SIZE, topPos, leftPos, topPos + TOOLBAR_SIZE, 0xff413f54);
        graphics.fill(leftPos - 23, topPos + 1, leftPos - 1, topPos + 23, 0xfff2f2f2);
        graphics.fill(leftPos - 22, topPos + 2, leftPos - 2, topPos + 22, 0xffcbccd4);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) { }

    @Override public void render(GuiGraphics graphics, int x, int y, float tick) {
        super.render(graphics, x, y, tick);
        renderTooltip(graphics, x, y);
    }

    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        if (x >= left - TOOLBAR_SIZE && x < left && y >= top && y < top + TOOLBAR_SIZE) return false;
        return super.hasClickedOutside(x, y, left, top, button);
    }
}
