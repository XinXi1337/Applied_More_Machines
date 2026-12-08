package com.appliedmoremachines.client;

import appeng.client.gui.Icon;
import appeng.client.gui.widgets.AE2Button;
import appeng.core.localization.ButtonToolTips;
import appeng.items.tools.GuideItem;
import com.appliedmoremachines.EnergyHubMenu;
import com.appliedmoremachines.FactoryControllerMenu;
import com.appliedmoremachines.MysticProjectionMenu;
import com.appliedmoremachines.power.EnergyHubGenerators;
import guideme.GuidesCommon;
import guideme.PageAnchor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;

public final class EnergyHubScreen extends AbstractContainerScreen<EnergyHubMenu> {
    private static final ResourceLocation CONTROLLER = ResourceLocation.parse("ae2mm:textures/gui/ae_factory_controller_gui.png");
    private static final ResourceLocation UPGRADE = ResourceLocation.parse("ae2mm:textures/gui/ae_occ_gui.png");
    private static final PageAnchor GUIDE = PageAnchor.page(ResourceLocation.parse("ae2mm:ae_energy_hub.md"));
    private final AE2Button[] actions = new AE2Button[3];
    private AltarIconButton guide;
    private static final int BAR_Y = 76, BAR_WIDTH = 150;
    private final EnergyHubItemGhosts generatorGhosts = new EnergyHubItemGhosts();
    private AE2Button generatorOrder;
    private int heldGenerator = -1, scroll;
    private int lastGenerator = -1;
    private List<Component> lastMessages = List.of();

    public EnergyHubScreen(EnergyHubMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = FactoryControllerMenu.IMAGE_WIDTH;
        imageHeight = menu.upgrade() ? MysticProjectionMenu.RIGHT_HEIGHT : FactoryControllerMenu.IMAGE_HEIGHT;
    }

    @Override protected void init() {
        super.init();
        if (menu.upgrade()) {
            var labels = List.of(Component.translatable("gui.ae2mm.energy_hub.cards.view"),
                    Component.translatable("gui.ae2mm.energy_hub.cards.order"), generatorText("passive"),
                    Component.translatable("gui.ae2mm.energy_hub.card_slot"));
            int[] codes = {EnergyHubMenu.VIEW, EnergyHubMenu.ORDER, EnergyHubMenu.PASSIVE, EnergyHubMenu.CARDS};
            int width = labels.stream().mapToInt(label -> font.width(label) + 8).max().orElse(32);
            width = Math.min(37, width);
            int left = leftPos + (imageWidth - 4 * width - 12) / 2;
            for (int i = 0; i < labels.size(); i++) {
                int action = codes[i];
                var b = addRenderableWidget(new AE2Button(left + i * (width + 4), topPos + 130, width, 14,
                        labels.get(i), button -> send(action)));
                if (i == 0) b.setTooltip(Tooltip.create(generatorText("view_tip")));
                if (i == 1) {
                    generatorOrder = b;
                    b.setTooltip(Tooltip.create(generatorText("order_tip")));
                }
                if (i == 2) b.setTooltip(Tooltip.create(generatorText("passive_tip")));
                if (i == 3) b.setTooltip(Tooltip.create(Component.translatable("gui.ae2mm.energy_hub.card_slot_tip")));
            }
            return;
        }
        String[] names = {"project", "place", "dismantle"};
        for (int i = 0; i < names.length; i++) {
            int action = i;
            actions[i] = addRenderableWidget(new AE2Button(leftPos + FactoryControllerScreen.structureButtonX(i),
                    topPos + FactoryControllerScreen.structureButtonY(), FactoryControllerScreen.structureButtonWidth(),
                    FactoryControllerScreen.structureButtonHeight(), Component.translatable("gui.ae2mm.factory." + names[i]), button -> {
                        if (minecraft.gameMode != null && menu.getCarried().isEmpty())
                            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
                    }));
        }
        guide = addRenderableWidget(new AltarIconButton(leftPos - 20, topPos + 4, () -> ButtonToolTips.OpenGuide.text(), button -> {
            if (minecraft.player != null) GuidesCommon.openGuide(minecraft.player, GuideItem.GUIDE_ID, GUIDE);
        }, () -> false, () -> Icon.HELP, null));
        updateButtons();
    }

    private void updateButtons() {
        if (menu.upgrade()) {
            generatorOrder.active = menu.mode() == EnergyHubMenu.CATALOG && menu.getCarried().isEmpty();
            return;
        }
        boolean empty = menu.getCarried().isEmpty();
        actions[0].active = empty;
        actions[1].active = empty && !menu.formed();
        actions[2].active = empty && menu.formed();
        actions[0].setMessage(Component.translatable(menu.projecting() ? "gui.ae2mm.mystic_projection.hide" : "gui.ae2mm.factory.project"));
    }

    @Override protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        if (menu.upgrade()) {
            graphics.blit(UPGRADE, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
            drawGeneratorSlots(graphics);
        } else {
            int base = FactoryControllerMenu.BASE_HEIGHT;
            graphics.blit(CONTROLLER, leftPos, topPos, 0, 0, imageWidth, base, 256, 256);
            InfusionPedestaScreen.drawHorizontalEnergyBar(graphics, leftPos + barX(), topPos + BAR_Y, BAR_WIDTH, ratio());
            panel(graphics, leftPos - 24, topPos, 24, 24);
            panel(graphics, leftPos, topPos + base, imageWidth, imageHeight - base);
            for (var slot : menu.slots) Icon.SLOT_BACKGROUND.getBlitter().dest(leftPos + slot.x - 1, topPos + slot.y - 1).blit(graphics);
        }
    }

    private static net.minecraft.network.chat.MutableComponent generatorText(String key, Object... args) {
        return Component.translatable("gui.ae2mm.energy_hub.gen." + key, args);
    }

    private void send(int action) {
        if (minecraft.gameMode != null && menu.getCarried().isEmpty())
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private EnergyHubGenerators.Model model(int i) {
        var family = EnergyHubGenerators.ALL.get(i);
        var actual = family.match(menu.generatorStack(i));
        var available = family.available();
        return actual != null ? actual : available.isEmpty() ? null : available.getLast();
    }

    private void drawGeneratorSlots(GuiGraphics graphics) {
        for (var family : EnergyHubGenerators.ALL) {
            int i = family.ordinal();
            var slot = menu.generatorSlot(i);
            var model = model(i);
            if (model == null) continue;
            int x = leftPos + slot.x, y = topPos + slot.y;
            int status = menu.fuelStatus(i);
            if (status == 1 || status == 2 || menu.selected(i)) {
                int color = status == 1 ? 0xff55956d : status == 2 ? 0xffaa565a : 0xff527bb1;
                graphics.fill(x - 1, y - 1, x + 17, y + 17, color);
            }
            boolean assembly = family.assembled() && menu.assemblyInstalled(i);
            if (menu.mode() == EnergyHubMenu.NORMAL && !assembly) continue;
            var stored = menu.generatorStack(i);
            boolean installed = assembly || !family.assembled() && family.match(stored) != null;
            var stack = installed && !assembly ? stored : new ItemStack(model.item());
            boolean bright = menu.mode() == EnergyHubMenu.FEEDING ? model.usesFuel() : installed;
            if (bright) {
                graphics.renderItem(stack, x, y);
                if (installed) graphics.renderItemDecorations(font, stack, x, y);
            } else generatorGhosts.draw(minecraft, graphics, stack, x, y);
        }
    }

    private static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, 0xff413f54);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xfff2f2f2);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, 0xffcbccd4);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (menu.upgrade()) {
            var messages = menu.messages();
            if (!messages.equals(lastMessages) || menu.latest() != lastGenerator) {
                scroll = 0;
                lastMessages = messages;
                lastGenerator = menu.latest();
            }
            if (menu.mode() == EnergyHubMenu.FEEDING && menu.latest() >= 0) {
                renderFuelDetails(graphics, messages);
                return;
            }
            if (!messages.isEmpty()) {
                var lines = new ArrayList<net.minecraft.util.FormattedCharSequence>();
                for (var message : messages) lines.addAll(font.split(message, 154));
                scroll = Math.clamp(scroll, 0, Math.max(0, lines.size() - 4));
                for (int i = scroll; i < Math.min(lines.size(), scroll + 4); i++)
                    graphics.drawString(font, lines.get(i), 10, 92 + (i - scroll) * 9, 0xff343344, false);
            } else if (menu.latest() >= 0) {
                var model = model(menu.latest());
                if (model == null) return;
                var family = EnergyHubGenerators.ALL.get(menu.latest());
                int titleWidth = 154;
                if (menu.mode() == EnergyHubMenu.CATALOG) {
                    var limit = generatorText("max_machines", menu.machineLimit(menu.latest()));
                    int width = font.width(limit);
                    graphics.drawString(font, limit, imageWidth - 8 - width, family.assembled() ? 119 : 92, 0xff343344, false);
                    if (!family.assembled()) titleWidth = Math.max(0, imageWidth - 24 - width);
                }
                var title = generatorName(family, model);
                var text = Component.literal(font.plainSubstrByWidth(title.getString(), titleWidth));
                if (family.assembled()) text.withStyle(net.minecraft.ChatFormatting.BOLD);
                graphics.drawString(font, text, 10, 92, 0xff343344, false);
                if (EnergyHubGenerators.ALL.get(menu.latest()).dyson()) {
                    var progress = menu.dysonMaximum() > 0 ? 100.0 * menu.dysonSails() / menu.dysonMaximum() : 0;
                    graphics.drawString(font, generatorText("dyson_progress", String.format(java.util.Locale.ROOT, "%.3f%%", progress)),
                            10, 103, 0xff343344, false);
                    graphics.drawString(font, generatorText("dyson_rate", compact(menu.dysonRate())), 10, 114, 0xff343344, false);
                    return;
                }
                int y = 104;
                if (model.usesFuel()) {
                    String rate = compact(model.active());
                    if (family.assembled()) rate = rate.replace('M', 'm').replace('T', 't');
                    graphics.drawString(font, generatorText("active_rate", rate), 10, y, 0xff343344, false);
                    y += 11;
                }
                if (model.passive() > 0)
                    graphics.drawString(font, generatorText("passive_rate", compact(model.passive())), 10, y, 0xff343344, false);
            }
            return;
        }
        var status = Component.translatable("gui.ae2mm.factory.structure_short", Component.translatable(menu.formed()
                ? "gui.ae2mm.factory.formed" : "gui.ae2mm.factory.unformed"));
        graphics.drawString(font, status, 44 - font.width(status) / 2, 10, menu.formed() ? 0xff28693b : 0xffa12828, false);
        String[] stats = {"efficiency", "generation_multiplier", "storage_multiplier"};
        for (int i = 0; i < stats.length; i++) {
            int value = menu.stat(i);
            graphics.drawString(font, Component.translatable("gui.ae2mm.energy_hub." + stats[i],
                    value / 10 + "." + value % 10), 94, 11 + i * 13, 0xff343344, false);
        }
        String stored = AdaptiveCompactFactoryScreen.formatTeslaCount(menu.stored()) + " / "
                + AdaptiveCompactFactoryScreen.formatTeslaCount(menu.capacity()) + " FE";
        graphics.drawString(font, stored, (imageWidth - font.width(stored)) / 2, 84, 0xff343344, false);
        if (menu.dismantleClicks() > 0) graphics.drawString(font, menu.dismantleClicks() + "/8", 126, 87, 0xffa12828, false);
    }

    static String compact(long amount) {
        String[] units = {"", "k", "M", "G", "T", "P", "E"};
        var value = java.math.BigDecimal.valueOf(amount);
        int unit = 0;
        var thousand = java.math.BigDecimal.valueOf(1000);
        while (unit < units.length - 1 && value.compareTo(thousand) >= 0) { value = value.movePointLeft(3); unit++; }
        var rounded = value.setScale(2, java.math.RoundingMode.HALF_UP);
        if (unit < units.length - 1 && rounded.compareTo(thousand) >= 0) { rounded = rounded.movePointLeft(3); unit++; }
        return rounded.stripTrailingZeros().toPlainString() + (unit == 0 ? " " : " " + units[unit]);
    }

    private void renderFuelDetails(GuiGraphics graphics, List<Component> messages) {
        int index = menu.latest();
        var model = model(index);
        if (model == null) return;
        var family = EnergyHubGenerators.ALL.get(index);
        int installed = family.fuelCopies(menu.generatorStack(index).getCount(), menu.machineLimit(index));
        boolean preview = installed == 0 || family.assembled() && !menu.assemblyInstalled(index);
        int launches = family.dyson() ? menu.dysonLaunchBatches() : 0;
        String labelKey = family.dyson() ? launches > 0 ? "fuel_last_round" : "fuel_batch" : preview ? "fuel_preview" : "fuel_round";
        var fuelLines = new ArrayList<net.minecraft.util.FormattedCharSequence>();
        for (var fuel : model.fuels()) {
            var key = fuel.key();
            var name = key == null ? Component.translatable("gui.ae2mm.energy_hub.gen.fuel." + fuel.name().toLowerCase(java.util.Locale.ROOT))
                    : key.getDisplayName();
            long amount = fuel.amountFor(launches > 0 ? launches : preview ? 1 : installed);
            String quantity = fuel.measuredInBuckets() ? (amount / 1000) + " B" : Long.toString(amount);
            var label = generatorText(labelKey, name, quantity);
            fuelLines.addAll(font.split(label, 154));
        }
        var detail = new ArrayList<>(messages);
        if (family.dyson()) {
            var progress = menu.dysonMaximum() > 0 ? 100.0 * menu.dysonSails() / menu.dysonMaximum() : 0;
            detail.add(generatorText("dyson_progress", String.format(java.util.Locale.ROOT, "%.3f%%", progress)));
            detail.add(generatorText("dyson_rate", compact(menu.dysonRate())));
        } else {
            detail.add(generatorText("active_rate", compact(model.active())));
            if (model.passive() > 0) detail.add(generatorText("passive_rate", compact(model.passive())));
        }
        var lines = new ArrayList<net.minecraft.util.FormattedCharSequence>();
        for (var line : detail) lines.addAll(font.split(line, 154));
        // Keep short fuel costs visible while scrolling feedback. Long translations share the scroll area.
        if (fuelLines.size() >= 4) {
            lines.addAll(0, fuelLines);
            fuelLines.clear();
        }
        for (int i = 0; i < fuelLines.size(); i++)
            graphics.drawString(font, fuelLines.get(i), 10, 90 + i * 9, 0xff343344, false);
        int visible = 4 - fuelLines.size();
        scroll = Math.clamp(scroll, 0, Math.max(0, lines.size() - visible));
        for (int i = scroll; i < Math.min(scroll + visible, lines.size()); i++)
            graphics.drawString(font, lines.get(i), 10, 90 + (fuelLines.size() + i - scroll) * 9, 0xff343344, false);
    }

    private int generatorAt(double mouseX, double mouseY) {
        for (var family : EnergyHubGenerators.ALL) {
            var slot = menu.generatorSlot(family.ordinal());
            double x = mouseX - leftPos - slot.x + 1, y = mouseY - topPos - slot.y + 1;
            if (x >= 0 && x < 18 && y >= 0 && y < 18) return family.ordinal();
        }
        return -1;
    }

    private static Component generatorName(EnergyHubGenerators family, EnergyHubGenerators.Model model) {
        return family.assembled() ? generatorText("assembly." + family.name().toLowerCase(java.util.Locale.ROOT))
                : model.item().getDescription();
    }

    public record GeneratorIngredient(ItemStack stack, int x, int y) {}

    public GeneratorIngredient generatorIngredientAt(double x, double y) {
        if (!menu.upgrade() || menu.mode() != EnergyHubMenu.CATALOG || !menu.getCarried().isEmpty()) return null;
        int index = generatorAt(x, y);
        if (index < 0) return null;
        var model = model(index);
        if (model == null) return null;
        var slot = menu.generatorSlot(index);
        return new GeneratorIngredient(new ItemStack(model.item()), leftPos + slot.x - 1, topPos + slot.y - 1);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (menu.upgrade() && menu.mode() != EnergyHubMenu.NORMAL && (button == 0 || button == 1)) {
            int index = generatorAt(x, y);
            if (index >= 0) {
                var model = model(index);
                if (model != null && (menu.mode() != EnergyHubMenu.FEEDING || button == 0 && model.usesFuel()))
                    send(EnergyHubMenu.generatorAction(index, button == 1));
                heldGenerator = button;
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double h, double v) {
        if (menu.upgrade() && (!menu.messages().isEmpty() || menu.mode() == EnergyHubMenu.FEEDING && menu.latest() >= 0)
                && isHovering(7, 87, 162, 42, x, y)) {
            if (v != 0) scroll = Math.max(0, scroll + (v < 0 ? 1 : -1));
            return true;
        }
        return super.mouseScrolled(x, y, h, v);
    }

    private double ratio() { return menu.capacity() == 0 ? 0 : (double)menu.stored() / menu.capacity(); }
    private int barX() { return (imageWidth - BAR_WIDTH) / 2; }

    @Override public void render(GuiGraphics graphics, int x, int y, float partial) {
        updateButtons();
        super.render(graphics, x, y, partial);
        renderTooltip(graphics, x, y);
        if (menu.upgrade() && menu.getCarried().isEmpty()) {
            int index = generatorAt(x, y);
            var model = index < 0 ? null : model(index);
            if (model != null) {
                var family = EnergyHubGenerators.ALL.get(index);
                if (family.assembled() && menu.mode() == EnergyHubMenu.CATALOG) {
                    var lines = new ArrayList<Component>();
                    lines.add(generatorName(family, model));
                    lines.add(generatorText("assembly_materials"));
                    for (var part : family.parts()) lines.add(Component.literal(part.amount() + " × ").append(part.item().getDescription()));
                    graphics.renderComponentTooltip(font, lines, x, y);
                } else if (menu.mode() != EnergyHubMenu.NORMAL || family.assembled() && menu.assemblyInstalled(index))
                    graphics.renderTooltip(font, generatorName(family, model), x, y);
            }
        }
        if (!menu.upgrade() && menu.getCarried().isEmpty() && isHovering(barX(), BAR_Y, BAR_WIDTH, InfusionPedestaScreen.ENERGY_BAR_THICKNESS, x, y))
            graphics.renderTooltip(font, Component.literal(String.format(java.util.Locale.ROOT, "%.1f%%", ratio() * 100)), x, y);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (heldGenerator == button) { heldGenerator = -1; setDragging(false); return true; }
        if (guide != null && guide.releasePress()) { setDragging(false); return true; }
        return super.mouseReleased(x, y, button);
    }

    @Override public void removed() {
        generatorGhosts.close(minecraft);
        super.removed();
    }

    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        if (guide != null && x >= left - 24 && x < left && y >= top && y < top + 24) return false;
        return super.hasClickedOutside(x, y, left, top, button);
    }
}
