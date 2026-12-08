package com.appliedmoremachines.client;

import com.appliedmoremachines.production.MachineUpgradeRules;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.GenericStack;
import appeng.core.definitions.AEItems;
import java.util.ArrayList;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import appeng.client.gui.Icon;
import appeng.client.gui.widgets.AE2Button;
import appeng.core.localization.ButtonToolTips;
import appeng.items.tools.GuideItem;
import com.appliedmoremachines.FactoryControllerMenu;
import com.appliedmoremachines.ImmersiveTowerMenu;
import guideme.GuidesCommon;
import guideme.PageAnchor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class ImmersiveTowerScreen extends AbstractContainerScreen<ImmersiveTowerMenu> {
    private static final ResourceLocation TEXTURE=ResourceLocation.parse("ae2mm:textures/gui/ae_factory_controller_gui.png");
    private static final PageAnchor GUIDE=PageAnchor.page(ResourceLocation.parse("ae2mm:ae_immersive_tower.md"));
    private static final int INK=0xff343344, GOOD=0xff28693b, BAD=0xffa12828;
    private final AE2Button[] actions=new AE2Button[3];
    private AltarIconButton guide;
    private FactoryProgressMask progress;

    public ImmersiveTowerScreen(ImmersiveTowerMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=FactoryControllerMenu.IMAGE_WIDTH; imageHeight=FactoryControllerMenu.IMAGE_HEIGHT;
    }
    @Override protected void init() {
        super.init();
        for (int i=0;i<3;i++) {
            int action=i;
            String key=switch(i) { case 0->"project"; case 1->"place"; default->"dismantle"; };
            actions[i]=addRenderableWidget(new AE2Button(leftPos+FactoryControllerScreen.structureButtonX(i),
                    topPos+FactoryControllerScreen.structureButtonY(),FactoryControllerScreen.structureButtonWidth(),
                    FactoryControllerScreen.structureButtonHeight(),Component.translatable("gui.ae2mm.factory."+key),button->{
                        if (minecraft.gameMode!=null && menu.getCarried().isEmpty()) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
                    }));
        }
        guide=addRenderableWidget(new AltarIconButton(leftPos-20,topPos+4,()->ButtonToolTips.OpenGuide.text(),button->{
            if (minecraft.player!=null) GuidesCommon.openGuide(minecraft.player,GuideItem.GUIDE_ID,GUIDE);
        },()->false,()->Icon.HELP,null));
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y) {
        int base=FactoryControllerMenu.BASE_HEIGHT;
        g.blit(TEXTURE,leftPos,topPos,0,0,imageWidth,base,256,256);
        if (progress==null) progress=new FactoryProgressMask(TEXTURE);
        progress.draw(g,leftPos,topPos,menu.progress()/1000F);
        panel(g,leftPos,topPos+base,imageWidth,imageHeight-base);
        panel(g,leftPos-24,topPos,24,24);
        panel(g,leftPos+imageWidth,topPos+4,24,MultiplicationScreen.panelHeight(menu,4));
        MultiplicationScreen.drawSlots(g,menu,leftPos,topPos,8);
        for (int i=ImmersiveTowerMenu.UPGRADES;i<menu.slots.size();i++) {
            var slot=menu.getSlot(i);
            Icon.SLOT_BACKGROUND.getBlitter().dest(leftPos+slot.x-1,topPos+slot.y-1).blit(g);
        }
    }
    private static void panel(GuiGraphics g,int x,int y,int w,int h) {
        if (h <= 0) return;
        g.fill(x,y,x+w,y+h,0xff747783);
        g.fill(x+1,y+1,x+w-1,y+h-1,0xfff2f2f2);
        g.fill(x+2,y+2,x+w-2,y+h-2,0xffd8dae2);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y) {
        var text=Component.translatable("gui.ae2mm.factory.structure_short",Component.translatable(menu.formed()
                ? "gui.ae2mm.factory.formed" : "gui.ae2mm.factory.unformed"));
        g.drawString(font,text,44-font.width(text)/2,10,menu.formed()?GOOD:BAD,false);
        g.drawString(font,Component.translatable("gui.ae2mm.factory.parallel"," "+menu.parallel()),94,10,INK,false);
        g.drawString(font,Component.translatable("gui.ae2mm.factory.duration"," "+menu.duration()),94,27,INK,false);
        g.drawString(font,Component.translatable("gui.ae2mm.factory.ae_status",Component.translatable(menu.connected()
                ? "gui.ae2mm.factory.connected" : "gui.ae2mm.factory.disconnected")),94,44,menu.connected()?GOOD:INK,false);
        var task = menu.task();
        if (menu.formed() && task != null && !task.recipe().isEmpty()) {
            g.drawString(font, Component.translatable("gui.ae2mm.immersive_tower.active_recipe", task.copies()), 10, 64, INK, false);
            var summary = task.outputs().stream().map(stack -> outputLine(stack).getString())
                    .collect(java.util.stream.Collectors.joining(" / "));
            if (summary.isEmpty()) summary = task.recipe();
            g.drawString(font, font.plainSubstrByWidth(summary, 155), 10, 76, INK, false);
        }
        if (menu.confirmations()>0) g.drawString(font,menu.confirmations()+"/8",126,87,BAD,false);
    }
    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        actions[0].setMessage(Component.translatable(menu.projecting()?"gui.ae2mm.mystic_projection.hide":"gui.ae2mm.factory.project"));
        actions[0].active=menu.getCarried().isEmpty();
        actions[1].active=actions[0].active && !menu.formed(); actions[2].active=actions[0].active && menu.formed();
        super.render(g,x,y,partial);
        renderTooltip(g,x,y);
    }
    private static Component outputLine(GenericStack stack) {
        return Component.literal(stack.what().getDisplayName().getString())
                .append(" ×" + stack.amount() + (stack.what() instanceof AEFluidKey ? " mB" : ""));
    }

    @Override protected void renderTooltip(GuiGraphics graphics, int x, int y) {
        if (menu.getCarried().isEmpty() && hoveredSlot != null && hoveredSlot.index < ImmersiveTowerMenu.UPGRADES) {
            var lines = new ArrayList<Component>();
            if (hoveredSlot.hasItem()) {
                lines.addAll(getTooltipFromContainerItem(hoveredSlot.getItem()));
                lines.add(Component.empty());
            }
            lines.add(Component.translatable("gui.ae2mm.available_upgrades"));
            if (MachineUpgradeRules.available(minecraft.level, "ae2mm:ae_immersive_tower", MachineUpgradeRules.SPEED)) {
                lines.add(Component.translatable("gui.ae2mm.upgrade_limit", Component.translatable("item.ae2.speed_card"),
                        ImmersiveTowerMenu.UPGRADES).withStyle(ChatFormatting.GRAY));
            }
            if (MachineUpgradeRules.available(minecraft.level, "ae2mm:ae_immersive_tower", MachineUpgradeRules.OVERLOAD)) {
                lines.add(Component.translatable("gui.ae2mm.upgrade_limit", Component.translatable("gui.ae2mm.overload_card"),
                        ImmersiveTowerMenu.UPGRADES).withStyle(ChatFormatting.GRAY));
            }
            graphics.renderComponentTooltip(font, lines, x, y);
            return;
        }
        var task = menu.task();
        if (menu.formed() && menu.getCarried().isEmpty() && task != null && !task.recipe().isEmpty()
                && isHovering(8, 61, 160, 24, x, y)) {
            var lines = new ArrayList<Component>();
            lines.add(Component.translatable("gui.ae2mm.immersive_tower.active_recipe", task.copies()));
            lines.add(Component.literal(task.recipe()).withStyle(ChatFormatting.GRAY));
            for (var output : task.outputs()) lines.add(outputLine(output));
            graphics.renderComponentTooltip(font, lines, x, y);
            return;
        }
        super.renderTooltip(graphics, x, y);
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if (guide.releasePress()) { setDragging(false); return true; }
        return super.mouseReleased(x,y,button);
    }
    @Override protected boolean hasClickedOutside(double x,double y,int left,int top,int button) {
        if (x>=left-24 && x<left && y>=top && y<top+24
                || x>=left+imageWidth && x<left+imageWidth+24 && y>=top+4
                && y<top+4+MultiplicationScreen.panelHeight(menu,4)) return false;
        return super.hasClickedOutside(x,y,left,top,button);
    }
}
