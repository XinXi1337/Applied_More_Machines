package com.appliedmoremachines.client;

import appeng.client.gui.Icon;
import appeng.client.gui.widgets.AE2Button;
import appeng.core.localization.ButtonToolTips;
import appeng.items.tools.GuideItem;
import com.appliedmoremachines.WorldModulationMenu;
import com.appliedmoremachines.world.WorldModulation.Mode;
import guideme.GuidesCommon;
import guideme.PageAnchor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;

public final class WorldModulationScreen extends AbstractContainerScreen<WorldModulationMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/gui/ae_world_modulation_gui.png");
    private static final PageAnchor GUIDE = PageAnchor.page(ResourceLocation.parse("ae2mm:ae_world_modulation.md"));
    private AltarIconButton guide;

    public WorldModulationScreen(WorldModulationMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 184;
    }
    @Override protected void init() {
        super.init();
        guide = addRenderableWidget(new AltarIconButton(leftPos - 20, topPos + 4, () -> ButtonToolTips.OpenGuide.text(),
                ignored -> {
                    if (minecraft.player != null) GuidesCommon.openGuide(minecraft.player, GuideItem.GUIDE_ID, GUIDE);
                }, () -> false, () -> Icon.HELP, null));
        button(Mode.RAIN, 12, 16);
        button(Mode.THUNDER, 12, 40);
        button(Mode.SNOW, 110, 16);
        button(Mode.CLEAR, 110, 40);
        button(Mode.NOON, 30, 69);
        button(Mode.MIDNIGHT, 92, 69);
    }
    private void button(Mode mode, int x, int y) {
        String key = "gui.ae2mm.world_modulation." + mode.name;
        var button = addRenderableWidget(new AE2Button(leftPos + x, topPos + y, 54, 18,
                Component.translatable(key), ignored -> {
                    if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, mode.ordinal());
                }) {
            @Override public void playDownSound(SoundManager soundManager) {
                soundManager.play(SimpleSoundInstance.forUI(SoundEvents.PIG_AMBIENT, 1.0F));
            }

            @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float tick) {
                if (!menu.selected(mode)) super.renderWidget(graphics, mouseX, mouseY, tick);
                else {
                    graphics.blitSprite(SPRITES.get(true, true), getX(), getY(), getWidth(), getHeight());
                    renderButtonText(graphics, font, 2, 0xff517497, 0);
                }
            }
        });
        button.setTooltip(Tooltip.create(Component.translatable(key + "_hint")));
    }

    @Override protected void renderBg(GuiGraphics graphics, float tick, int x, int y) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        graphics.fill(leftPos - 24, topPos, leftPos, topPos + 24, 0xff33384d);
        graphics.fill(leftPos - 23, topPos + 1, leftPos - 1, topPos + 23, 0xffeef0f6);
        graphics.fill(leftPos - 22, topPos + 2, leftPos - 2, topPos + 22, 0xffc8cad3);
    }
    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) { }
    @Override public void render(GuiGraphics graphics, int x, int y, float tick) {
        super.render(graphics, x, y, tick);
        renderTooltip(graphics, x, y);
    }
    @Override protected void renderTooltip(GuiGraphics graphics, int x, int y) {
        if (menu.getCarried().isEmpty() && (hoveredSlot == menu.getSlot(0) || hoveredSlot == menu.getSlot(1))) {
            graphics.renderTooltip(font, Component.translatable(hoveredSlot == menu.getSlot(0)
                    ? "gui.ae2mm.world_modulation.pigmee_slot" : "gui.ae2mm.world_modulation.chicken_slot"), x, y);
        } else super.renderTooltip(graphics, x, y);
    }
    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        return !(x >= left - 24 && x < left && y >= top && y < top + 24) && super.hasClickedOutside(x, y, left, top, button);
    }
    @Override public boolean mouseReleased(double x, double y, int button) {
        if (guide != null && guide.releasePress()) {
            setDragging(false);
            return true;
        }
        return super.mouseReleased(x, y, button);
    }
}
