package com.appliedmoremachines.client;

import appeng.client.gui.Icon;
import appeng.client.gui.widgets.AE2Button;
import appeng.core.localization.ButtonToolTips;
import appeng.items.tools.GuideItem;
import com.appliedmoremachines.*;
import com.appliedmoremachines.protection.ProtectionNumbers;
import com.mojang.blaze3d.systems.RenderSystem;
import guideme.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class AEContainerProtectionScreen extends AbstractContainerScreen<AEContainerProtectionMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, "textures/gui/ae_container_protection_gui.png");
    private static final ResourceLocation GUIDE = ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, "ae_container_protection.md");
    private CenteredBox number;
    private AE2Button apply, protection, collect;
    private AltarIconButton guide;
    private final List<Button> buttons = new ArrayList<>();
    private boolean pressing, initializedValue;
    private long lastThreshold;
    public AEContainerProtectionScreen(AEContainerProtectionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title); imageWidth = 176; imageHeight = 184;
    }
    private Component text(String key) { return Component.translatable("gui.ae2mm.container_protection." + key); }
    @Override protected void init() {
        String draft = number == null ? Long.toString(menu.threshold()) : number.getValue();
        super.init(); buttons.clear();
        number = new CenteredBox(leftPos + 53, topPos + 41, 70, 16);
        number.setBordered(false); number.setMaxLength(20); number.setTextColor(0xff353342);
        number.setTextColorUneditable(0xff6a6875); number.setTextShadow(false);
        number.setFilter(value -> value.matches("[0-9]{0,19}[kKmMgGtTeE]?")); number.setValue(draft); addRenderableWidget(number);
        apply = addRenderableWidget(new AE2Button(leftPos + 8, topPos + 76, 32, 18, text("apply"), button -> apply()));
        protection = addRenderableWidget(new Toggle(leftPos + 61, topPos + 76, 34, text("protect"), AEContainerProtectionMenu.PROTECTION));
        collect = addRenderableWidget(new Toggle(leftPos + 101, topPos + 76, 24, Component.literal("AE"), AEContainerProtectionMenu.COLLECT));
        guide = addRenderableWidget(new AltarIconButton(leftPos - 20, topPos + 4, () -> ButtonToolTips.OpenGuide.text(), button -> {
            if (minecraft.player != null) GuidesCommon.openGuide(minecraft.player, GuideItem.GUIDE_ID, PageAnchor.page(GUIDE));
        }, () -> false, () -> Icon.HELP, null));
        buttons.addAll(List.of(apply, protection, collect, guide)); updateState();
    }
    private void send(int action) { if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action); }
    private void apply() {
        var parsed = ProtectionNumbers.parse(number.getValue());
        if (!menu.canEdit() || parsed.isEmpty()) return;
        send(AEContainerProtectionMenu.BEGIN);
        for (char c : number.getValue().toLowerCase(Locale.ROOT).toCharArray())
            send(c >= '0' && c <= '9' ? AEContainerProtectionMenu.DIGIT + c - '0'
                    : AEContainerProtectionMenu.SUFFIX + "kmgte".indexOf(c));
        send(AEContainerProtectionMenu.APPLY);
    }
    private void updateState() {
        if (menu.receivedData() && (!initializedValue || menu.threshold() != lastThreshold)) {
            number.setValue(Long.toString(menu.threshold())); lastThreshold = menu.threshold(); initializedValue = true;
        }
        number.setEditable(menu.canEdit()); apply.active = menu.canEdit() && ProtectionNumbers.parse(number.getValue()).isPresent();
        protection.active = collect.active = menu.canEdit();
    }
    @Override protected void containerTick() { super.containerTick(); updateState(); }
    @Override protected void renderBg(GuiGraphics g, float tick, int mx, int my) {
        g.blit(TEXTURE, leftPos, topPos, 0, 0, 176, 184, 256, 256);
        g.fill(leftPos-24, topPos, leftPos, topPos+24, 0xff413f54);
        g.fill(leftPos-23, topPos+1, leftPos-1, topPos+23, 0xfff2f2f2);
        g.fill(leftPos-22, topPos+2, leftPos-2, topPos+22, 0xffcbccd4);
    }
    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {}
    @Override public void render(GuiGraphics g, int mx, int my, float tick) {
        updateState(); super.render(g, mx, my, tick); renderTooltip(g, mx, my);
    }
    @Override public boolean mouseClicked(double x, double y, int button) {
        for (var control : buttons) if (control.mouseClicked(x, y, button)) { pressing = true; return true; }
        return super.mouseClicked(x, y, button);
    }
    @Override public boolean mouseReleased(double x, double y, int button) {
        boolean consumed = pressing; pressing = false; consumed |= guide.releasePress();
        if (consumed) { setDragging(false); return true; } return super.mouseReleased(x, y, button);
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (key != 256 && number.isFocused() && number.keyPressed(key, scan, modifiers)) return true;
        if (number.isFocused() && key != 256 && minecraft.options.keyInventory.matches(key, scan)) return true;
        return super.keyPressed(key, scan, modifiers);
    }
    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        if (x >= left-24 && x < left && y >= top && y < top+24) return false;
        return super.hasClickedOutside(x, y, left, top, button);
    }
    private final class Toggle extends AE2Button {
        final int action;
        Toggle(int x, int y, int width, Component label, int action) { super(x, y, width, 18, label, button -> send(action)); this.action = action; }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float tick) {
            if (!(action == AEContainerProtectionMenu.PROTECTION ? menu.protection() : menu.collect()) || !active) {
                super.renderWidget(g, mx, my, tick); return;
            }
            RenderSystem.enableBlend(); RenderSystem.enableDepthTest();
            g.blitSprite(SPRITES.get(true, true), getX(), getY(), getWidth(), getHeight());
            renderButtonText(g, font, 2, 0xff517497, 0);
        }
    }
    private final class CenteredBox extends EditBox {
        CenteredBox(int x, int y, int width, int height) { super(AEContainerProtectionScreen.this.font, x, y, width, height, text("threshold")); }
        private int offset() { return Math.max(0, (getWidth() - font.width(getValue())) / 2); }
        @Override public void renderWidget(GuiGraphics g, int mx, int my, float tick) {
            int x = getX(), y = getY();
            g.enableScissor(x, y, x+getWidth(), y+getHeight());
            setX(x + offset()); setY(y+3);
            super.renderWidget(g, mx, my, tick); g.disableScissor(); setX(x); setY(y);
        }
        @Override public void onClick(double x, double y) { super.onClick(x-offset(), y); }
    }
}
