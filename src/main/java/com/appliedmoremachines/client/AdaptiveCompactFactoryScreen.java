package com.appliedmoremachines.client;

import appeng.client.gui.Icon;
import appeng.client.gui.widgets.AE2Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.world.item.ItemStack;
import appeng.core.localization.ButtonToolTips;
import appeng.items.tools.GuideItem;
import com.appliedmoremachines.*;
import com.mojang.blaze3d.systems.RenderSystem;
import guideme.GuidesCommon;
import guideme.PageAnchor;
import java.util.*;
import java.util.function.*;
import net.minecraft.ChatFormatting;
import net.neoforged.fml.ModList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

public final class AdaptiveCompactFactoryScreen extends AbstractContainerScreen<AdaptiveCompactFactoryMenu> {
    private ResourceLocation texture() { return ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, "textures/gui/ae_adaptive_compact_factory/" + menu.kind().texture + ".png"); }
    private static final ResourceLocation GUIDE = ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID,
            "ae_adaptive_compact_factory.md");
    private static final int PANEL = 0xffcbccd4, BORDER = 0xff413f54, LIGHT = 0xfff2f2f2;
    private static final int MAIN_WIDTH = 176, MAIN_HEIGHT = 184;
    private static final int CONFIG_WIDTH = 156, CONFIG_HEIGHT = 136;
    private final List<AltarIconButton> icons = new ArrayList<>();
    private final List<Button> controls = new ArrayList<>();
    private AltarIconButton configuration;
    private AE2Button decrypt, bookmark;
    private FactoryProgressMask researchProgress;
    private static final ResourceLocation RESEARCH_GHOST = ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, "textures/gui/jei/ae_factory_jei.png");
    public static final int RESEARCH_X=14, RESEARCH_Y=19, RESEARCH_SPACING=18;
    private boolean configurationOpen, controlPress;
    public AdaptiveCompactFactoryScreen(AdaptiveCompactFactoryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title); imageWidth = MAIN_WIDTH; imageHeight = MAIN_HEIGHT;
    }
    public boolean isRecipeAreaAvailable() {
        return !configurationOpen && menu.kind() != com.appliedmoremachines.adaptive.AdaptiveKind.NONE && menu.getCarried().isEmpty();
    }
    public int recipeX() { return menu.kind().progressX; }
    public String nativeMachineId() { return menu.kind().id; }
    private Component text(String suffix) { return Component.translatable("gui.ae2mm.latex." + suffix); }
    @Override protected void init() {
        imageWidth = configurationOpen ? CONFIG_WIDTH : MAIN_WIDTH;
        imageHeight = configurationOpen ? CONFIG_HEIGHT : MAIN_HEIGHT;
        super.init(); icons.clear(); controls.clear(); configuration = null; decrypt = bookmark = null;
        menu.setConfigurationOpen(configurationOpen);
        if (configurationOpen) {
            icon(CONFIG_WIDTH - 24, 6, () -> Component.translatable("gui.ae2mm.return"), b -> changePage(false), () -> false, null, GuiIconSprites.RETURN);
            addSide(InfusionOutputSide.TOP, 70, 30);
            addSide(InfusionOutputSide.LEFT, 34, 62);
            addSide(InfusionOutputSide.FRONT, 70, 62);
            addSide(InfusionOutputSide.RIGHT, 106, 62);
            addSide(InfusionOutputSide.BOTTOM, 70, 94);
            addSide(InfusionOutputSide.BACK, 106, 94);
        } else {
            icon(-20, 4, () -> ButtonToolTips.OpenGuide.text(), b -> {
                if (minecraft.player != null) GuidesCommon.openGuide(minecraft.player, GuideItem.GUIDE_ID, PageAnchor.page(GUIDE));
            }, () -> false, () -> Icon.HELP, null);
            icon(-20, 24, () -> ButtonToolTips.AutoExport.text(), b -> send(0), menu::autoExport,
                    () -> menu.autoExport() ? Icon.AUTO_EXPORT_ON : Icon.AUTO_EXPORT_OFF, null);
            configuration = icon(-20, 44, () -> Component.translatable("gui.ae2mm.output_configuration"), b -> changePage(true), () -> false, null, GuiIconSprites.DIRECTION);
            decrypt = addRenderableWidget(new AE2Button(leftPos+76, topPos+73, 34, 18,
                    Component.translatable("gui.ae2mm.research.decrypt"), b -> send(AdaptiveCompactFactoryMenu.DECRYPT)));
            bookmark = addRenderableWidget(new AE2Button(leftPos+116, topPos+73, 34, 18,
                    Component.translatable("gui.ae2mm.research.bookmark"), b -> {
                        if(menu.researchComplete()&&menu.getCarried().isEmpty())ResearchJeiBridge.bookmark(menu.researchMaterials());
                    }));
            decrypt.setTooltip(Tooltip.create(Component.translatable("gui.ae2mm.research.decrypt_hint")));
            bookmark.setTooltip(Tooltip.create(Component.translatable("gui.ae2mm.research.bookmark_hint")));
            controls.add(decrypt); controls.add(bookmark);

        }
        updateConfiguration();
    }
    private void addSide(InfusionOutputSide side, int x, int y) {
        icon(x, y, () -> sideText(side), b -> send(side.buttonId()),
                () -> menu.isOutputSideEnabled(side), null, null);
    }
    private Component sideText(InfusionOutputSide side) {
        return Component.translatable("gui.ae2mm.output_side." + side.name().toLowerCase(Locale.ROOT));
    }
    private AltarIconButton icon(int x, int y, Supplier<Component> label, Button.OnPress action,
            BooleanSupplier selected, Supplier<Icon> ae, GuiIconSprites sprite) {
        var button = new AltarIconButton(leftPos + x, topPos + y, label, action, selected, ae, sprite);
        icons.add(button); controls.add(button); return addRenderableWidget(button);
    }
    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }
    private void changePage(boolean open) {
        if (open && !menu.autoExport()) return;
        configurationOpen = open; send(open ? AdaptiveCompactFactoryMenu.CONFIG_PAGE : AdaptiveCompactFactoryMenu.MAIN_PAGE);
        setFocused(null); clearWidgets(); init();
    }
    private void updateConfiguration() {
        if (configurationOpen && !menu.autoExport()) changePage(false);
        if (configuration != null) { configuration.visible = menu.autoExport(); configuration.active = menu.autoExport(); }
        if (decrypt != null) {
            decrypt.visible=bookmark.visible=menu.researchMode();
            decrypt.active=menu.canDecrypt()&&menu.getCarried().isEmpty();
            bookmark.active=menu.researchComplete()&&menu.getCarried().isEmpty()&&ResearchJeiBridge.available();
        }
    }
    @Override protected void renderBg(GuiGraphics g, float tick, int mx, int my) {
        if (configurationOpen) {
            panel(g, leftPos, topPos, imageWidth, imageHeight);
            return;
        }
        g.blit(texture(), leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        if(menu.researchMode())drawResearch(g);
        if (menu.kind().fluidCapacity > 0) drawFluid(g, 0, menu.kind().tankX(0), 32, 14, 50);
        if (menu.kind().outputFluid()) drawFluid(g, 1, menu.kind().tankX(1), 32, 14, 50);
        int progress = (int) (24 * menu.progress());
        if (progress > 0) g.blit(texture(), leftPos + menu.kind().progressX, topPos + 48, 184, 8, progress, 18, 256, 256);
        panel(g, leftPos - 24, topPos, 24, menu.autoExport() ? 64 : 44);
        panel(g, leftPos + 176, topPos, 24, MultiplicationScreen.panelHeight(menu, 80));
        for (int i = 0; i < 4; i++) {
            int x = leftPos + 180, y = topPos + 5 + i * 18;
            Icon.SLOT_BACKGROUND.getBlitter().dest(x - 1, y - 1).blit(g);
            if (!menu.getSlot(menu.upgradeStart + i).hasItem())
                Icon.BACKGROUND_UPGRADE.getBlitter().dest(x, y).blit(g);
        }
    }
    @Override protected void renderSlot(GuiGraphics graphics, net.minecraft.world.inventory.Slot slot) {
        if (slot == menu.slots.getFirst() && com.appliedmoremachines.items.FakeCoreItem.isCore(slot.getItem())) {
            FakeCoreAppearance.inFactorySlot(() -> super.renderSlot(graphics, slot));
        } else super.renderSlot(graphics, slot);
    }
    private void drawResearch(GuiGraphics g) {
        var materials=menu.researchMaterials();
        for(int i=0;i<materials.size();i++)g.renderItem(materials.get(i),leftPos+RESEARCH_X+i%3*RESEARCH_SPACING,topPos+RESEARCH_Y+i/3*RESEARCH_SPACING);
        if(researchProgress==null)researchProgress=new FactoryProgressMask(RESEARCH_GHOST,80,65,48,36);
        researchProgress.draw(g,leftPos+2,topPos-37,1,0xff989bad);
        researchProgress.draw(g,leftPos+2,topPos-37,menu.researchTicks()/120F);
    }
    public int researchIndexAt(double mouseX,double mouseY) {
        if(configurationOpen||!menu.researchMode()||!menu.getCarried().isEmpty())return -1;
        var materials=menu.researchMaterials();
        for(int i=0;i<materials.size();i++) {
            double x=leftPos+RESEARCH_X+i%3*RESEARCH_SPACING,y=topPos+RESEARCH_Y+i/3*RESEARCH_SPACING;
            if(mouseX>=x&&mouseX<x+16&&mouseY>=y&&mouseY<y+16)return i;
        }
        return -1;
    }
    public ItemStack researchIngredientAt(double mouseX,double mouseY) {
        int index=researchIndexAt(mouseX,mouseY);
        return index<0?ItemStack.EMPTY:menu.researchMaterials().get(index);
    }
    private void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, BORDER); g.fill(x + 1, y + 1, x + w - 1, y + h - 1, LIGHT);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, PANEL);
    }
    private FluidStack fluid(int tank) { return menu.fluid(tank); }
    private void drawFluid(GuiGraphics g, int tank, int x, int y, int w, int h) {
        FluidStack stack = fluid(tank); if (stack.isEmpty()) return;
        var extension = IClientFluidTypeExtensions.of(stack.getFluid());
        var texture = extension.getStillTexture(stack); if (texture == null) return;
        var sprite = minecraft.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(texture);
        int tint = extension.getTintColor(stack), filled = Math.max(1, (int) ((long) h * stack.getAmount() / Math.max(1, menu.capacity())));
        float r = ((tint >> 16) & 255) / 255f, green = ((tint >> 8) & 255) / 255f, b = (tint & 255) / 255f;
        RenderSystem.enableBlend();
        g.enableScissor(leftPos + x, topPos + y + h - filled, leftPos + x + w, topPos + y + h);
        for (int row = y + h - 16; row > y - 16; row -= 16)
            g.blit(leftPos + x, topPos + row, 0, 16, 16, sprite, r, green, b, ((tint >>> 24) & 255) / 255f);
        g.disableScissor();
        // Restore only the atlas tick marks, preserving the user's tank interior.
        for (int i = 0; i < 10; i++) { int width = i % 2 == 0 ? 2 : 4; int tx = x + 13 - width, ty = 35 + 5 * i;
            g.blit(texture(), leftPos + tx, topPos + ty, tx, ty, width, 1, 256, 256); }
    }
    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        if (!configurationOpen) return;
        g.drawString(font, Component.translatable("gui.ae2mm.output_configuration"), 8, 9, BORDER, false);
        drawSideLabel(g, InfusionOutputSide.TOP, 78, 50);
        drawSideLabel(g, InfusionOutputSide.LEFT, 42, 82);
        drawSideLabel(g, InfusionOutputSide.FRONT, 78, 82);
        drawSideLabel(g, InfusionOutputSide.RIGHT, 114, 82);
        drawSideLabel(g, InfusionOutputSide.BOTTOM, 78, 114);
        drawSideLabel(g, InfusionOutputSide.BACK, 114, 114);
    }
    private void drawSideLabel(GuiGraphics g, InfusionOutputSide side, int centerX, int y) {
        Component label = sideText(side);
        g.drawString(font, label, centerX - font.width(label) / 2, y, BORDER, false);
    }
    private boolean tankHover(int tank, double x, double y) {
        return menu.kind().fluidCapacity > 0 && (tank == 0 || menu.kind().outputFluid()) && isHovering(menu.kind().tankX(tank) - 2, 30, 18, 54, x, y);
    }
    @Override public boolean mouseClicked(double x, double y, int button) {
        for (Button control : controls) if (control.mouseClicked(x, y, button)) { controlPress = true; return true; }
        if (!configurationOpen && button == 1) for (int tank = 0; tank < 2; tank++) {
            if (tankHover(tank, x, y)) {
                if (menu.getCarried().isEmpty() && hasShiftDown()) send(130 + tank);
                else if (tank == 0 && !menu.getCarried().isEmpty()) send(120);
                controlPress = true; return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }
    @Override public boolean mouseReleased(double x, double y, int button) {
        boolean consumed = controlPress; controlPress = false;
        for (var icon : icons) consumed |= icon.releasePress();
        if (consumed) { setDragging(false); return true; }
        return super.mouseReleased(x, y, button);
    }
    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        if (configurationOpen) return false;
        if (x >= left + 176 && x < left + 200 && y >= top && y < top + MultiplicationScreen.panelHeight(menu, 80)) return false;
        if (x >= left - 24 && x < left && y >= top && y < top + (menu.autoExport() ? 64 : 44)) return false;
        return super.hasClickedOutside(x, y, left, top, button);
    }
    @Override public void onClose() { if (configurationOpen) changePage(false); else super.onClose(); }
    @Override public void removed() { menu.setConfigurationOpen(false); super.removed(); }
    @Override public void render(GuiGraphics g, int mx, int my, float tick) {
        updateConfiguration(); super.render(g, mx, my, tick); renderTooltip(g, mx, my);
        if (configurationOpen) return;
        var material=researchIngredientAt(mx,my);
        if(!material.isEmpty())g.renderTooltip(font,getTooltipFromContainerItem(material),material.getTooltipImage(),material,mx,my);
        // JEI owns the progress-area tooltip; drawing another here overlays its recipe hint.
        for (int tank = 0; tank < 2; tank++) if (tankHover(tank, mx, my)) {
            FluidStack stack = fluid(tank);
            Component name = stack.isEmpty() ? Component.translatable("gui.ae2mm.dissolution." + (tank == 0 ? "input_fluid" : "output_fluid")) : stack.getHoverName();
            g.renderComponentTooltip(font, List.of(name, Component.literal(menu.amount(tank) + " / " + menu.capacity() + " mB")), mx, my);
        }
    }
    @Override protected void renderTooltip(GuiGraphics g, int mx, int my) {
        if (MultiplicationScreen.tooltip(g, font, hoveredSlot, menu.getCarried(), mx, my, this::getTooltipFromContainerItem)) return;
        if (!configurationOpen && hoveredSlot != null
                && hoveredSlot.index >= menu.upgradeStart
                && hoveredSlot.index < menu.upgradeStart + 4
                && menu.getCarried().isEmpty()) {
            List<Component> lines = new ArrayList<>();
            if (hoveredSlot.hasItem()) {
                lines.addAll(getTooltipFromContainerItem(hoveredSlot.getItem()));
                lines.add(Component.empty());
            }
            lines.add(Component.translatable("gui.ae2mm.available_upgrades"));
            addUpgradeLine(lines, Component.translatable("item.ae2.speed_card"), 4);
            if (ModList.get().isLoaded("ae2cs")) {
                addUpgradeLine(lines, Component.translatable("gui.ae2mm.overload_card"), 4);
            }
            g.renderComponentTooltip(font, lines, mx, my);
            return;
        }
        super.renderTooltip(g, mx, my);
    }
    private void addUpgradeLine(List<Component> lines, Component name, int limit) {
        lines.add(Component.translatable("gui.ae2mm.upgrade_limit", name, limit)
                .withStyle(ChatFormatting.GRAY));
    }
}
