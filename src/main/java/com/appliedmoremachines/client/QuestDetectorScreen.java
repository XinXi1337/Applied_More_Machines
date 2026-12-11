package com.appliedmoremachines.client;

import appeng.client.gui.widgets.AE2Button;
import com.appliedmoremachines.QuestDetectorMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class QuestDetectorScreen extends AbstractContainerScreen<QuestDetectorMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/gui/jei/ae_jei.png");
    private static final String[] OPTIONS = {"auto_claim", "auto_submit", "store_in_me"};

    public QuestDetectorScreen(QuestDetectorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 100;
    }
    @Override protected void init() {
        super.init();
        for (int i = 0; i < OPTIONS.length; i++) {
            final int setting = i;
            String key = "gui.ae2mm.quest_detector." + OPTIONS[i];
            var button = addRenderableWidget(new AE2Button(leftPos + 38, topPos + 17 + i * 24, 100, 18,
                    Component.translatable(key), b -> {
                        if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, setting);
                    }) {
                @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float tick) {
                    if (menu.enabled(setting)) {
                        g.blitSprite(SPRITES.get(true, true), getX(), getY(), getWidth(), getHeight());
                        renderButtonText(g, font, 2, 0xff517497, 0);
                    } else super.renderWidget(g, mouseX, mouseY, tick);
                }
            });
            button.setTooltip(Tooltip.create(Component.translatable(key + "_hint")));
        }
    }
    @Override protected void renderBg(GuiGraphics g, float tick, int x, int y) {
        g.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
    }
    @Override protected void renderLabels(GuiGraphics g, int x, int y) { }
    @Override public void render(GuiGraphics g, int x, int y, float tick) {
        super.render(g, x, y, tick);
        renderTooltip(g, x, y);
    }
}
