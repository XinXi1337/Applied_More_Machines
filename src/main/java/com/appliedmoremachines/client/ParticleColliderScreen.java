package com.appliedmoremachines.client;

import appeng.client.gui.Icon;
import appeng.items.tools.GuideItem;
import com.appliedmoremachines.ParticleColliderMenu;
import com.appliedmoremachines.production.MachineUpgradeRules;
import guideme.PageAnchor;
import java.util.ArrayList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class ParticleColliderScreen extends AbstractContainerScreen<ParticleColliderMenu> {
    public static final int PROGRESS_X = 76, PROGRESS_Y = 41, PROGRESS_WIDTH = 24, PROGRESS_HEIGHT = 20;
    private static final ResourceLocation TEXTURE=ResourceLocation.parse("ae2mm:textures/gui/ae_particle_collider_gui.png");
    private static final ResourceLocation PAGE=ResourceLocation.parse("ae2mm:ae_particle_collider.md");
    private AltarIconButton guide;
    private FactoryProgressMask mask;

    public ParticleColliderScreen(ParticleColliderMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=176; imageHeight=184;
    }
    @Override protected void init() {
        super.init();
        guide=addRenderableWidget(new AltarIconButton(leftPos-20,topPos+4,()->Component.translatable("gui.ae2mm.collider.guide"),
                b->openGuide(),()->false,()->Icon.HELP,null));
    }
    private void openGuide() {
        if (minecraft.player!=null) guideme.GuidesCommon.openGuide(minecraft.player,GuideItem.GUIDE_ID,PageAnchor.page(PAGE));
    }
    @Override protected void renderBg(GuiGraphics g,float time,int x,int y) {
        g.blit(TEXTURE,leftPos,topPos,0,0,imageWidth,imageHeight,256,256);
        panel(g,leftPos-24,topPos,24,24);
        int height=MultiplicationScreen.panelHeight(menu,8);
        if (height>0) {
            panel(g,leftPos+imageWidth,topPos,24,height);
            MultiplicationScreen.drawSlots(g,menu,leftPos,topPos,5);
        }
        if (menu.progress()>0) {
            if (mask==null) mask=new FactoryProgressMask(TEXTURE,PROGRESS_X,PROGRESS_Y,PROGRESS_WIDTH,PROGRESS_HEIGHT);
            mask.draw(g,leftPos,topPos,menu.progress());
        }
    }
    private static void panel(GuiGraphics g,int x,int y,int w,int h) {
        g.fill(x,y,x+w,y+h,0xff33384d);
        g.fill(x+1,y+1,x+w-1,y+h-1,0xffeef0f6);
        g.fill(x+2,y+2,x+w-2,y+h-2,0xffc8cad3);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y) {
    }
    @Override public void render(GuiGraphics g,int x,int y,float time) {
        super.render(g,x,y,time);
        if (hoveredSlot!=null && hoveredSlot.x==180 && hoveredSlot.isActive() && menu.getCarried().isEmpty()) {
            var lines=new ArrayList<Component>();
            if (hoveredSlot.hasItem()) { lines.addAll(getTooltipFromItem(minecraft,hoveredSlot.getItem())); lines.add(Component.empty()); }
            lines.add(Component.translatable("gui.ae2mm.available_upgrades"));
            for (String id:new String[]{"ae2:speed_card","ae2cs:overload_card"}) {
                var item=BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElse(null);
                if (item!=null && MachineUpgradeRules.allowed(minecraft.level,ParticleColliderMenu.target(),item.getDefaultInstance()))
                    lines.add(Component.translatable("gui.ae2mm.upgrade_limit",item.getDescription(),4).withStyle(ChatFormatting.GRAY));
            }
            g.renderComponentTooltip(font,lines,x,y);
        } else renderTooltip(g,x,y);
    }
    @Override protected boolean hasClickedOutside(double x,double y,int left,int top,int button) {
        return !(x>=left-24 && x<left && y>=top && y<top+24)
                && !(x>=left+imageWidth && x<left+imageWidth+24 && y>=top && y<top+MultiplicationScreen.panelHeight(menu,8))
                && super.hasClickedOutside(x,y,left,top,button);
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        return guide!=null && guide.releasePress() || super.mouseReleased(x,y,button);
    }
}
