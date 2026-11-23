package com.appliedmoremachines.client;

import appeng.client.gui.Icon;
import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.FactoryControllerBlockEntity;
import com.appliedmoremachines.FactoryControllerMenu;
import com.appliedmoremachines.FactoryUpgradeCards;
import com.appliedmoremachines.factory.FactoryProcessor;
import com.appliedmoremachines.factory.FactoryStructure.Upgrade;
import com.appliedmoremachines.factory.FactoryUpgrades;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.neoforged.fml.ModList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

/** Compact controller interface; no player inventory slots are part of this panel. */
public final class FactoryControllerScreen extends AbstractContainerScreen<FactoryControllerMenu> {
    public static final int RECIPE_AREA_X = 24;
    public static final int RECIPE_AREA_Y = 27;
    public static final int RECIPE_AREA_WIDTH = 40;
    public static final int RECIPE_AREA_HEIGHT = 28;
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AppliedMoreMachines.MOD_ID, "textures/gui/ae_factory_controller_gui.png");
    private static final int TEXTURE_SIZE = 256;
    private static final ResourceLocation UPGRADE_TEXTURE = ResourceLocation.parse(
            "ae2mm:textures/gui/jei/ae_adaptive_compact_factory_jei.png");
    private static final int BORDER = 0xff747783;
    private static final int PANEL = 0xffd8dae2;
    private static final int TEXT = 0xff343344;
    private static final int MUTED = 0xff666776;
    private static final int GOOD = 0xff28693b;
    private static final int BAD = 0xffa12828;
    private static final int BUTTON_Y = 99;
    private static final int BUTTON_WIDTH = 46;
    private static final int BUTTON_HEIGHT = 18;
    private static final int[] BUTTON_X = {13, 65, 117};
    private static final int UPGRADE_BUTTON_Y = 77;
    private static final int GRID_X = 7, GRID_Y = 6;
    private int heldUpgradeClick = -1;
    private int orderTooltipState = -1;
    private static final int INFO_X = 94;
    private FactoryProgressMask progressMask;

    public FactoryControllerScreen(FactoryControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = FactoryControllerMenu.IMAGE_WIDTH;
        imageHeight = FactoryControllerMenu.IMAGE_HEIGHT;
    }

    /** Navigation is supplied by the optional JEI plugin; carrying an item disables the hit area. */
    public boolean isRecipeAreaAvailable() {
        return !menu.upgradePage() && menu.getCarried().isEmpty();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        if (menu.upgradePage()) {
            drawInventoryPanel(graphics);
            graphics.blit(UPGRADE_TEXTURE, leftPos, topPos, 0, 0, 176, 100, TEXTURE_SIZE, TEXTURE_SIZE);
            drawUpgradePanel(graphics);
            int available = FactoryUpgrades.availableMask();
            for (var upgrade : Upgrade.values()) {
                int x = leftPos + GRID_X + upgrade.ordinal() * 18, y = topPos + GRID_Y;
                int bit = upgrade.bit();
                int color = (menu.installedUpgrades() & bit) != 0 ? 0xff76b18c
                        : (menu.selectedUpgrades() & bit) == 0 ? 0
                        : (menu.readyUpgrades() & bit) != 0 ? 0xff779fd3 : 0xffd18989;
                if (color != 0) graphics.fill(x + 1, y + 1, x + 17, y + 17, color);
                var icon = upgradeIcon(upgrade);
                if ((available & bit) != 0) graphics.renderItem(icon, x + 1, y + 1);
            }
            return;
        }
        graphics.blit(TEXTURE, leftPos, topPos, imageWidth, FactoryControllerMenu.BASE_HEIGHT, 0.0F, 0.0F,
                FactoryControllerMenu.IMAGE_WIDTH, FactoryControllerMenu.BASE_HEIGHT, TEXTURE_SIZE, TEXTURE_SIZE);
        if (progressMask == null) progressMask = new FactoryProgressMask(TEXTURE);
        float progress = menu.progress() / 1000F;
        if (menu.processingState() == FactoryProcessor.WORKING && menu.durationTicks() > 0) {
            progress += partialTick / menu.durationTicks();
        }
        progressMask.draw(graphics, leftPos, topPos, progress);
        drawInventoryPanel(graphics);
        drawUpgradePanel(graphics);

    }

    private void drawInventoryPanel(GuiGraphics graphics) {
        int y = topPos + (menu.upgradePage() ? 100 : FactoryControllerMenu.BASE_HEIGHT);
        graphics.fill(leftPos, y, leftPos + imageWidth, topPos + imageHeight, BORDER);
        graphics.fill(leftPos + 1, y + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xfff7f7fa);
        graphics.fill(leftPos + 2, y + 2, leftPos + imageWidth - 2, topPos + imageHeight - 2, PANEL);
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                Icon.SLOT_BACKGROUND.getBlitter().dest(
                        leftPos + FactoryControllerMenu.PLAYER_X + column * FactoryControllerMenu.SLOT_SPACING - 1,
                        topPos + FactoryControllerMenu.PLAYER_Y + row * FactoryControllerMenu.SLOT_SPACING - 1).blit(graphics);
            }
        }
        for (int column = 0; column < 9; column++) {
            Icon.SLOT_BACKGROUND.getBlitter().dest(
                    leftPos + FactoryControllerMenu.PLAYER_X + column * FactoryControllerMenu.SLOT_SPACING - 1,
                    topPos + FactoryControllerMenu.HOTBAR_Y - 1).blit(graphics);
        }
    }

    private void drawUpgradePanel(GuiGraphics graphics) {
        int x = leftPos + imageWidth;
        int width = FactoryControllerMenu.UPGRADE_PANEL_WIDTH;
        int height = MultiplicationScreen.panelHeight(menu, FactoryControllerMenu.UPGRADE_PANEL_HEIGHT);
        graphics.fill(x, topPos, x + width, topPos + height, BORDER);
        graphics.fill(x + 1, topPos + 1, x + width - 1, topPos + height - 1, 0xffffffff);
        graphics.fill(x + 2, topPos + 2, x + width - 2, topPos + height - 2, PANEL);
        for (int slot = 0; slot < FactoryControllerBlockEntity.UPGRADE_COUNT; slot++) {
            int slotX = leftPos + FactoryControllerMenu.UPGRADE_X;
            int slotY = topPos + FactoryControllerMenu.UPGRADE_Y + slot * FactoryControllerMenu.SLOT_SPACING;
            Icon.SLOT_BACKGROUND.getBlitter().dest(slotX - 1, slotY - 1).blit(graphics);
            if (!menu.getSlot(slot).hasItem()) {
                Icon.BACKGROUND_UPGRADE.getBlitter().dest(slotX, slotY).blit(graphics);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (menu.upgradePage()) return;
        centered(graphics, Component.translatable("gui.ae2mm.factory.structure_short",
                Component.translatable(menu.isFormed()
                        ? "gui.ae2mm.factory.formed"
                        : "gui.ae2mm.factory.unformed")),
                44, 10, menu.isFormed() ? GOOD : BAD);

        if (menu.isFormed()) {
            graphics.drawString(font, Component.translatable("gui.ae2mm.factory.parallel",
                    " " + menu.parallel()), INFO_X, 10, TEXT, false);
            graphics.drawString(font, Component.translatable("gui.ae2mm.factory.duration",
                    " " + menu.durationTicks()), INFO_X, 27, TEXT, false);
        } else {
            graphics.drawString(font, Component.translatable("gui.ae2mm.factory.parallel", ""),
                    INFO_X, 10, TEXT, false);
            graphics.drawString(font, Component.translatable("gui.ae2mm.factory.duration", ""),
                    INFO_X, 27, TEXT, false);
        }
        graphics.drawString(font, Component.translatable("gui.ae2mm.factory.ae_status",
                Component.translatable(menu.isAeConnected()
                        ? "gui.ae2mm.factory.connected"
                        : "gui.ae2mm.factory.disconnected")),
                INFO_X, 44, menu.isAeConnected() ? GOOD : MUTED, false);

        drawTaskText(graphics);
        Component action = statusText();
        if (menu.illegalPatterns() == 0 && !action.getString().isEmpty()) centered(graphics, action, 88, 88, statusColor());


    }

    private void drawTaskText(GuiGraphics graphics) {
        String stateKey = switch (menu.processingState()) {
            case FactoryProcessor.WORKING -> "working";
            case FactoryProcessor.OFFLINE -> "waiting_network";
            case FactoryProcessor.NO_POWER -> "waiting_energy";
            case FactoryProcessor.CHEMICAL_MISSING -> "waiting_chemical";
            case FactoryProcessor.RECIPE_CHANGED -> "waiting_recipe";
            case FactoryProcessor.OUTPUT_FULL -> "waiting_output";
            case FactoryProcessor.UNFORMED -> "waiting_structure";
            default -> menu.queuedTasks() > 0 ? "collecting" : "idle";
        };
        graphics.drawString(font, font.plainSubstrByWidth(Component.translatable(
                        "gui.ae2mm.factory." + stateKey).getString(), 155),
                10, 64, TEXT, false);
        String outputs = menu.taskDisplay().stream().map(stack -> stack.what().getDisplayName().getString()
                + " ×" + stack.amount()).collect(java.util.stream.Collectors.joining("，"));
        graphics.drawString(font, font.plainSubstrByWidth(outputs, 155), 10, 76, TEXT, false);
        if (menu.illegalPatterns() > 0) {
            centeredTask(graphics, Component.translatable("gui.ae2mm.factory.illegal_pattern",
                    menu.illegalPatterns()), BAD);
        } else if (menu.chemicalPaused() > 0 && menu.actionStatus() == FactoryControllerBlockEntity.STATUS_IDLE) {
            centeredTask(graphics, Component.translatable("gui.ae2mm.factory.waiting_chemical"), MUTED);
        }
    }

    private void centeredTask(GuiGraphics graphics, Component component, int color) {
        String text = font.plainSubstrByWidth(component.getString(), 155);
        graphics.drawString(font, text, 88 - font.width(text) / 2, 88, color, false);
    }

    private Component statusText() {
        return switch (menu.actionStatus()) {
            case FactoryControllerBlockEntity.STATUS_MATERIALS ->
                    Component.translatable("gui.ae2mm.factory.not_enough",
                            Math.max(1, menu.actionAmount()));
            case FactoryControllerBlockEntity.STATUS_CONFLICT ->
                    Component.translatable("gui.ae2mm.factory.conflict",
                            Math.max(1, menu.actionAmount()));
            case FactoryControllerBlockEntity.STATUS_PLACED ->
                    Component.translatable("gui.ae2mm.factory.place_done");
            case FactoryControllerBlockEntity.STATUS_DISMANTLED ->
                    Component.translatable("gui.ae2mm.factory.dismantle_done",
                            Math.max(0, menu.actionAmount()));
            case FactoryControllerBlockEntity.STATUS_ALREADY_FORMED ->
                    Component.translatable("gui.ae2mm.factory.already_formed");
            case FactoryControllerBlockEntity.STATUS_RETURN_FULL ->
                    Component.translatable("gui.ae2mm.factory.return_full");
            case FactoryControllerBlockEntity.STATUS_NOT_FORMED ->
                    Component.translatable("gui.ae2mm.factory.dismantle_unformed");
            case FactoryControllerBlockEntity.STATUS_DISMANTLE_PROGRESS ->
                    Component.translatable("gui.ae2mm.factory.dismantle_progress",
                            menu.dismantleClicks());
            case FactoryControllerBlockEntity.STATUS_PLACEMENT_FAILED ->
                    Component.translatable("gui.ae2mm.factory.place_failed");
            default -> Component.empty();
        };
    }

    private int statusColor() {
        return switch (menu.actionStatus()) {
            case FactoryControllerBlockEntity.STATUS_PLACED,
                    FactoryControllerBlockEntity.STATUS_DISMANTLED -> GOOD;
            case FactoryControllerBlockEntity.STATUS_MATERIALS,
                    FactoryControllerBlockEntity.STATUS_CONFLICT,
                    FactoryControllerBlockEntity.STATUS_RETURN_FULL,
                    FactoryControllerBlockEntity.STATUS_PLACEMENT_FAILED -> BAD;
            default -> TEXT;
        };
    }

    private void centered(GuiGraphics graphics, Component text, int centerX, int y, int color) {
        graphics.drawString(font, text, centerX - font.width(text) / 2, y, color, false);
    }

    private final List<appeng.client.gui.widgets.AE2Button> actionButtons = new ArrayList<>();
    private final List<appeng.client.gui.widgets.AE2Button> upgradeButtons = new ArrayList<>();
    @Override protected void init() {
        super.init(); actionButtons.clear(); upgradeButtons.clear(); orderTooltipState = -1;
        String[] labels = {"project", "place", "dismantle"};
        for (int i = 0; i < labels.length; i++) {
            final int action = 201 + i;
            var button = new appeng.client.gui.widgets.AE2Button(leftPos + BUTTON_X[i], topPos + BUTTON_Y,
                    BUTTON_WIDTH, BUTTON_HEIGHT, Component.translatable("gui.ae2mm.factory." + labels[i]),
                    b -> { if (menu.getCarried().isEmpty() && minecraft != null && minecraft.gameMode != null)
                        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action); });
            actionButtons.add(addRenderableWidget(button));
        }
        String[] upgradeLabels = {"install", "bookmark", "order"};
        for (int i = 0; i < upgradeLabels.length; i++) {
            int index = i;
            String key = "gui.ae2mm.factory.upgrades." + upgradeLabels[i];
            var button = new appeng.client.gui.widgets.AE2Button(leftPos + BUTTON_X[i], topPos + UPGRADE_BUTTON_Y,
                    BUTTON_WIDTH, BUTTON_HEIGHT, Component.translatable(key), b -> {
                if (index == 1) ResearchJeiBridge.bookmark(FactoryUpgrades.materialIcons(menu.selectedUpgrades()));
                else sendUpgradeButton(index == 0 ? FactoryControllerMenu.INSTALL_UPGRADES : FactoryControllerMenu.ORDER_UPGRADES);
            });
            button.setTooltip(Tooltip.create(Component.translatable(key + "_hint")));
            upgradeButtons.add(addRenderableWidget(button));
        }
        updateButtons();
    }

    private void sendUpgradeButton(int action) {
        if (menu.getCarried().isEmpty() && minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private static ItemStack upgradeIcon(Upgrade upgrade) {
        return BuiltInRegistries.ITEM.getOptional(upgrade.machine).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    private int upgradeCell(double x, double y) {
        double dx = x - leftPos - GRID_X, dy = y - topPos - GRID_Y;
        return dx >= 0 && dx < Upgrade.values().length * 18 && dy >= 0 && dy < 18 ? (int)dx / 18 : -1;
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (menu.upgradePage()) {
            int cell = upgradeCell(mouseX, mouseY);
            if (cell >= 0) {
                if (button == 0 && (FactoryUpgrades.availableMask() & Upgrade.values()[cell].bit()) != 0)
                    sendUpgradeButton(FactoryControllerMenu.SELECT_UPGRADE + cell);
                heldUpgradeClick = button;
                return true;
            }
            if (button == 1 && menu.upgradeOrderBusy() && isHovering(BUTTON_X[2], UPGRADE_BUTTON_Y,
                    BUTTON_WIDTH, BUTTON_HEIGHT, mouseX, mouseY)) {
                sendUpgradeButton(FactoryControllerMenu.CANCEL_UPGRADE_ORDER);
                heldUpgradeClick = button;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == heldUpgradeClick) {
            heldUpgradeClick = -1;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        if (mouseX >= left + imageWidth && mouseX < left + imageWidth + FactoryControllerMenu.UPGRADE_PANEL_WIDTH
                && mouseY >= top && mouseY < top + MultiplicationScreen.panelHeight(menu, FactoryControllerMenu.UPGRADE_PANEL_HEIGHT)) {
            return false;
        }
        return super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (MultiplicationScreen.tooltip(graphics, font, hoveredSlot, menu.getCarried(), mouseX, mouseY, this::getTooltipFromContainerItem)) return;
        if (menu.upgradePage() && menu.getCarried().isEmpty()) {
            int cell = upgradeCell(mouseX, mouseY);
            if (cell >= 0) {
                var stack = upgradeIcon(Upgrade.values()[cell]);
                if (!stack.isEmpty()) graphics.renderTooltip(font, stack, mouseX, mouseY);
                return;
            }
        }
        if (!menu.upgradePage() && isHovering(8, 61, 160, 34, mouseX, mouseY)) {
            List<Component> taskLines = new ArrayList<>();
            taskLines.add(Component.translatable("gui.ae2mm.factory.task_counts",
                    menu.activeTasks(), menu.queuedTasks()));
            for (var stack : menu.taskDisplay()) taskLines.add(Component.literal(
                    stack.what().getDisplayName().getString() + " ×" + stack.amount()));
            if (menu.illegalPatterns() > 0) taskLines.add(Component.translatable(
                    "gui.ae2mm.factory.illegal_pattern", menu.illegalPatterns()).withStyle(ChatFormatting.RED));
            graphics.renderComponentTooltip(font, taskLines, mouseX, mouseY);
            return;
        }
        if (hoveredSlot != null && hoveredSlot.index >= 0
                && hoveredSlot.index < FactoryControllerBlockEntity.UPGRADE_COUNT) {
            List<Component> lines = new ArrayList<>();
            if (hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
                lines.addAll(getTooltipFromContainerItem(hoveredSlot.getItem()));
                lines.add(Component.empty());
            }
            lines.add(Component.translatable("gui.ae2mm.factory.available_upgrades"));
            lines.add(Component.translatable("gui.ae2mm.factory.merged_upgrades")
                    .withStyle(ChatFormatting.GRAY));
            for (FactoryUpgradeCards.Kind kind : FactoryUpgradeCards.Kind.values()) {
                String requiredMod = switch (kind) {
                    case AE_SPEED -> "ae2";
                    case OVERLOAD -> "ae2cs";
                    case MEKANISM_SPEED -> "mekanism";
                    case MEKANISM_STACK -> "mekanism_extras";
                };
                if (!ModList.get().isLoaded(requiredMod)) continue;
                lines.add(Component.translatable("gui.ae2mm.factory.upgrade_limit",
                        kind.label(), menu.combinedCount(kind), kind.limit()).withStyle(ChatFormatting.GRAY));
            }
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }
        super.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        updateButtons();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    private void updateButtons() {
        boolean page = menu.upgradePage(), empty = menu.getCarried().isEmpty();
        actionButtons.forEach(button -> { button.visible = !page; button.active = !page && empty; });
        upgradeButtons.forEach(button -> button.visible = page);
        upgradeButtons.get(0).active = page && empty && menu.canInstallUpgrades();
        upgradeButtons.get(1).active = page && empty && menu.selectedUpgrades() != 0 && ResearchJeiBridge.available();
        upgradeButtons.get(2).active = page && empty && menu.canOrderUpgrades();
        int status = menu.upgradeOrderBusy() ? 1 : menu.upgradeOrderFailed() ? 2 : 0;
        if (orderTooltipState != status) {
            orderTooltipState = status;
            var hint = Component.translatable("gui.ae2mm.factory.upgrades.order_hint");
            if (status != 0) hint.append("\n").append(Component.translatable(status == 1
                    ? "gui.ae2mm.factory.upgrades.cancel_hint" : "gui.ae2mm.factory.upgrades.order_failed"));
            upgradeButtons.get(2).setTooltip(Tooltip.create(hint));
        }
    }
}
