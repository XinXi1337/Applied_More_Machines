package com.appliedmoremachines.client;

import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.InfusionPedestaMenu;
import com.appliedmoremachines.InfusionPedestaBlockEntity;
import com.appliedmoremachines.InfusionOutputSide;
import appeng.client.gui.Icon;
import appeng.core.localization.ButtonToolTips;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.ChatFormatting;
import net.neoforged.fml.ModList;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class InfusionPedestaScreen extends AbstractContainerScreen<InfusionPedestaMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AppliedMoreMachines.MOD_ID, "textures/gui/ae_infusion_ui.png");
    private static final int TEXTURE_SIZE = 256;
    private static final int TOOLBAR_WIDTH = 24;
    private static final int TOOLBAR_HEIGHT = 44;
    private static final int PROGRESS_BAR_X = 132 + InfusionPedestaMenu.WORK_OFFSET_X;
    private static final int PROGRESS_BAR_Y = 40;
    static final int ENERGY_BAR_THICKNESS = 6;
    private static final int PROGRESS_BAR_HEIGHT = 18;
    public static final int RECIPE_AREA_X = 78 + InfusionPedestaMenu.WORK_OFFSET_X;
    public static final int RECIPE_AREA_Y = 34;
    public static final int RECIPE_AREA_WIDTH = 21;
    public static final int RECIPE_AREA_HEIGHT = 32;
    private static final int BORDER_COLOR = 0xff413f54;
    private final List<AltarIconButton> iconButtons = new ArrayList<>();
    private AltarIconButton outputConfigurationButton;
    private boolean configurationOpen;
    private boolean controlPress;

    public InfusionPedestaScreen(InfusionPedestaMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        imageWidth = InfusionPedestaMenu.IMAGE_WIDTH;
        imageHeight = InfusionPedestaMenu.IMAGE_HEIGHT;
    }

    @Override
    protected void init() {
        configurationOpen &= menu.isAutoExportEnabled();
        imageWidth = configurationOpen ? 136 : InfusionPedestaMenu.IMAGE_WIDTH;
        imageHeight = configurationOpen ? 136 : InfusionPedestaMenu.IMAGE_HEIGHT;
        super.init();
        iconButtons.clear();
        outputConfigurationButton = null;
        menu.setConfigurationOpen(configurationOpen);
        if (configurationOpen) {
            addIcon(leftPos + 112, topPos + 6,
                    () -> Component.translatable("gui.ae2mm.return"),
                    button -> changePage(false), () -> false, null, GuiIconSprites.RETURN);
            addSide(InfusionOutputSide.TOP, 60, 30);
            addSide(InfusionOutputSide.LEFT, 28, 62);
            addSide(InfusionOutputSide.FRONT, 60, 62);
            addSide(InfusionOutputSide.RIGHT, 92, 62);
            addSide(InfusionOutputSide.BOTTOM, 60, 94);
            addSide(InfusionOutputSide.BACK, 92, 94);
        } else {
            addIcon(leftPos - 20, topPos + 4,
                    () -> ButtonToolTips.OpenGuide.text(), button -> AltarGuide.open(minecraft.player),
                    () -> false, () -> Icon.HELP, null);
            addIcon(leftPos - 20, topPos + 24, this::autoExportDescription,
                    button -> sendSetting(InfusionPedestaMenu.TOGGLE_AUTO_EXPORT),
                    menu::isAutoExportEnabled,
                    () -> menu.isAutoExportEnabled() ? Icon.AUTO_EXPORT_ON : Icon.AUTO_EXPORT_OFF, null);
            outputConfigurationButton = addIcon(leftPos - 20, topPos + 44,
                    () -> Component.translatable("gui.ae2mm.output_configuration"),
                    button -> changePage(true), () -> false, null, GuiIconSprites.DIRECTION);
        }
        updateOutputConfiguration();
    }

    private AltarIconButton addIcon(int x, int y, Supplier<Component> description,
            net.minecraft.client.gui.components.Button.OnPress onPress, BooleanSupplier selected,
            Supplier<Icon> aeIcon, GuiIconSprites projectIcon) {
        AltarIconButton button = new AltarIconButton(x, y, description, onPress, selected, aeIcon, projectIcon);
        iconButtons.add(button);
        return addRenderableWidget(button);
    }

    /** Queried by the optional JEI handler; the configuration page has no recipe progress control. */
    public boolean isRecipeAreaAvailable() {
        return !configurationOpen && menu.getCarried().isEmpty();
    }

    private void addSide(InfusionOutputSide side, int x, int y) {
        addIcon(leftPos + x, topPos + y, () -> Component.translatable(
                        "gui.ae2mm.output_side." + side.name().toLowerCase(Locale.ROOT)),
                button -> sendSetting(side.buttonId()), () -> menu.isOutputSideEnabled(side), null, null);
    }

    private Component autoExportDescription() {
        return Component.empty().append(ButtonToolTips.AutoExport.text()).append("\n")
                .append(menu.isAutoExportEnabled()
                        ? ButtonToolTips.AutoExportOn.text() : ButtonToolTips.AutoExportOff.text());
    }

    private void sendSetting(int buttonId) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, buttonId);
        }
    }

    private void changePage(boolean open) {
        if (open && !menu.isAutoExportEnabled()) {
            return;
        }
        configurationOpen = open;
        sendSetting(open ? InfusionPedestaMenu.CONFIGURATION_PAGE : InfusionPedestaMenu.MAIN_PAGE);
        setFocused(null);
        clearWidgets();
        init();
    }

    private void updateOutputConfiguration() {
        boolean autoExportEnabled = menu.isAutoExportEnabled();
        if (configurationOpen && !autoExportEnabled) {
            changePage(false);
        }
        if (outputConfigurationButton != null) {
            outputConfigurationButton.visible = autoExportEnabled;
            outputConfigurationButton.active = autoExportEnabled;
        }
    }

    private int toolbarHeight() {
        return menu.isAutoExportEnabled() ? TOOLBAR_HEIGHT + 20 : TOOLBAR_HEIGHT;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        MachineGuiFrame.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        if (configurationOpen) return;
        MachineGuiFrame.playerInventory(graphics, leftPos, topPos + InfusionPedestaMenu.PLAYER_Y - 1, topPos + InfusionPedestaMenu.HOTBAR_Y - 1);
        for (int column = 0; column < 3; column++) {
            for (int row = 0; row < 3; row++) MachineGuiFrame.slot(graphics, leftPos + InfusionPedestaMenu.WORK_OFFSET_X + 17 + 18 * column, topPos + 22 + 18 * row);
        }
        graphics.blit(TEXTURE, leftPos + RECIPE_AREA_X, topPos + 34, 78, 34, 60, 32, TEXTURE_SIZE, TEXTURE_SIZE);
        drawProgress(graphics);
        MachineGuiFrame.panel(graphics, leftPos - TOOLBAR_WIDTH, topPos, TOOLBAR_WIDTH, toolbarHeight());
        drawUpgradePanel(graphics);
    }

    private void drawProgress(GuiGraphics graphics) {
        double progress = menu.getProcessingProgress();
        // Crop the cell's padding so even early progress lights part of the crystal.
        int crystalWidth = (int) (13 * progress);
        if (crystalWidth > 0) {
            graphics.blit(TEXTURE, leftPos + InfusionPedestaMenu.WORK_OFFSET_X + 82, topPos + 39, 204.0F, 5.0F,
                    crystalWidth, 23, TEXTURE_SIZE, TEXTURE_SIZE);
        }
        int filled = (int) (PROGRESS_BAR_HEIGHT * progress);
        if (filled > 0) {
            int offset = PROGRESS_BAR_HEIGHT - filled;
            // Source row 33 is transparent; the actual bordered strip is rows 34..51.
            graphics.blit(TEXTURE, leftPos + PROGRESS_BAR_X, topPos + PROGRESS_BAR_Y + offset,
                    176.0F, 34.0F + offset, ENERGY_BAR_THICKNESS, filled, TEXTURE_SIZE, TEXTURE_SIZE);
        }
    }

    static void drawHorizontalEnergyBar(GuiGraphics graphics, int x, int y, int length, double progress) {
        drawRotatedStrip(graphics, x, y, length, 132, 40);
        int filled = (int)(length * Math.clamp(progress, 0, 1));
        if (filled == 0) return;
        graphics.enableScissor(x, y, x + filled, y + ENERGY_BAR_THICKNESS);
        try {
            drawRotatedStrip(graphics, x, y, length, 176, 34);
        } finally {
            graphics.disableScissor();
        }
    }

    private static void drawRotatedStrip(GuiGraphics graphics, int x, int y, int length, int u, int v) {
        var pose = graphics.pose();
        pose.pushPose();
        try {
            pose.translate(x + length, y, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(90));
            graphics.blit(TEXTURE, 0, 0, u, v, ENERGY_BAR_THICKNESS, 1, TEXTURE_SIZE, TEXTURE_SIZE);
            for (int offset = 1; offset < length - 1;) {
                int count = Math.min(PROGRESS_BAR_HEIGHT - 2, length - 1 - offset);
                graphics.blit(TEXTURE, 0, offset, u, v + 1, ENERGY_BAR_THICKNESS, count, TEXTURE_SIZE, TEXTURE_SIZE);
                offset += count;
            }
            graphics.blit(TEXTURE, 0, length - 1, u, v + PROGRESS_BAR_HEIGHT - 1,
                    ENERGY_BAR_THICKNESS, 1, TEXTURE_SIZE, TEXTURE_SIZE);
        } finally {
            pose.popPose();
        }
    }

    private void drawUpgradePanel(GuiGraphics graphics) {
        int x = leftPos + imageWidth;
        int width = InfusionPedestaMenu.UPGRADE_PANEL_WIDTH;
        int height = MultiplicationScreen.panelHeight(menu, InfusionPedestaMenu.UPGRADE_PANEL_HEIGHT);
        MachineGuiFrame.panel(graphics, x, topPos, width, height);
        for (int upgrade = 0; upgrade < InfusionPedestaBlockEntity.UPGRADE_COUNT; upgrade++) {
            int slotX = leftPos + InfusionPedestaMenu.UPGRADE_X;
            int slotY = topPos + InfusionPedestaMenu.UPGRADE_Y + upgrade * InfusionPedestaMenu.SLOT_SPACING;
            Icon.SLOT_BACKGROUND.getBlitter().dest(slotX - 1, slotY - 1).blit(graphics);
            if (!menu.getSlot(InfusionPedestaMenu.UPGRADE_MENU_START + upgrade).hasItem()) {
                Icon.BACKGROUND_UPGRADE.getBlitter().dest(slotX, slotY).blit(graphics);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (configurationOpen) {
            graphics.drawString(font, Component.translatable("gui.ae2mm.output_configuration"),
                    8, 9, BORDER_COLOR, false);
            drawSideLabel(graphics, InfusionOutputSide.TOP, 68, 50);
            drawSideLabel(graphics, InfusionOutputSide.LEFT, 36, 82);
            drawSideLabel(graphics, InfusionOutputSide.FRONT, 68, 82);
            drawSideLabel(graphics, InfusionOutputSide.RIGHT, 100, 82);
            drawSideLabel(graphics, InfusionOutputSide.BOTTOM, 68, 114);
            drawSideLabel(graphics, InfusionOutputSide.BACK, 100, 114);
        }
    }

    private void drawSideLabel(GuiGraphics graphics, InfusionOutputSide side, int centerX, int y) {
        Component label = Component.translatable(
                "gui.ae2mm.output_side." + side.name().toLowerCase(Locale.ROOT));
        graphics.drawString(font, label, centerX - font.width(label) / 2, y, BORDER_COLOR, false);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        if (!configurationOpen && mouseX >= left + imageWidth
                && mouseX < left + imageWidth + InfusionPedestaMenu.UPGRADE_PANEL_WIDTH
                && mouseY >= top && mouseY < top + MultiplicationScreen.panelHeight(menu, InfusionPedestaMenu.UPGRADE_PANEL_HEIGHT)) {
            return false;
        }
        if (configurationOpen || mouseX >= left - TOOLBAR_WIDTH && mouseX < left
                && mouseY >= top && mouseY < top + toolbarHeight()) {
            return false;
        }
        return super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (var icon : iconButtons) {
            if (icon.mouseClicked(mouseX, mouseY, button)) {
                controlPress = true;
                return true;
            }
        }
        return configurationOpen || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        boolean wasButtonPress = controlPress;
        controlPress = false;
        for (AltarIconButton iconButton : iconButtons) {
            wasButtonPress |= iconButton.releasePress();
        }
        if (wasButtonPress || configurationOpen) {
            setDragging(false);
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        if (configurationOpen) {
            changePage(false);
        } else {
            super.onClose();
        }
    }

    @Override
    public void removed() {
        menu.setConfigurationOpen(false);
        super.removed();
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (MultiplicationScreen.tooltip(graphics, font, hoveredSlot, menu.getCarried(), mouseX, mouseY, this::getTooltipFromContainerItem)) return;
        if (!configurationOpen && hoveredSlot != null
                && hoveredSlot.index >= InfusionPedestaMenu.UPGRADE_MENU_START
                && hoveredSlot.index < InfusionPedestaMenu.UPGRADE_MENU_START + InfusionPedestaBlockEntity.UPGRADE_COUNT) {
            List<Component> lines = new ArrayList<>();
            if (hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
                lines.addAll(getTooltipFromContainerItem(hoveredSlot.getItem()));
                lines.add(Component.empty());
            }
            lines.add(Component.translatable("gui.ae2mm.available_upgrades"));
            lines.add(Component.translatable("gui.ae2mm.upgrade_limit",
                    Component.translatable("item.ae2.speed_card"), InfusionPedestaBlockEntity.UPGRADE_COUNT)
                    .withStyle(ChatFormatting.GRAY));
            if (ModList.get().isLoaded("ae2cs")) {
                lines.add(Component.translatable("gui.ae2mm.upgrade_limit",
                        Component.translatable("gui.ae2mm.overload_card"), InfusionPedestaBlockEntity.UPGRADE_COUNT)
                        .withStyle(ChatFormatting.GRAY));
            }
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }
        super.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        updateOutputConfiguration();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (!configurationOpen && isHovering(PROGRESS_BAR_X, PROGRESS_BAR_Y,
                ENERGY_BAR_THICKNESS, PROGRESS_BAR_HEIGHT, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable(
                    "gui.ae2mm.progress", (int) (100 * menu.getProcessingProgress())), mouseX, mouseY);
        }
    }
}
