package com.appliedmoremachines.client;

import appeng.client.gui.Icon;
import appeng.client.gui.widgets.AE2Button;
import appeng.core.localization.ButtonToolTips;
import appeng.items.tools.GuideItem;
import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.structure.StructureUnlocks.Structure;
import com.appliedmoremachines.MultiblockDisplayMenu;
import guideme.GuidesCommon;
import guideme.PageAnchor;
import net.minecraft.client.gui.GuiGraphics;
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
    private AE2Button unlock;
    private AE2Button project;
    private AE2Button place;
    private EnchantingAtlasButton previous;
    private EnchantingAtlasButton next;
    private enum Page {
        PLATFORM(MultiblockDisplayMenu.TOGGLE_PROJECTION, MultiblockDisplayMenu.PLACE_PLATFORM, Structure.MYSTIC, MultiblockDisplayMenu.UNLOCK_PLATFORM),
        ENERGY(MultiblockDisplayMenu.TOGGLE_ENERGY_PROJECTION, MultiblockDisplayMenu.PLACE_ENERGY_HUB, Structure.ENERGY, MultiblockDisplayMenu.UNLOCK_ENERGY_HUB),
        TOWER(MultiblockDisplayMenu.TOGGLE_IMMERSIVE_TOWER_PROJECTION, MultiblockDisplayMenu.PLACE_IMMERSIVE_TOWER, Structure.TOWER, MultiblockDisplayMenu.UNLOCK_IMMERSIVE_TOWER);

        final int project, place, unlock;
        final Structure structure;

        Page(int project, int place, Structure structure, int unlock) {
            this.structure = structure;
            this.unlock = unlock;
            this.project = project;
            this.place = place;
        }
    }

    private Page page = Page.PLATFORM;
    private boolean availabilityInitialized;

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
        previous = addRenderableWidget(new EnchantingAtlasButton(leftPos + imageWidth / 2 - 20, topPos + PAGE_BUTTON_Y,
                16, 16, () -> 32, Component.translatable("gui.ae2mm.mystic_projection.previous_page"), () -> setPage(page == Page.TOWER ? Page.ENERGY : Page.PLATFORM)));
        next = addRenderableWidget(new EnchantingAtlasButton(leftPos + imageWidth / 2 + 4, topPos + PAGE_BUTTON_Y,
                16, 16, () -> 16, Component.translatable("gui.ae2mm.mystic_projection.next_page"), () -> setPage(page == Page.PLATFORM ? Page.ENERGY : Page.TOWER)));
        unlock = addRenderableWidget(new AE2Button(leftPos + imageWidth / 2 - 20, topPos + PAGE_BUTTON_Y + 19, 40, 18,
                Component.translatable("gui.ae2mm.structure_unlock.unlock"), button -> send(page.unlock)));
        int bottom = topPos + imageHeight - 22;
        project = addRenderableWidget(new AE2Button(leftPos + 19, bottom, 66, 18,
                Component.translatable("gui.ae2mm.factory.project"), button -> send(page.project)));
        place = addRenderableWidget(new AE2Button(leftPos + 91, bottom, 66, 18,
                Component.translatable("gui.ae2mm.factory.place"), button -> send(page.place)));
        updateButtons();
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private void updateButtons() {
        if (!availabilityInitialized && menu.setupReady()) {
            availabilityInitialized = true;
            page = menu.selected() ? projectedPage() : menu.platformAvailable() ? Page.PLATFORM : Page.ENERGY;
        }
        if (menu.setupReady() && !menu.platformAvailable() && page == Page.PLATFORM) page = Page.ENERGY;
        previous.active = menu.setupReady() && (page == Page.TOWER || page == Page.ENERGY && menu.platformAvailable());
        next.active = menu.setupReady() && page != Page.TOWER;
        unlock.visible = unlock.active = menu.setupReady() && menu.requiresUnlock(page.structure);
        project.active = place.active = availableOnPage();
        project.setMessage(Component.translatable(projectedOnPage()
                ? "gui.ae2mm.mystic_projection.hide" : "gui.ae2mm.factory.project"));
    }

    private void setPage(Page nextPage) {
        page = nextPage == Page.PLATFORM && !menu.platformAvailable() ? Page.ENERGY : nextPage;
        updateButtons();
    }

    private Page projectedPage() {
        return menu.immersiveTowerSelected() ? Page.TOWER : menu.energyHubSelected() ? Page.ENERGY : Page.PLATFORM;
    }

    private boolean projectedOnPage() { return menu.selected() && menu.projectionEnabled() && projectedPage() == page; }

    private boolean availableOnPage() {
        return menu.setupReady() && !menu.requiresUnlock(page.structure) && !menu.ownerLocked(page.structure)
                && (page != Page.ENERGY || !menu.energyHubLocked());
    }

    private void renderPreview(GuiGraphics graphics) {
        int x = leftPos + (imageWidth - PREVIEW_WIDTH) / 2;
        int y = topPos + 9;
        graphics.fill(x - 2, y - 2, x + PREVIEW_WIDTH + 2, y + PREVIEW_HEIGHT + 2, projectedOnPage() ? 0xff3478ec : 0xff7e7c92);
        graphics.fill(x - 1, y - 1, x + PREVIEW_WIDTH + 1, y + PREVIEW_HEIGHT + 1, 0xffdddde4);
        if (page == Page.ENERGY) EnergyHubThumbnail.draw(graphics, x, y, PREVIEW_WIDTH, PREVIEW_HEIGHT);
        else if (page == Page.PLATFORM) graphics.blit(PLATFORM, x, y, PREVIEW_WIDTH, PREVIEW_HEIGHT,
                0, 0, SOURCE_WIDTH, SOURCE_HEIGHT, SOURCE_WIDTH, SOURCE_HEIGHT);
        else ImmersiveTowerThumbnail.draw(graphics, x, y, PREVIEW_WIDTH, PREVIEW_HEIGHT);
        if (!availableOnPage()) graphics.fill(x - 1, y - 1, x + PREVIEW_WIDTH + 1, y + PREVIEW_HEIGHT + 1, 0x8066666e);
    }

    @Override protected void renderBg(GuiGraphics graphics, float tick, int x, int y) {
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        graphics.fill(leftPos - TOOLBAR_SIZE, topPos, leftPos, topPos + TOOLBAR_SIZE, 0xff413f54);
        graphics.fill(leftPos - 23, topPos + 1, leftPos - 1, topPos + 23, 0xfff2f2f2);
        graphics.fill(leftPos - 22, topPos + 2, leftPos - 2, topPos + 22, 0xffcbccd4);
        renderPreview(graphics);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) { }

    @Override public void render(GuiGraphics graphics, int x, int y, float tick) {
        updateButtons();
        super.render(graphics, x, y, tick);
        renderTooltip(graphics, x, y);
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
