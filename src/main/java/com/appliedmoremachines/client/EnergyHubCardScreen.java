package com.appliedmoremachines.client;

import appeng.client.gui.widgets.AE2Button;
import com.appliedmoremachines.EnergyHubCardMenu;
import com.appliedmoremachines.power.EnergyHubUpgrades;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class EnergyHubCardScreen extends AbstractContainerScreen<EnergyHubCardMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/gui/ae_energy_update_gui.png");
    private static final int START = 7, STEP = 18, TEXT = 0xff343344;
    private final EnergyHubItemGhosts ghosts = new EnergyHubItemGhosts();
    private List<EnergyHubUpgrades> visible() { return menu.visibleFamilies(); }
    private AE2Button order;
    private int held = -1, scroll;
    private List<Component> lastFeedback = List.of();

    public EnergyHubCardScreen(EnergyHubCardMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 184;
    }

    private static Component text(String key) { return Component.translatable("gui.ae2mm.energy_hub.cards." + key); }

    private void send(int action) {
        if (minecraft.gameMode != null && menu.getCarried().isEmpty()) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    @Override protected void init() {
        super.init();
        var view = addRenderableWidget(new AE2Button(leftPos + 52, topPos + 82, 34, 15, text("view"), b -> send(EnergyHubCardMenu.VIEW)));
        view.setTooltip(Tooltip.create(text("view_tooltip")));
        order = addRenderableWidget(new AE2Button(leftPos + 90, topPos + 82, 34, 15, text("order"), b -> send(EnergyHubCardMenu.ORDER)));
        order.setTooltip(Tooltip.create(text("order_tooltip")));
        var back = addRenderableWidget(new AE2Button(leftPos + 146, topPos + 82, 22, 15, Component.literal("<"), b -> send(EnergyHubCardMenu.BACK)));
        back.setTooltip(Tooltip.create(text("back")));
    }

    @Override protected void renderBg(GuiGraphics graphics, float partial, int x, int y) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        var visible = visible();
        for (int i = 0; i < visible.size(); i++) {
            var family = visible.get(i);
            var stack = menu.displayedCard(family);
            if (stack.isEmpty()) continue;
            int px = leftPos + START + i % 9 * STEP, py = topPos + START + i / 9 * STEP;
            if (menu.viewing() && menu.selected(family)) {
                graphics.fill(px, py, px + 18, py + 18, 0xff3969a8);
                graphics.fill(px + 1, py + 1, px + 17, py + 17, 0xff86afe8);
            }
            if (menu.installed(family) > 0) {
                graphics.renderItem(stack, px + 1, py + 1);
                graphics.renderItemDecorations(font, stack, px + 1, py + 1);
            } else ghosts.draw(minecraft, graphics, stack, px + 1, py + 1);
        }
    }

    @Override public void removed() {
        ghosts.close(minecraft);
        super.removed();
    }

    private EnergyHubUpgrades latest() {
        var family = menu.latest() < 0 ? null : EnergyHubUpgrades.ALL.get(menu.latest());
        return family != null && visible().contains(family) ? family : null;
    }

    private List<FormattedCharSequence> feedbackLines() {
        var lines = new ArrayList<FormattedCharSequence>();
        for (var row : menu.feedback()) lines.addAll(font.split(row, 158));
        return lines;
    }

    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {
        if (!menu.viewing()) return;
        var feedback = menu.feedback();
        if (!lastFeedback.equals(feedback)) { scroll = 0; lastFeedback = feedback; }
        if (!feedback.isEmpty()) {
            var lines = feedbackLines();
            scroll = Math.clamp(scroll, 0, Math.max(0, lines.size() - 4));
            for (int i = scroll; i < Math.min(lines.size(), scroll + 4); i++)
                graphics.drawString(font, lines.get(i), 8, 44 + 9 * (i - scroll), TEXT, false);
            return;
        }
        var hint = text("hint");
        graphics.drawString(font, hint, (176 - font.width(hint)) / 2, 44, TEXT, false);
        var family = latest();
        if (family == null) return;
        int row = 55;
        for (var line : font.split(family.description(), 158)) {
            graphics.drawString(font, line, 8, row, TEXT, false);
            row += 9;
        }
    }

    public int cardIndexAt(double x, double y) {
        int index = cardCellAt(x, y);
        return index < visible().size() ? index : -1;
    }

    private int cardCellAt(double x, double y) {
        int px = (int)Math.floor(x - leftPos) - START, py = (int)Math.floor(y - topPos) - START;
        if (px < 0 || px >= STEP * 9 || py < 0 || py >= STEP * 2) return -1;
        return px / STEP + py / STEP * 9;
    }

    public ItemStack cardIngredientAt(double x, double y) {
        int index = cardIndexAt(x, y);
        return index < 0 || !menu.getCarried().isEmpty() ? ItemStack.EMPTY : menu.displayedCard(visible().get(index)).copyWithCount(1);
    }

    public Rect2i cardIngredientArea(int index) {
        return new Rect2i(leftPos + START + index % 9 * STEP, topPos + START + index / 9 * STEP, STEP, STEP);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (!menu.viewing() && !menu.getCarried().isEmpty() && (button == 0 || button == 1) && cardIndexAt(x, y) >= 0) {
            held = button;
            if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,
                    button == 0 ? EnergyHubCardMenu.PLACE_STACK : EnergyHubCardMenu.PLACE_ONE);
            return true;
        }
        if (menu.getCarried().isEmpty() && (button == 0 || button == 1)) {
            int index = cardIndexAt(x, y);
            if (index >= 0) {
                var family = visible().get(index);
                if (menu.viewing() || menu.installed(family) > 0) {
                    held = button;
                    int action = menu.viewing() ? (button == 0 ? EnergyHubCardMenu.SELECT : EnergyHubCardMenu.INSTALL)
                            : (button == 0 ? EnergyHubCardMenu.TAKE_ALL : EnergyHubCardMenu.TAKE_HALF);
                    send(EnergyHubCardMenu.cardAction(action, family.ordinal()));
                    return true;
                }
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (held == button) { held = -1; setDragging(false); return true; }
        return super.mouseReleased(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double h, double v) {
        if (!menu.feedback().isEmpty() && isHovering(7, 43, 162, 39, x, y)) {
            scroll = Math.clamp(scroll + (v < 0 ? 1 : -1), 0, Math.max(0, feedbackLines().size() - 4));
            return true;
        }
        return super.mouseScrolled(x, y, h, v);
    }

    @Override public void render(GuiGraphics graphics, int x, int y, float partial) {
        order.active = menu.viewing() && menu.getCarried().isEmpty();
        super.render(graphics, x, y, partial);
        renderTooltip(graphics, x, y);
        var stack = cardIngredientAt(x, y);
        if (!stack.isEmpty()) {
            var family = visible().get(cardIndexAt(x, y));
            graphics.renderTooltip(font, stack.getHoverName().copy().append("  " + menu.installed(family) + "/" + family.limit()), x, y);
        }
    }
}
