package com.appliedmoremachines.client;

import com.appliedmoremachines.production.MachineUpgradeRules;

import appeng.client.gui.Icon;
import appeng.client.gui.widgets.AE2Button;
import net.minecraft.client.gui.components.Tooltip;
import com.mojang.blaze3d.systems.RenderSystem;
import appeng.core.localization.ButtonToolTips;
import appeng.items.tools.GuideItem;
import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.InfusionOutputSide;
import com.appliedmoremachines.SieveMenu;
import guideme.GuidesCommon;
import guideme.PageAnchor;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.fml.ModList;

import com.appliedmoremachines.SieveBlockEntity;

public final class SieveScreen extends AbstractContainerScreen<SieveMenu> {
    public static final int PROGRESS_X = 67, PROGRESS_Y = 33, PROGRESS_WIDTH = 24, PROGRESS_HEIGHT = 20;
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID,
            "textures/gui/ae_sieve_gui.png");
    private static final int PANEL = 0xffcbccd4, BORDER = 0xff413f54, LIGHT = 0xfff2f2f2;
    private static final int MAIN_WIDTH = 176, MAIN_HEIGHT = 184, CONFIG_SIZE = 136;
    private final List<AltarIconButton> icons = new ArrayList<>();
    private FactoryProgressMask progressMask;
    private AltarIconButton configuration;
    private boolean configurationOpen, controlPress;
    private int choicePage;
    private TextButton passive, direct, compact;
    private static final int CHOICES_PER_PAGE = 27;
    private static final ResourceLocation SELECTOR = ResourceLocation.parse("ae2mm:textures/gui/ae_adaptive_compact_factory/crystal_catalyst_selector.png");

    public SieveScreen(SieveMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = MAIN_WIDTH;
        imageHeight = MAIN_HEIGHT;
    }

    public boolean isRecipeAreaAvailable() { return !configurationOpen && !menu.selectorOpen() && menu.getCarried().isEmpty(); }

    @Override protected void init() {
        imageWidth = configurationOpen ? CONFIG_SIZE : MAIN_WIDTH;
        imageHeight = configurationOpen ? CONFIG_SIZE : MAIN_HEIGHT;
        super.init();
        icons.clear();
        configuration = null;
        passive = direct = compact = null;
        menu.setConfigurationOpen(configurationOpen);
        if (configurationOpen) {
            icon(CONFIG_SIZE - 24, 6, () -> Component.translatable("gui.ae2mm.return"), b -> changePage(false),
                    () -> false, null, GuiIconSprites.RETURN);
            addSide(InfusionOutputSide.TOP, 60, 30);
            addSide(InfusionOutputSide.LEFT, 28, 62);
            addSide(InfusionOutputSide.FRONT, 60, 62);
            addSide(InfusionOutputSide.RIGHT, 92, 62);
            addSide(InfusionOutputSide.BOTTOM, 60, 94);
            addSide(InfusionOutputSide.BACK, 92, 94);
        } else {
            icon(-20, 4, () -> ButtonToolTips.OpenGuide.text(), b -> {
                if (minecraft.player != null) GuidesCommon.openGuide(minecraft.player, GuideItem.GUIDE_ID, PageAnchor.page(ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, SieveBlockEntity.id(menu.isHammer()) + ".md")));
            }, () -> false, () -> Icon.HELP, null);
            icon(-20, 24, () -> ButtonToolTips.AutoExport.text(), b -> send(0), menu::autoExport,
                    () -> menu.autoExport() ? Icon.AUTO_EXPORT_ON : Icon.AUTO_EXPORT_OFF, null);
            configuration = icon(-20, 44, () -> Component.translatable("gui.ae2mm.output_configuration"),
                    b -> changePage(true), () -> false, null, GuiIconSprites.DIRECTION);
            configuration.visible = configuration.active = menu.autoExport();
            var label = Component.translatable("gui.ae2mm.sieve.passive");
            int buttonWidth = Math.max(22, font.width(label) + 8);
            passive = addRenderableWidget(new TextButton(43, buttonWidth, label, SieveMenu.SELECT, menu::passive));
            passive.setTooltip(Tooltip.create(Component.translatable("gui.ae2mm.sieve.passive_tooltip")));
            direct = addRenderableWidget(new TextButton(46 + buttonWidth, 22, Component.literal("AE"), SieveMenu.DIRECT, menu::direct));
            direct.setTooltip(Tooltip.create(Component.translatable("gui.ae2mm.sieve.direct_tooltip")));
            if (!menu.isHammer()) {
                var text = Component.translatable("gui.ae2mm.sieve.compact");
                compact = addRenderableWidget(new TextButton(71 + buttonWidth, Math.max(22, font.width(text) + 8), text,
                        SieveMenu.COMPACT, menu::compact));
                compact.setTooltip(Tooltip.create(Component.translatable("gui.ae2mm.sieve.compact_tooltip")));
            }
        }
    }

    private AltarIconButton icon(int x, int y, Supplier<Component> title, Button.OnPress press,
            BooleanSupplier selected, Supplier<Icon> ae, GuiIconSprites project) {
        var icon = new AltarIconButton(leftPos + x, topPos + y, title, press, selected, ae, project);
        icons.add(icon);
        return addRenderableWidget(icon);
    }

    private void addSide(InfusionOutputSide side, int x, int y) {
        icon(x, y, () -> sideText(side), b -> send(side.buttonId()), () -> menu.isOutputSideEnabled(side), null, null);
    }

    private Component sideText(InfusionOutputSide side) {
        return Component.translatable("gui.ae2mm.output_side." + side.name().toLowerCase(Locale.ROOT));
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private void changePage(boolean open) {
        if (open && !menu.autoExport()) return;
        configurationOpen = open;
        send(open ? SieveMenu.CONFIG_PAGE : SieveMenu.MAIN_PAGE);
        setFocused(null);
        clearWidgets();
        init();
    }

    @Override protected void renderBg(GuiGraphics g, float tick, int mouseX, int mouseY) {
        if (configurationOpen) {
            panel(g, leftPos, topPos, imageWidth, imageHeight);
            return;
        }
        g.blit(TEXTURE, leftPos, topPos, 0, 0, MAIN_WIDTH, MAIN_HEIGHT, 256, 256);
        float progress = menu.progress();
        if (progress > 0F) {
            if (progressMask == null) progressMask = new FactoryProgressMask(TEXTURE,
                    PROGRESS_X, PROGRESS_Y, PROGRESS_WIDTH, PROGRESS_HEIGHT);
            progressMask.draw(g, leftPos, topPos, progress);
        }
        panel(g, leftPos - 24, topPos, 24, toolbarHeight());
        panel(g, leftPos + MAIN_WIDTH, topPos, 24, MultiplicationScreen.panelHeight(menu, 8));
        MultiplicationScreen.drawSlots(g, menu, leftPos, topPos, 5);
    }


    private static void panel(GuiGraphics g, int x, int y, int width, int height) {
        if (height <= 0) return;
        g.fill(x, y, x + width, y + height, BORDER);
        g.fill(x + 1, y + 1, x + width - 1, y + height - 1, LIGHT);
        g.fill(x + 2, y + 2, x + width - 2, y + height - 2, PANEL);
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        if (!configurationOpen) return;
        g.drawString(font, Component.translatable("gui.ae2mm.output_configuration"), 8, 9, BORDER, false);
        sideLabel(g, InfusionOutputSide.TOP, 68, 50);
        sideLabel(g, InfusionOutputSide.LEFT, 36, 82);
        sideLabel(g, InfusionOutputSide.FRONT, 68, 82);
        sideLabel(g, InfusionOutputSide.RIGHT, 100, 82);
        sideLabel(g, InfusionOutputSide.BOTTOM, 68, 114);
        sideLabel(g, InfusionOutputSide.BACK, 100, 114);
    }

    private void sideLabel(GuiGraphics g, InfusionOutputSide side, int centerX, int y) {
        var label = sideText(side);
        g.drawString(font, label, centerX - font.width(label) / 2, y, BORDER, false);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float tick) {
        if (menu.selectorOpen()) { renderSelector(g, mouseX, mouseY); return; }
        if (passive != null) passive.active = menu.getCarried().isEmpty();
        if (configurationOpen && !menu.autoExport()) changePage(false);
        if (configuration != null) configuration.visible = configuration.active = menu.autoExport();
        super.render(g, mouseX, mouseY, tick);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override protected void renderTooltip(GuiGraphics g, int x, int y) {
        if (!configurationOpen && hoveredSlot != null && hoveredSlot.index >= SieveMenu.UPGRADE_START
                && hoveredSlot.index < SieveMenu.UPGRADE_START + 4
                && menu.getCarried().isEmpty()) {
            List<Component> lines = new ArrayList<>();
            if (hoveredSlot.hasItem()) {
                lines.addAll(getTooltipFromContainerItem(hoveredSlot.getItem()));
                lines.add(Component.empty());
            }
            lines.add(Component.translatable("gui.ae2mm.available_upgrades"));
            if (MachineUpgradeRules.available(minecraft.level, menu.upgradeTarget(), MachineUpgradeRules.SPEED)) lines.add(upgradeLine("item.ae2.speed_card"));
            if (MachineUpgradeRules.available(minecraft.level, menu.upgradeTarget(), MachineUpgradeRules.OVERLOAD)) lines.add(upgradeLine("gui.ae2mm.overload_card"));
            g.renderComponentTooltip(font, lines, x, y);
        } else super.renderTooltip(g, x, y);
    }

    private Component upgradeLine(String name) {
        return Component.translatable("gui.ae2mm.upgrade_limit", Component.translatable(name), 4)
                .withStyle(ChatFormatting.GRAY);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (menu.selectorOpen()) {
            int choice = choiceAt(x, y);
            if (button == 0 && choice >= 0) send(SieveMenu.CHOICE + choice);
            else if (button == 0 && y >= selectorTop() + 69 && y < selectorTop() + 84) {
                if (x >= leftPos + 7 && x < leftPos + 30) turn(-1);
                if (x >= leftPos + 146 && x < leftPos + 169) turn(1);
            }
            controlPress = true;
            return true;
        }
        for (var icon : icons) if (icon.mouseClicked(x, y, button)) { controlPress = true; return true; }
        if ((passive != null && passive.mouseClicked(x, y, button)) || (direct != null && direct.mouseClicked(x, y, button))
                || (compact != null && compact.mouseClicked(x, y, button))) {
            controlPress = true;
            return true;
        }
        return configurationOpen || super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        boolean consumed = controlPress;
        controlPress = false;
        for (var icon : icons) consumed |= icon.releasePress();
        if (consumed || configurationOpen || menu.selectorOpen()) { setDragging(false); return true; }
        return super.mouseReleased(x, y, button);
    }

    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        if (configurationOpen) return false;
        if (x >= left + MAIN_WIDTH && x < left + MAIN_WIDTH + 24 && y >= top && y < top + MultiplicationScreen.panelHeight(menu, 8)) return false;
        if (x >= left - 24 && x < left && y >= top && y < top + toolbarHeight()) return false;
        return super.hasClickedOutside(x, y, left, top, button);
    }

    private int toolbarHeight() { return menu.autoExport() ? 64 : 44; }

    private int selectorTop() { return (height - 68) / 2; }
    private int pages() { return Math.max(1, (menu.choices().size() + CHOICES_PER_PAGE - 1) / CHOICES_PER_PAGE); }
    private void turn(int amount) { choicePage = Math.clamp(choicePage + amount, 0, pages() - 1); }
    private int choiceAt(double mouseX, double mouseY) {
        int x = (int) Math.floor(mouseX - leftPos - 8), y = (int) Math.floor(mouseY - selectorTop() - 8);
        if (x < 0 || y < 0 || x >= 9 * 18 || y >= 3 * 18 || x % 18 >= 16 || y % 18 >= 16) return -1;
        int index = choicePage * CHOICES_PER_PAGE + y / 18 * 9 + x / 18;
        return index < menu.choices().size() ? index : -1;
    }
    private void renderSelector(GuiGraphics g, int mouseX, int mouseY) {
        renderTransparentBackground(g);
        int top = selectorTop();
        turn(0);
        g.blit(SELECTOR, leftPos, top, 0, 0, 176, 68, 256, 256);
        int hovered = choiceAt(mouseX, mouseY);
        for (int cell = 0; cell < CHOICES_PER_PAGE; cell++) {
            int n = choicePage * CHOICES_PER_PAGE + cell;
            if (n >= menu.choices().size()) break;
            int x = leftPos + 8 + cell % 9 * 18, y = top + 8 + cell / 9 * 18;
            var stack = menu.choices().get(n);
            if (menu.selected(stack)) g.fill(x, y, x + 16, y + 16, 0x664a8dff);
            if (n == hovered) g.fill(x, y, x + 16, y + 16, 0x55ffffff);
            g.renderItem(stack, x, y);
        }
        if (pages() > 1) {
            panel(g, leftPos, top + 67, 176, 18);
            var page = (choicePage + 1) + " / " + pages();
            g.drawString(font, page, leftPos + (176 - font.width(page)) / 2, top + 72, BORDER, false);
            g.drawString(font, "<", leftPos + 14, top + 72, choicePage == 0 ? 0xff777777 : BORDER, false);
            g.drawString(font, ">", leftPos + 156, top + 72, choicePage + 1 == pages() ? 0xff777777 : BORDER, false);
        }
        if (hovered >= 0) g.renderTooltip(font, menu.choices().get(hovered), mouseX, mouseY);
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!menu.selectorOpen()) return super.mouseScrolled(x, y, horizontal, vertical);
        if (vertical != 0) turn(vertical > 0 ? -1 : 1);
        return true;
    }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return menu.selectorOpen() || super.mouseDragged(x, y, button, dx, dy);
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (!menu.selectorOpen()) return super.keyPressed(key, scan, modifiers);
        if (key == 256 || minecraft.options.keyInventory.matches(key, scan)) onClose();
        return true;
    }
    private final class TextButton extends AE2Button {
        private final BooleanSupplier selected;
        TextButton(int x, int width, Component label, int action, BooleanSupplier selected) {
            super(leftPos + x, topPos + 82, width, 12, label, b -> {
                if (action == SieveMenu.SELECT) {
                    choicePage = 0;
                    menu.requestSelector();
                }
                send(action);
            });
            this.selected = selected;
        }
        @Override protected void renderWidget(GuiGraphics g, int x, int y, float tick) {
            RenderSystem.enableBlend();
            RenderSystem.enableDepthTest();
            g.blitSprite(SPRITES.get(active, isHoveredOrFocused() || selected.getAsBoolean()), getX(), getY(), getWidth(), getHeight());
            int color = !active ? 0xff888888 : selected.getAsBoolean() ? 0xff315c80 : BORDER;
            g.drawString(font, getMessage(), getX() + (getWidth() - font.width(getMessage())) / 2, getY() + 2, color, false);
        }
    }
    @Override public void onClose() {
        if (menu.selectorOpen()) { menu.closeSelector(); send(SieveMenu.MAIN_PAGE); }
        else if (configurationOpen) changePage(false);
        else super.onClose();
    }
    @Override public void removed() { menu.setConfigurationOpen(false); super.removed(); }
}
