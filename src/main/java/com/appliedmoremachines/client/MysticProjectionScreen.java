package com.appliedmoremachines.client;

import com.appliedmoremachines.production.MachineUpgradeRules;

import appeng.client.gui.Icon;
import appeng.client.gui.widgets.AE2Button;
import appeng.core.localization.ButtonToolTips;
import appeng.items.tools.GuideItem;
import com.appliedmoremachines.FactoryControllerMenu;
import com.appliedmoremachines.FactoryUpgradeCards;
import com.appliedmoremachines.MysticProjectionMenu;
import guideme.GuidesCommon;
import guideme.PageAnchor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class MysticProjectionScreen extends AbstractContainerScreen<MysticProjectionMenu> {
    private static final ResourceLocation CONTROLLER = ResourceLocation.parse("ae2mm:textures/gui/ae_factory_controller_gui.png");
    private static final ResourceLocation SLOT = ResourceLocation.parse("ae2mm:textures/gui/ae_occ_gui.png");
    private static final PageAnchor GUIDE = PageAnchor.page(ResourceLocation.parse("ae2mm:ae_mystic_projection_platform.md"));
    private static final int TEXT = 0xff343344, GOOD = 0xff28693b, BAD = 0xffa12828;
    private static final int BOUNDARY = 0xff413f54, EDGE = 0xfff2f2f2, PANEL = 0xffcbccd4;
    private AltarIconButton guide, effects;
    private final java.util.List<AE2Button> actions = new java.util.ArrayList<>();
    private FactoryProgressMask progressMask;
    private int materialScroll;

    public MysticProjectionScreen(MysticProjectionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = FactoryControllerMenu.IMAGE_WIDTH;
        imageHeight = menu.projectionSlot() ? MysticProjectionMenu.RIGHT_HEIGHT : FactoryControllerMenu.IMAGE_HEIGHT;
    }

    public boolean isRecipeAreaAvailable() {
        return !menu.projectionSlot() && menu.getCarried().isEmpty();
    }

    @Override protected void init() {
        super.init();
        actions.clear();
        if (!menu.projectionSlot()) for (int i = 0; i < 3; i++) {
            int action = MysticProjectionMenu.PROJECT + i;
            var label = Component.translatable("gui.ae2mm.factory." + switch (i) { case 0 -> "project"; case 1 -> "place"; default -> "dismantle"; });
            actions.add(addRenderableWidget(new AE2Button(leftPos + FactoryControllerScreen.structureButtonX(i),
                    topPos + FactoryControllerScreen.structureButtonY(), FactoryControllerScreen.structureButtonWidth(),
                    FactoryControllerScreen.structureButtonHeight(), label, button -> {
                        if (minecraft.gameMode != null && menu.getCarried().isEmpty()) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
                    })));
        }
        guide = addRenderableWidget(new AltarIconButton(leftPos - 20, topPos + 4,
                () -> ButtonToolTips.OpenGuide.text(), button -> {
                    if (minecraft.player != null) GuidesCommon.openGuide(minecraft.player, GuideItem.GUIDE_ID, GUIDE);
                }, () -> false, () -> Icon.HELP, null));
        effects = menu.projectionSlot() ? null : addRenderableWidget(new AltarIconButton(leftPos - 20, topPos + 24,
                () -> Component.translatable(menu.effectsDisabled() ? "gui.ae2mm.mystic_projection.enable_effects"
                        : "gui.ae2mm.world_interaction.disable_effects"), button -> {
                    if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, MysticProjectionMenu.TOGGLE_EFFECTS);
                }, menu::effectsDisabled, null, GuiIconSprites.DISABLE));
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        panel(graphics, leftPos - 24, topPos, 24, effects == null ? 24 : 44);
        if (menu.projectionSlot()) {
            graphics.blit(SLOT, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
            panel(graphics, leftPos + imageWidth, topPos, 24, MultiplicationScreen.panelHeight(menu, 8));
            MultiplicationScreen.drawSlots(graphics, menu, leftPos, topPos, 8);
        } else {
            int base = FactoryControllerMenu.BASE_HEIGHT;
            graphics.blit(CONTROLLER, leftPos, topPos, 0, 0, imageWidth, base, 256, 256);
            if (progressMask == null) progressMask = new FactoryProgressMask(CONTROLLER);
            progressMask.draw(graphics, leftPos, topPos, menu.progress() / 1000F);
            panel(graphics, leftPos, topPos + base, imageWidth, imageHeight - base);
            for (var slot : menu.slots) Icon.SLOT_BACKGROUND.getBlitter().dest(leftPos + slot.x - 1, topPos + slot.y - 1).blit(graphics);
        }
    }

    private static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        if (height <= 0) return;
        graphics.fill(x, y, x + width, y + height, BOUNDARY);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, EDGE);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, PANEL);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (menu.projectionSlot()) {
            var rows = missingRows();
            materialScroll = Math.clamp(materialScroll, 0, Math.max(0, rows.size() - 5));
            for (int i = 0; i < 5 && i + materialScroll < rows.size(); i++)
                graphics.drawString(font, rows.get(i + materialScroll), 10, 90 + i * 11, BAD, false);
            return;
        }
        var status = Component.translatable("gui.ae2mm.factory.structure_short", Component.translatable(menu.formed()
                ? "gui.ae2mm.factory.formed" : "gui.ae2mm.factory.unformed"));
        graphics.drawString(font, status, 44 - font.width(status) / 2, 10, menu.formed() ? GOOD : BAD, false);
        drawInfo(graphics, Component.translatable("gui.ae2mm.factory.parallel", " " + menu.parallel()), 10, TEXT);
        drawInfo(graphics, Component.translatable("gui.ae2mm.factory.duration", " " + menu.durationTicks()), 27, TEXT);
        drawInfo(graphics, Component.translatable("gui.ae2mm.factory.ae_status", Component.translatable(menu.connected()
                ? "gui.ae2mm.factory.connected" : "gui.ae2mm.factory.disconnected")), 44, menu.connected() ? GOOD : TEXT);
        graphics.drawString(font, Component.translatable(menu.progress() > 0 ? "gui.ae2mm.factory.working" : menu.formed() ? "gui.ae2mm.factory.idle"
                : "gui.ae2mm.factory.waiting_structure"), 10, 64, TEXT, false);
        if (menu.dismantleClicks() > 0) graphics.drawString(font, Component.literal(menu.dismantleClicks() + "/8"), 126, 87, BAD, false);
    }

    private java.util.List<net.minecraft.util.FormattedCharSequence> missingRows() {
        var rows = new java.util.ArrayList<net.minecraft.util.FormattedCharSequence>();
        for (var stack : menu.missing()) rows.addAll(font.split(stack.getHoverName().copy().append(" \u00d7" + stack.getCount()), 153));
        return rows;
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (menu.projectionSlot() && vertical != 0 && isHovering(7, 86, 162, 65, x, y)) {
            materialScroll = Math.clamp(materialScroll + (vertical > 0 ? -1 : 1), 0, Math.max(0, missingRows().size() - 5));
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    private void drawInfo(GuiGraphics graphics, Component value, int y, int color) {
        graphics.drawString(font, value, 94, y, color, false);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!actions.isEmpty()) {
            boolean free = menu.getCarried().isEmpty();
            actions.get(0).active = free;
            actions.get(1).active = free && !menu.formed();
            actions.get(2).active = free && menu.formed();
            actions.get(0).setMessage(Component.translatable(menu.projecting() ? "gui.ae2mm.mystic_projection.hide" : "gui.ae2mm.factory.project"));
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override protected void renderTooltip(GuiGraphics graphics, int x, int y) {
        if (menu.projectionSlot() && hoveredSlot != null && hoveredSlot.index >= MysticProjectionMenu.MATERIAL_SLOTS
                && hoveredSlot.index < MysticProjectionMenu.SLOT_COUNT && menu.getCarried().isEmpty()) {
            var lines = new java.util.ArrayList<Component>();
            if (hoveredSlot.hasItem()) { lines.addAll(getTooltipFromContainerItem(hoveredSlot.getItem())); lines.add(Component.empty()); }
            lines.add(Component.translatable("gui.ae2mm.available_upgrades"));
            for (var card : java.util.List.of(FactoryUpgradeCards.Kind.AE_SPEED, FactoryUpgradeCards.Kind.OVERLOAD)) {
                if (MachineUpgradeRules.available(minecraft.level, "ae2mm:ae_mystic_projection_factory", card == FactoryUpgradeCards.Kind.AE_SPEED ? MachineUpgradeRules.SPEED : MachineUpgradeRules.OVERLOAD)) lines.add(Component.translatable("gui.ae2mm.upgrade_limit", card.label(), 4)
                        .withStyle(net.minecraft.ChatFormatting.GRAY));
            }
            graphics.renderComponentTooltip(font, lines, x, y);
        } else super.renderTooltip(graphics, x, y);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        boolean released = guide.releasePress();
        if (effects != null) released |= effects.releasePress();
        if (released) {
            setDragging(false);
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        if (x >= left - 24 && x < left && y >= top && y < top + (effects == null ? 24 : 44)) return false;
        if (menu.projectionSlot() && x >= left + imageWidth && x < left + imageWidth + 24
                && y >= top && y < top + MultiplicationScreen.panelHeight(menu, 8)) return false;
        return super.hasClickedOutside(x, y, left, top, button);
    }
}
