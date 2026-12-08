package com.appliedmoremachines.client;

import com.appliedmoremachines.production.MachineUpgradeRules;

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
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.*;
import java.util.function.*;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.neoforged.fml.ModList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import org.lwjgl.glfw.GLFW;

public final class AdaptiveCompactFactoryScreen extends AbstractContainerScreen<AdaptiveCompactFactoryMenu> {
    private ResourceLocation texture() { return ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, "textures/gui/ae_adaptive_compact_factory/" + menu.kind().texture + ".png"); }
    private static final ResourceLocation GUIDE = ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID,
            "ae_adaptive_compact_factory.md");
    private static final int PANEL = 0xffcbccd4, BORDER = 0xff413f54, LIGHT = 0xfff2f2f2;
    private static final int MAIN_WIDTH = 176, MAIN_HEIGHT = 184;
    private static final int CONFIG_WIDTH = 156, CONFIG_HEIGHT = 136;
    private static final String[] TESLA_COUNT_UNITS = {"", "k", "m", "g", "t", "p", "e"};
    private static final MathContext TESLA_COUNT_PRECISION = new MathContext(3, RoundingMode.HALF_UP);
    private final List<AltarIconButton> icons = new ArrayList<>();
    private final List<Button> controls = new ArrayList<>();
    private static final String CATALYZER_TEXT = "gui.ae2mm.catalyzer.";
    private static final ResourceLocation CATALYZER_SELECTOR = ResourceLocation.parse("ae2mm:textures/gui/ae_adaptive_compact_factory/crystal_catalyst_selector.png");
    private static final ResourceLocation CATALYZER_TEXTURE = ResourceLocation.parse("ae2mm:textures/gui/ae_adaptive_compact_factory/crystal_catalyzer.png");
    private static final int SELECTOR_ROWS = 3, SELECTOR_COLUMNS = 9, SELECTOR_CELLS = SELECTOR_ROWS * SELECTOR_COLUMNS;
    private final List<CatalyzerButton> catalyzerButtons = new ArrayList<>();
    private FactoryProgressMask catalyzerProgress;
    private int selectorPage;
    private AltarIconButton configuration, autoExport;
    private AE2Button decrypt, bookmark, teslaPull;
    private FactoryProgressMask researchProgress;
    private static final ResourceLocation RESEARCH_GHOST = ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, "textures/gui/jei/ae_factory_jei.png");
    public static final int RESEARCH_X=14, RESEARCH_Y=19, RESEARCH_SPACING=18;
    private boolean configurationOpen, controlPress;
    public AdaptiveCompactFactoryScreen(AdaptiveCompactFactoryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title); imageWidth = MAIN_WIDTH; imageHeight = MAIN_HEIGHT;
    }
    public boolean isRecipeAreaAvailable() {
        return !configurationOpen && !menu.catalyzerSelectorOpen() && menu.kind() != com.appliedmoremachines.adaptive.AdaptiveKind.NONE
                && !menu.kind().isSelf() && menu.getCarried().isEmpty();
    }
    public Rect2i recipeArea() {
        return menu.kind().isTesla() ? new Rect2i(84, 2, 8, 40) : new Rect2i(menu.kind().progressX, menu.kind().isCatalyzer() ? 25 : 48, 24, 18);
    }
    public String nativeMachineId() { return menu.kind().id; }
    private Component text(String suffix) { return Component.translatable("gui.ae2mm.latex." + suffix); }
    @Override protected void init() {
        imageWidth = configurationOpen ? CONFIG_WIDTH : MAIN_WIDTH;
        imageHeight = configurationOpen ? CONFIG_HEIGHT : MAIN_HEIGHT;
        super.init(); icons.clear(); controls.clear(); catalyzerButtons.clear(); configuration = null; decrypt = bookmark = teslaPull = null;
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
            autoExport = icon(-20, 24, () -> ButtonToolTips.AutoExport.text(), b -> send(0), menu::autoExport,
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
            teslaPull = addRenderableWidget(new TeslaPullButton());
            teslaPull.setTooltip(Tooltip.create(Component.translatable("gui.ae2mm.tesla.pull_dust")));
            controls.add(decrypt); controls.add(bookmark); controls.add(teslaPull);
            addCatalyzerButton(43, 30, "dust", "dust_hint", () -> send(AdaptiveCompactFactoryMenu.CATALYZER_MODE), () -> false);
            addCatalyzerButton(75, 30, "passive", "passive_hint", () -> {
                selectorPage = 0;
                send(AdaptiveCompactFactoryMenu.CATALYZER_OPEN);
            }, menu::catalyzerPassive);
            addCatalyzerButton(107, 26, "direct", "direct_hint", () -> send(AdaptiveCompactFactoryMenu.CATALYZER_DIRECT), menu::catalyzerDirect);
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
        if (open && (!menu.autoExport() || !menu.supportsOutputConfiguration())) return;
        configurationOpen = open; send(open ? AdaptiveCompactFactoryMenu.CONFIG_PAGE : AdaptiveCompactFactoryMenu.MAIN_PAGE);
        setFocused(null); clearWidgets(); init();
    }
    private void updateConfiguration() {
        if (configurationOpen && (!menu.autoExport() || !menu.supportsOutputConfiguration())) changePage(false);
        if (autoExport != null) autoExport.visible = autoExport.active = menu.supportsOutputConfiguration();
        if (configuration != null) { configuration.visible = menu.autoExport() && menu.supportsOutputConfiguration(); configuration.active = configuration.visible; }
        if (decrypt != null) {
            decrypt.visible=bookmark.visible=menu.researchMode();
            decrypt.active=menu.canDecrypt()&&menu.getCarried().isEmpty();
            bookmark.active=menu.researchComplete()&&menu.getCarried().isEmpty()&&ResearchJeiBridge.available();
        }
        if (teslaPull != null) {
            teslaPull.visible=menu.kind()==com.appliedmoremachines.adaptive.AdaptiveKind.TESLA;
            teslaPull.active=teslaPull.visible&&!menu.teslaExtremeMode()&&menu.getCarried().isEmpty();
        }
        for (var button : catalyzerButtons) {
            button.visible = menu.kind().isCatalyzer();
            button.active = button.visible && menu.getCarried().isEmpty();
        }
        if (!catalyzerButtons.isEmpty()) {
            var mode = catalyzerButtons.getFirst();
            mode.updateLabel(menu.catalyzerDust() ? "crystal" : "dust", menu.catalyzerDust() ? "crystal_hint" : "dust_hint");
        }
    }
    @Override protected void renderBg(GuiGraphics g, float tick, int mx, int my) {
        if (configurationOpen) {
            panel(g, leftPos, topPos, imageWidth, imageHeight);
            return;
        }
        g.blit(texture(), leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        if(menu.kind().isTesla())drawTeslaInfo(g);
        if(menu.researchMode())drawResearch(g);
        if (menu.kind().isCatalyzer()) {
            drawFluid(g, 0, 39, 20, 14, 50);
            if (menu.progress() > 0) {
                if (catalyzerProgress == null) catalyzerProgress = new FactoryProgressMask(CATALYZER_TEXTURE, 84, 25, 24, 18);
                catalyzerProgress.draw(g, leftPos, topPos, (float) menu.progress());
            }
        } else if (menu.kind().fluidCapacity > 0) drawFluid(g, 0, menu.kind().tankX(0), 32, 14, 50);
        if (menu.kind().outputFluid()) drawFluid(g, 1, menu.kind().tankX(1), 32, 14, 50);
        int progress = (int) (24 * menu.progress());
        if (progress > 0 && !menu.kind().isTesla() && !menu.kind().isCatalyzer()) g.blit(texture(), leftPos + menu.kind().progressX, topPos + 48, 184, 8, progress, 18, 256, 256);
        panel(g, leftPos - 24, topPos, 24, toolbarHeight());
        panel(g, leftPos + 176, topPos, 24, MultiplicationScreen.panelHeight(menu, 8));
        MultiplicationScreen.drawSlots(g, menu, leftPos, topPos, 5);
    }
    @Override protected void renderSlot(GuiGraphics graphics, net.minecraft.world.inventory.Slot slot) {
        if (slot == menu.slots.getFirst() && com.appliedmoremachines.items.FakeCoreItem.isCore(slot.getItem())) {
            FakeCoreAppearance.inFactorySlot(() -> super.renderSlot(graphics, slot));
        } else super.renderSlot(graphics, slot);
    }
    @Override protected void renderSlotContents(GuiGraphics graphics, ItemStack stack, net.minecraft.world.inventory.Slot slot, String countText) {
        if (menu.kind().isTesla() && slot.container == menu.machine && slot.getContainerSlot() == 0 && slot.isActive())
            countText = "";
        super.renderSlotContents(graphics, stack, slot, countText);
    }
    private void drawTeslaInfo(GuiGraphics g) {
        final int x=leftPos+7, upperRight=leftPos+83, lowerRight=leftPos+78;
        final int white=0xfff2f2f2, pink=0xffff88cc, green=0xff66f58c, red=0xffff7272;
        final String prefix="gui.ae2mm.tesla.";
        boolean online=menu.networkOnline(), extreme=menu.teslaExtremeMode();
        long time=Util.getMillis();
        drawTeslaLine(g,Component.translatable(prefix+(online?"online":"offline")),x,topPos+5,upperRight,online?green:red,time);
        drawTeslaLine(g,Component.translatable(prefix+"high_voltage",formatTeslaCount(menu.teslaHighVoltage())),x,topPos+15,upperRight,white,time);
        drawTeslaLine(g,Component.translatable(prefix+"extreme_high_voltage",formatTeslaCount(menu.teslaExtremeHighVoltage())),x,topPos+25,upperRight,pink,time);
        drawTeslaLine(g,Component.translatable(prefix+"stored_fe",formatTeslaCount(menu.teslaStoredFe())),x,topPos+35,upperRight,green,time);
        drawTeslaLine(g,Component.translatable(prefix+(extreme?"extreme_mode":"high_mode")),x,topPos+60,lowerRight,extreme?pink:white,time);
        drawTeslaLine(g,Component.translatable(prefix+"dust_count",formatTeslaCount(menu.teslaDustCount())),x,topPos+72,lowerRight,pink,time);
    }
    static String formatTeslaCount(long amount) {
        if(amount<1000)return Long.toString(amount);
        int unit=0;
        for(long whole=amount;whole>=1000;whole/=1000)unit++;
        BigDecimal rounded=BigDecimal.valueOf(amount).movePointLeft(unit*3).round(TESLA_COUNT_PRECISION);
        if(rounded.compareTo(BigDecimal.valueOf(1000))>=0){rounded=rounded.movePointLeft(3);unit++;}
        return rounded.stripTrailingZeros().toPlainString()+TESLA_COUNT_UNITS[unit];
    }
    private void drawTeslaLine(GuiGraphics g, Component text, int x, int y, int right, int color, long time) {
        int overflow=font.width(text)-(right-x);
        if(overflow<=0){g.drawString(font,text,x,y,color,false);return;}
        // Only wider resource-pack fonts or translations should need to scroll.
        int period=2*(overflow+22);
        int frame=(int)Math.floorMod(time/65,period);
        int offset=Math.clamp(Math.min(frame,period-frame)-11,0,overflow);
        g.enableScissor(x,y,right,y+font.lineHeight+1);
        try {g.drawString(font,text,x-offset,y,color,false);}
        finally {g.disableScissor();}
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
        if (h <= 0) return;
        g.fill(x, y, x + w, y + h, BORDER); g.fill(x + 1, y + 1, x + w - 1, y + h - 1, LIGHT);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, PANEL);
    }
    private FluidStack fluid(int tank) { return menu.fluid(tank); }
    private void drawFluid(GuiGraphics g, int tank, int x, int y, int w, int h) {
        FluidStack stack = fluid(tank); if (stack.isEmpty()) return;
        var extension = IClientFluidTypeExtensions.of(stack.getFluid());
        var texture = extension.getStillTexture(stack); if (texture == null) return;
        var sprite = minecraft.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(texture);
        int tint = extension.getTintColor(stack), filled = Math.clamp((int) ((long) h * stack.getAmount() / Math.max(1, menu.capacity())), 1, h);
        float r = ((tint >> 16) & 255) / 255f, green = ((tint >> 8) & 255) / 255f, b = (tint & 255) / 255f;
        RenderSystem.enableBlend();
        g.enableScissor(leftPos + x, topPos + y + h - filled, leftPos + x + w, topPos + y + h);
        for (int row = y + h - 16; row > y - 16; row -= 16)
            g.blit(leftPos + x, topPos + row, 0, 16, 16, sprite, r, green, b, ((tint >>> 24) & 255) / 255f);
        g.disableScissor();
        // Restore only the atlas tick marks, preserving the user's tank interior.
        for (int i = 0; i < 10; i++) { int width = i % 2 == 0 ? 2 : 4; int tx = x + 13 - width, ty = y + 3 + 5 * i;
            g.blit(texture(), leftPos + tx, topPos + ty, tx, ty, width, 1, 256, 256); }
    }
    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        if (!configurationOpen) {
            if (menu.kind().isSelf()) {
                int count = Math.clamp(menu.slots.getFirst().getItem().getCount(), 1, 8) + 1;
                String compact = Component.translatable("gui.ae2mm.adaptive_self_compact").getString();
                var title = Component.translatable("gui.ae2mm.adaptive_self_title", compact.repeat(count));
                var lines = font.split(title, MAIN_WIDTH - 16);
                int y = (100 - lines.size() * font.lineHeight) / 2;
                for (var line : lines) {
                    g.drawString(font, line, (MAIN_WIDTH - font.width(line)) / 2, y, BORDER, false);
                    y += font.lineHeight;
                }
            }
            return;
        }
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
        if (menu.kind().isCatalyzer()) return tank == 0 && x >= leftPos + 37 && x < leftPos + 55
                && y >= topPos + 18 && y < topPos + 72;
        return menu.kind().fluidCapacity > 0 && (tank == 0 || menu.kind().outputFluid()) && isHovering(menu.kind().tankX(tank) - 2, 30, 18, 54, x, y);
    }
    @Override public boolean mouseClicked(double x, double y, int button) {
        if (menu.catalyzerSelectorOpen()) {
            int choice = selectorIndex(x, y);
            if (button == 0 && choice >= 0) send(AdaptiveCompactFactoryMenu.CATALYZER_CHOICE + choice);
            return true;
        }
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
        if (consumed || menu.catalyzerSelectorOpen()) { setDragging(false); return true; }
        return super.mouseReleased(x, y, button);
    }
    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        if (configurationOpen) return false;
        if (x >= left + 176 && x < left + 200 && y >= top && y < top + MultiplicationScreen.panelHeight(menu, 8)) return false;
        if (x >= left - 24 && x < left && y >= top && y < top + toolbarHeight()) return false;
        return super.hasClickedOutside(x, y, left, top, button);
    }
    private int toolbarHeight() { return menu.supportsOutputConfiguration() ? (menu.autoExport() ? 64 : 44) : 24; }
    @Override public void onClose() {
        if (menu.catalyzerSelectorOpen()) send(AdaptiveCompactFactoryMenu.CATALYZER_CLOSE);
        else if (configurationOpen) changePage(false);
        else super.onClose();
    }
    @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (!menu.catalyzerSelectorOpen()) return super.keyPressed(key, scanCode, modifiers);
        if (key == GLFW.GLFW_KEY_ESCAPE || minecraft.options.keyInventory.matches(key, scanCode)) onClose();
        return true;
    }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return menu.catalyzerSelectorOpen() || super.mouseDragged(x, y, button, dx, dy);
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!menu.catalyzerSelectorOpen()) return super.mouseScrolled(x, y, horizontal, vertical);
        int last = Math.max(0, (menu.catalyzerChoices().size() - 1) / SELECTOR_CELLS);
        selectorPage = Math.clamp(selectorPage - (int) Math.signum(vertical), 0, last);
        return true;
    }
    @Override public void removed() { menu.setConfigurationOpen(false); super.removed(); }
    @Override public void render(GuiGraphics g, int mx, int my, float tick) {
        if (menu.catalyzerSelectorOpen()) { renderCatalyzerSelector(g, mx, my, tick); return; }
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
    private int selectorIndex(double x, double y) {
        double localX = x - ((width - 176) / 2 + 8), localY = y - ((height - 68) / 2 + 8);
        if (localX < 0 || localY < 0 || localX >= SELECTOR_COLUMNS * 18 || localY >= SELECTOR_ROWS * 18) return -1;
        int px = (int) localX, py = (int) localY;
        if (px % 18 >= 16 || py % 18 >= 16) return -1;
        int index = selectorPage * SELECTOR_CELLS + py / 18 * SELECTOR_COLUMNS + px / 18;
        return index < menu.catalyzerChoices().size() ? index : -1;
    }
    public int catalyzerIndexAt(double mouseX, double mouseY) {
        return menu.catalyzerSelectorOpen() ? selectorIndex(mouseX, mouseY) : -1;
    }
    public ItemStack catalyzerIngredientAt(double mouseX, double mouseY) {
        int index = catalyzerIndexAt(mouseX, mouseY);
        return index < 0 ? ItemStack.EMPTY : menu.catalyzerChoices().get(index);
    }
    public Rect2i catalyzerIngredientArea(int index) {
        int left = (width - 176) / 2, top = (height - 68) / 2;
        return new Rect2i(left + 8 + 18 * (index % SELECTOR_COLUMNS),
                top + 8 + 18 * ((index % SELECTOR_CELLS) / SELECTOR_COLUMNS), 16, 16);
    }
    private void renderCatalyzerSelector(GuiGraphics g, int mouseX, int mouseY, float tick) {
        renderTransparentBackground(g);
        int left = (width - 176) / 2, top = (height - 68) / 2;
        var choices = menu.catalyzerChoices();
        g.blit(CATALYZER_SELECTOR, left, top, 0, 0, 176, 68, 256, 256);
        int hovered = selectorIndex(mouseX, mouseY);
        for (int cell = 0; cell < SELECTOR_CELLS; cell++) {
            int index = selectorPage * SELECTOR_CELLS + cell;
            if (index >= choices.size()) break;
            int x = left + 8 + 18 * (cell % SELECTOR_COLUMNS), y = top + 8 + 18 * (cell / SELECTOR_COLUMNS);
            if (index == menu.catalyzerSelectedIndex()) g.fill(x, y, x + 16, y + 16, 0x66ff75a8);
            if (index == hovered) g.fill(x, y, x + 16, y + 16, 0x55ffffff);
            g.renderItem(choices.get(index), x, y);
        }
        if (hovered >= 0) {
            var stack = choices.get(hovered);
            g.renderTooltip(font, getTooltipFromContainerItem(stack), stack.getTooltipImage(), stack, mouseX, mouseY);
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
            if (MachineUpgradeRules.available(minecraft.level, "ae2mm:ae_adaptive_compact_factory", MachineUpgradeRules.SPEED)) addUpgradeLine(lines, Component.translatable("item.ae2.speed_card"), 4);
            if (MachineUpgradeRules.available(minecraft.level, "ae2mm:ae_adaptive_compact_factory", MachineUpgradeRules.OVERLOAD)) {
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
    private void addCatalyzerButton(int x, int width, String label, String hint, Runnable click, BooleanSupplier selected) {
        var button = addRenderableWidget(new CatalyzerButton(leftPos + x, topPos + 78, width, click, selected));
        button.updateLabel(label, hint);
        catalyzerButtons.add(button);
        controls.add(button);
    }
    private final class CatalyzerButton extends AE2Button {
        private final BooleanSupplier selected;
        private String lastLabel;
        CatalyzerButton(int x, int y, int width, Runnable click, BooleanSupplier selected) {
            super(x, y, width, 18, Component.empty(), b -> click.run());
            this.selected = selected;
        }
        void updateLabel(String label, String hint) {
            if (label.equals(lastLabel)) return;
            lastLabel = label;
            setMessage(Component.translatable(CATALYZER_TEXT + label));
            setTooltip(Tooltip.create(Component.translatable(CATALYZER_TEXT + hint)));
        }
        @Override protected void renderWidget(GuiGraphics g, int x, int y, float tick) {
            RenderSystem.enableBlend();
            RenderSystem.enableDepthTest();
            boolean highlighted = isHoveredOrFocused();
            g.blitSprite(SPRITES.get(active, highlighted || selected.getAsBoolean()), getX(), getY(), getWidth(), getHeight());
            int color = !active ? 0x888888 : selected.getAsBoolean() ? 0x315c80 : 0x413f54;
            g.drawString(font, getMessage(), getX() + (getWidth() - font.width(getMessage())) / 2,
                    getY() + (getHeight() - font.lineHeight + 1) / 2, color, false);
        }
    }
    private final class TeslaPullButton extends AE2Button {
        TeslaPullButton() { super(leftPos+88-Math.max(28,font.width(Component.translatable("gui.ae2mm.tesla.passive"))+8)/2,
                topPos+85,Math.max(28,font.width(Component.translatable("gui.ae2mm.tesla.passive"))+8),12,
                Component.translatable("gui.ae2mm.tesla.passive"), b -> send(AdaptiveCompactFactoryMenu.TESLA_AUTO_PULL)); }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float tick) {
            if (menu.teslaAutoPull() && active) {
                RenderSystem.enableBlend(); RenderSystem.enableDepthTest();
                g.blitSprite(SPRITES.get(true, true), getX(), getY(), getWidth(), getHeight());
                renderButtonText(g, font, 2, 0xff517497, 0);
            } else super.renderWidget(g, mx, my, tick);
        }
    }
}
