package com.appliedmoremachines.client;

import appeng.client.gui.Icon;
import appeng.client.gui.widgets.AE2Button;
import appeng.core.localization.ButtonToolTips;
import appeng.items.tools.GuideItem;
import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.MultiblockDisplayMenu;
import guideme.GuidesCommon;
import guideme.PageAnchor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class MultiblockDisplayScreen extends AbstractContainerScreen<MultiblockDisplayMenu> {
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(
            AppliedMoreMachines.MOD_ID, "textures/gui/ae_big_gui.png");
    private static final ResourceLocation PLATFORM = ResourceLocation.fromNamespaceAndPath(
            AppliedMoreMachines.MOD_ID, "textures/ae_occ.png");
    private static final int SOURCE_WIDTH = 351;
    private static final int SOURCE_HEIGHT = 245;
    private static final int PREVIEW_HEIGHT = 76;
    private static final int PREVIEW_WIDTH = (SOURCE_WIDTH * PREVIEW_HEIGHT + SOURCE_HEIGHT / 2) / SOURCE_HEIGHT;
    private static final int TOOLBAR_SIZE = 24;
    private static final int PAGE_BUTTON_Y = 94;
    private static final PageAnchor GUIDE = PageAnchor.page(ResourceLocation.parse("ae2mm:ae_multiblock_display.md"));
    private AltarIconButton guide;
    private AE2Button project;
    private AE2Button place;
    private EnchantingAtlasButton previous;
    private EnchantingAtlasButton next;
    private PlatformChoice choice;
    private boolean energyPage;
    private boolean pageInitialized;

    public MultiblockDisplayScreen(MultiblockDisplayMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 184;
    }

    @Override protected void init() {
        super.init();
        guide = addRenderableWidget(new AltarIconButton(leftPos - 20, topPos + 4,
                () -> ButtonToolTips.OpenGuide.text(), button -> {
                    if (minecraft.player != null) GuidesCommon.openGuide(minecraft.player, GuideItem.GUIDE_ID, GUIDE);
                }, () -> false, () -> Icon.HELP, null));
        choice = addRenderableWidget(new PlatformChoice(leftPos + (imageWidth - PREVIEW_WIDTH) / 2, topPos + 9));
        previous = addRenderableWidget(new EnchantingAtlasButton(leftPos + imageWidth / 2 - 20, topPos + PAGE_BUTTON_Y,
                16, 16, () -> 32, Component.translatable("gui.ae2mm.mystic_projection.previous_page"), () -> setPage(false)));
        next = addRenderableWidget(new EnchantingAtlasButton(leftPos + imageWidth / 2 + 4, topPos + PAGE_BUTTON_Y,
                16, 16, () -> 16, Component.translatable("gui.ae2mm.mystic_projection.next_page"), () -> setPage(true)));
        int bottom = topPos + imageHeight - 22;
        project = addRenderableWidget(new AE2Button(leftPos + 19, bottom, 66, 18,
                Component.translatable("gui.ae2mm.factory.project"), button -> send(energyPage
                        ? MultiblockDisplayMenu.TOGGLE_ENERGY_PROJECTION : MultiblockDisplayMenu.TOGGLE_PROJECTION)));
        place = addRenderableWidget(new AE2Button(leftPos + 91, bottom, 66, 18,
                Component.translatable("gui.ae2mm.factory.place"), button -> send(energyPage
                        ? MultiblockDisplayMenu.PLACE_ENERGY_HUB : MultiblockDisplayMenu.PLACE_PLATFORM)));
        setPage(energyPage);
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private void updateButtons() {
        if (!pageInitialized && menu.selected()) {
            pageInitialized = true;
            setPage(menu.energyHubSelected());
        }
        previous.active = energyPage;
        next.active = !energyPage;
        choice.active = !energyPage || !menu.energyHubLocked();
        project.active = place.active = choice.active && selectedOnPage();
        project.setMessage(Component.translatable(selectedOnPage() && menu.projectionEnabled()
                ? "gui.ae2mm.mystic_projection.hide" : "gui.ae2mm.factory.project"));
    }

    private void setPage(boolean energy) {
        energyPage = energy;
        choice.setMessage(Component.translatable(energy ? "gui.ae2mm.energy_hub.title"
                : "gui.ae2mm.mystic_projection_jei.title"));
        choice.setTooltip(Tooltip.create(choice.getMessage()));
        updateButtons();
    }

    private boolean selectedOnPage() { return menu.selected() && menu.energyHubSelected() == energyPage; }

    private final class PlatformChoice extends Button {
        PlatformChoice(int x, int y) {
            super(x - 2, y - 2, PREVIEW_WIDTH + 4, PREVIEW_HEIGHT + 4,
                    Component.translatable("gui.ae2mm.mystic_projection_jei.title"),
                    button -> {
                        pageInitialized = true;
                        send(energyPage ? MultiblockDisplayMenu.SELECT_ENERGY_HUB : MultiblockDisplayMenu.SELECT_PLATFORM);
                    }, DEFAULT_NARRATION);
        }

        @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            int rim = selectedOnPage() ? 0xff3478ec : isHoveredOrFocused() ? 0xff746ea1 : 0xff7e7c92;
            graphics.fill(x, y, x + getWidth(), y + getHeight(), rim);
            graphics.fill(x + 1, y + 1, x + getWidth() - 1, y + getHeight() - 1,
                    selectedOnPage() ? 0xff9ac9ff : 0xffdddde4);
            if (energyPage) EnergyHubThumbnail.draw(graphics, x + 2, y + 2, PREVIEW_WIDTH, PREVIEW_HEIGHT);
            else graphics.blit(PLATFORM, x + 2, y + 2, PREVIEW_WIDTH, PREVIEW_HEIGHT,
                    0, 0, SOURCE_WIDTH, SOURCE_HEIGHT, SOURCE_WIDTH, SOURCE_HEIGHT);
            if (!active) graphics.fill(x + 1, y + 1, x + getWidth() - 1, y + getHeight() - 1, 0x8066666e);
        }
    }

    @Override protected void renderBg(GuiGraphics graphics, float tick, int x, int y) {
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        graphics.fill(leftPos - TOOLBAR_SIZE, topPos, leftPos, topPos + TOOLBAR_SIZE, 0xff413f54);
        graphics.fill(leftPos - 23, topPos + 1, leftPos - 1, topPos + 23, 0xfff2f2f2);
        graphics.fill(leftPos - 22, topPos + 2, leftPos - 2, topPos + 22, 0xffcbccd4);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) { }

    @Override public void render(GuiGraphics graphics, int x, int y, float tick) {
        updateButtons();
        super.render(graphics, x, y, tick);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (guide.releasePress() | previous.releasePress() | next.releasePress()) {
            setDragging(false);
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        if (x >= left - TOOLBAR_SIZE && x < left && y >= top && y < top + TOOLBAR_SIZE) return false;
        return super.hasClickedOutside(x, y, left, top, button);
    }
}
