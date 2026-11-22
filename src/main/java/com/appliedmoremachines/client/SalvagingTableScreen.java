package com.appliedmoremachines.client;

import appeng.client.gui.Icon;
import appeng.core.localization.ButtonToolTips;
import appeng.items.tools.GuideItem;
import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.InfusionOutputSide;
import com.appliedmoremachines.SalvagingTableMenu;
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

import static com.appliedmoremachines.SalvagingTableBlock.ID;

public final class SalvagingTableScreen extends AbstractContainerScreen<SalvagingTableMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID,
            "textures/gui/" + ID + "_gui.png");
    private static final ResourceLocation GUIDE = ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, ID + ".md");
    private static final int PANEL = 0xffcbccd4, BORDER = 0xff413f54, LIGHT = 0xfff2f2f2;
    private static final int MAIN_WIDTH = 176, MAIN_HEIGHT = 184, CONFIG_SIZE = 136;
    private final List<AltarIconButton> icons = new ArrayList<>();
    private final List<appeng.client.gui.widgets.AE2Button> options = new ArrayList<>();
    private Button salvage;
    private boolean salvagePressed;
    private AltarIconButton configuration;
    private boolean configurationOpen, controlPress;

    public SalvagingTableScreen(SalvagingTableMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = MAIN_WIDTH;
        imageHeight = MAIN_HEIGHT;
    }

    @Override protected void init() {
        imageWidth = configurationOpen ? CONFIG_SIZE : MAIN_WIDTH;
        imageHeight = configurationOpen ? CONFIG_SIZE : MAIN_HEIGHT;
        super.init();
        icons.clear(); options.clear(); salvage=null;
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
            icon(-20, 24, () -> Component.translatable("gui.ae2mm.salvage.input"), b -> send(114), menu::allowsInput,
                    () -> Icon.ARROW_RIGHT, null);
            icon(-20, 44, () -> ButtonToolTips.AutoExport.text(), b -> send(0), menu::autoExport,
                    () -> menu.autoExport() ? Icon.AUTO_EXPORT_ON : Icon.AUTO_EXPORT_OFF, null);
            configuration = icon(-20, 64, () -> Component.translatable("gui.ae2mm.output_configuration"),
                    b -> changePage(true), () -> false, null, GuiIconSprites.DIRECTION);
            configuration.visible = configuration.active = menu.autoExport();
            salvage=addRenderableWidget(new Button(leftPos+94,topPos+27,22,20,Component.translatable("gui.ae2mm.salvage.action"), b -> send(110),message -> message.get()){
                @Override protected void renderWidget(GuiGraphics g,int mx,int my,float tick){
                    int u=salvagePressed?232:isHoveredOrFocused()?208:184;
                    g.blit(TEXTURE,getX(),getY(),u,8,22,20,256,256);
                }
            });
            salvage.setTooltip(net.minecraft.client.gui.components.Tooltip.create(salvage.getMessage()));
            String[] names={"passive","gems","inventory"};
            for(int i=0;i<names.length;i++){
                final int which=i;
                var label=Component.translatable("gui.ae2mm.salvage."+names[i]);
                var button=addRenderableWidget(new appeng.client.gui.widgets.AE2Button(leftPos+10+i*53,topPos+72,50,18,label,b -> send(111+which)){
                    @Override protected void renderWidget(GuiGraphics g,int mx,int my,float tick){
                        if(active&&menu.option(which)){g.blitSprite(SPRITES.get(true,true),getX(),getY(),getWidth(),getHeight());renderButtonText(g,font,2,0xff517497,0);}
                        else super.renderWidget(g,mx,my,tick);
                    }
                });
                button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("gui.ae2mm.salvage."+names[i]+"_hint")));
                options.add(button);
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
        send(open ? SalvagingTableMenu.CONFIG_PAGE : SalvagingTableMenu.MAIN_PAGE);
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
        panel(g, leftPos - 24, topPos, 24, menu.autoExport() ? 84 : 64);
    }

    private static void panel(GuiGraphics g, int x, int y, int width, int height) {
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
        if(!options.isEmpty()){
            options.get(1).active=menu.option(0);options.get(2).active=menu.option(0)&&menu.owns();
        }
        super.render(g, mouseX, mouseY, tick);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if(salvage!=null&&salvage.mouseClicked(x,y,button)){salvagePressed=controlPress=true;return true;}
        for(var option:options)if(option.mouseClicked(x,y,button)){controlPress=true;return true;}
        for (var icon : icons) if (icon.mouseClicked(x, y, button)) { controlPress = true; return true; }
        return configurationOpen || super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        salvagePressed=false;
        boolean consumed = controlPress;
        controlPress = false;
        for (var icon : icons) consumed |= icon.releasePress();
        if (consumed || configurationOpen) { setDragging(false); return true; }
        return super.mouseReleased(x, y, button);
    }

    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        if (configurationOpen) return false;
        if (x >= left - 24 && x < left && y >= top && y < top + (menu.autoExport() ? 84 : 64)) return false;
        return super.hasClickedOutside(x, y, left, top, button);
    }

    @Override public void onClose() { if (configurationOpen) changePage(false); else super.onClose(); }
    @Override public void removed() { menu.setConfigurationOpen(false); super.removed(); }
}
