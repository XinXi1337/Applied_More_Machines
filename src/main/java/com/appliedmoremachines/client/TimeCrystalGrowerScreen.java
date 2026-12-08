package com.appliedmoremachines.client;

import com.appliedmoremachines.production.MachineUpgradeRules;

import appeng.client.gui.Icon;
import appeng.core.localization.ButtonToolTips;
import appeng.items.tools.GuideItem;
import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.InfusionOutputSide;
import com.appliedmoremachines.TimeCrystalGrowerMenu;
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
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.fml.ModList;

import static com.appliedmoremachines.grower.TimeCrystalGrowerItems.ID;

public final class TimeCrystalGrowerScreen extends AbstractContainerScreen<TimeCrystalGrowerMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID,
            "textures/gui/" + ID + "_gui.png");
    private static final ResourceLocation GUIDE = ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, ID + ".md");
    private static final ResourceLocation FIRST_STAGE = ResourceLocation.parse("justdirethings:block/time_crystal_budding_block_state_1");
    private static final ResourceLocation SECOND_STAGE = ResourceLocation.parse("justdirethings:block/time_crystal_budding_block_state_2");
    private static final int PANEL = 0xffcbccd4, BORDER = 0xff413f54, LIGHT = 0xfff2f2f2;
    private static final int MAIN_WIDTH = 176, MAIN_HEIGHT = 184, CONFIG_SIZE = 136;
    private final List<AltarIconButton> icons = new ArrayList<>();
    private FactoryProgressMask progressMask;
    private AltarIconButton configuration;
    private boolean configurationOpen, controlPress;

    public TimeCrystalGrowerScreen(TimeCrystalGrowerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = MAIN_WIDTH;
        imageHeight = MAIN_HEIGHT;
    }

    @Override protected void init() {
        imageWidth = configurationOpen ? CONFIG_SIZE : MAIN_WIDTH;
        imageHeight = configurationOpen ? CONFIG_SIZE : MAIN_HEIGHT;
        super.init();
        icons.clear();
        configuration = null;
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
                if (minecraft.player != null) GuidesCommon.openGuide(minecraft.player, GuideItem.GUIDE_ID, PageAnchor.page(GUIDE));
            }, () -> false, () -> Icon.HELP, null);
            icon(-20, 24, () -> ButtonToolTips.AutoExport.text(), b -> send(0), menu::autoExport,
                    () -> menu.autoExport() ? Icon.AUTO_EXPORT_ON : Icon.AUTO_EXPORT_OFF, null);
            configuration = icon(-20, 44, () -> Component.translatable("gui.ae2mm.output_configuration"),
                    b -> changePage(true), () -> false, null, GuiIconSprites.DIRECTION);
            configuration.visible = configuration.active = menu.autoExport();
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
        send(open ? TimeCrystalGrowerMenu.CONFIG_PAGE : TimeCrystalGrowerMenu.MAIN_PAGE);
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
            if (progressMask == null) progressMask = new FactoryProgressMask(TEXTURE, 76, 30, 24, 18);
            progressMask.draw(g, leftPos, topPos, progress);
        }
        int stage = menu.stage();
        if (stage >= 1) stageIcon(g, TimeCrystalGrowerMenu.FIRST_STAGE_X, FIRST_STAGE);
        if (stage >= 2) stageIcon(g, TimeCrystalGrowerMenu.SECOND_STAGE_X, SECOND_STAGE);
        panel(g, leftPos - 24, topPos, 24, menu.autoExport() ? 64 : 44);
        panel(g, leftPos + MAIN_WIDTH, topPos, 24, MultiplicationScreen.panelHeight(menu, 8));
        MultiplicationScreen.drawSlots(g, menu, leftPos, topPos, 5);
    }

    private void stageIcon(GuiGraphics g, int x, ResourceLocation texture) {
        var sprite = minecraft.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(texture);
        g.blit(leftPos + x, topPos + TimeCrystalGrowerMenu.RESULT_Y, 0, 16, 16, sprite);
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
        if (configurationOpen && !menu.autoExport()) changePage(false);
        if (configuration != null) configuration.visible = configuration.active = menu.autoExport();
        super.render(g, mouseX, mouseY, tick);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override protected void renderTooltip(GuiGraphics g, int x, int y) {
        if (!configurationOpen && hoveredSlot != null && hoveredSlot.index >= TimeCrystalGrowerMenu.UPGRADE_START
                && hoveredSlot.index < TimeCrystalGrowerMenu.UPGRADE_START + TimeCrystalGrowerMenu.UPGRADE_COUNT
                && menu.getCarried().isEmpty()) {
            List<Component> lines = new ArrayList<>();
            if (hoveredSlot.hasItem()) {
                lines.addAll(getTooltipFromContainerItem(hoveredSlot.getItem()));
                lines.add(Component.empty());
            }
            lines.add(Component.translatable("gui.ae2mm.available_upgrades"));
            if (MachineUpgradeRules.available(minecraft.level, "ae2mm:ae_time_crystal_grower", MachineUpgradeRules.SPEED)) lines.add(upgradeLine("item.ae2.speed_card"));
            if (MachineUpgradeRules.available(minecraft.level, "ae2mm:ae_time_crystal_grower", MachineUpgradeRules.OVERLOAD)) lines.add(upgradeLine("gui.ae2mm.overload_card"));
            g.renderComponentTooltip(font, lines, x, y);
        } else super.renderTooltip(g, x, y);
    }

    private Component upgradeLine(String name) {
        return Component.translatable("gui.ae2mm.upgrade_limit", Component.translatable(name), TimeCrystalGrowerMenu.UPGRADE_COUNT)
                .withStyle(ChatFormatting.GRAY);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        for (var icon : icons) if (icon.mouseClicked(x, y, button)) { controlPress = true; return true; }
        return configurationOpen || super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        boolean consumed = controlPress;
        controlPress = false;
        for (var icon : icons) consumed |= icon.releasePress();
        if (consumed || configurationOpen) { setDragging(false); return true; }
        return super.mouseReleased(x, y, button);
    }

    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        if (configurationOpen) return false;
        if (x >= left + MAIN_WIDTH && x < left + MAIN_WIDTH + 24 && y >= top && y < top + MultiplicationScreen.panelHeight(menu, 8)) return false;
        if (x >= left - 24 && x < left && y >= top && y < top + (menu.autoExport() ? 64 : 44)) return false;
        return super.hasClickedOutside(x, y, left, top, button);
    }

    @Override public void onClose() { if (configurationOpen) changePage(false); else super.onClose(); }
    @Override public void removed() { menu.setConfigurationOpen(false); super.removed(); }
}
