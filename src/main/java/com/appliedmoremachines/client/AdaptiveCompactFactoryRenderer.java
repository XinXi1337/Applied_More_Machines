package com.appliedmoremachines.client;

import com.appliedmoremachines.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.network.chat.Component;

/** Whole glyph clipping keeps the marquee inside the recessed screen in every orientation. */
public final class AdaptiveCompactFactoryRenderer implements BlockEntityRenderer<AdaptiveCompactFactoryBlockEntity> {
    private static final int SCREEN_WIDTH=63;
    private static final String TESLA_BOLT="\u26A1";
    private final Font font;
    public AdaptiveCompactFactoryRenderer(BlockEntityRendererProvider.Context context){font=context.getFont();}
    @Override public void render(AdaptiveCompactFactoryBlockEntity machine,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        boolean chinese="zh_cn".equals(Minecraft.getInstance().getLanguageManager().getSelected());
        long time=machine.getLevel()==null?0:machine.getLevel().getGameTime();
        var state=machine.getBlockState();String text;int color=0xFFD5A9FF;boolean bold=false,teslaRunning=false;
        if(!state.getValue(AdaptiveCompactFactoryBlock.ONLINE))text=chinese?"未联网":"offline";
        else switch(machine.status()){
            case AdaptiveCompactFactoryBlockEntity.BLOCKAGE -> {text=chinese?"堵塞":"blockage";color=0xFFFF5555;bold=!chinese;}
            case AdaptiveCompactFactoryBlockEntity.ENERGY -> {text=chinese?"☹能量不足☹":"☹energy☹";color=0xFFFF5555;}
            case AdaptiveCompactFactoryBlockEntity.LIGHTNING -> {text=chinese?"☹闪电缺失☹":"☹lightning☹";color=0xFFFF88CC;}
            case AdaptiveCompactFactoryBlockEntity.LIGHTNING_STORAGE -> {text=chinese?"闪电无法存储":"lightning storage full";color=0xFFFF5555;}
            case AdaptiveCompactFactoryBlockEntity.CATALYZER_STORAGE -> {text=chinese?"AE存储不足":"AE storage full";color=0xFFFF5555;}
            case AdaptiveCompactFactoryBlockEntity.RESIDUE -> {text=chinese?"残留":"residue";color=0xFFFFFF55;}
            case AdaptiveCompactFactoryBlockEntity.FAKE_LIMIT -> {text=chinese?"造假适可而止":"enough counterfeiting";color=0xFFFF5555;}
            case AdaptiveCompactFactoryBlockEntity.RUNNING -> {
                var kind=machine.displayKind();
                if(kind==com.appliedmoremachines.adaptive.AdaptiveKind.TESLA){
                    teslaRunning=true;
                    text=machine.displayTeslaExtreme()?(chinese?"极高压":"EHV"):(chinese?"高压":"HV");
                    color=machine.displayTeslaExtreme()?0xFFFF88CC:0xFFF2F2F2;
                }else if(kind==com.appliedmoremachines.adaptive.AdaptiveKind.SIMULATION || kind.isCatalyzer()){
                    text=(chinese?"运行中":"running")+".".repeat((int)(time/20%4));
                    color=0xFFFF88CC;
                }else{
                    text=(kind.isFake()?(kind==com.appliedmoremachines.adaptive.AdaptiveKind.REAL?(chinese?"造真中":"making real"):(chinese?"造假中":"counterfeiting")):(chinese?"运行中ing":"run"))
                            +".".repeat((int)(time/20%4));
                    color=kind.isFake()?0xFFD5A9FF:0xFF55FF55;
                }
            }
            default -> {
                var kind=machine.displayKind();
                text=switch(kind){case CUTTER -> chinese?"电路切片器":"circuit_cutter";case ASSEMBLER -> chinese?"水晶装配器":"crystal_assembler";
                    case ETCHER -> chinese?"电路蚀刻器":"circuit_etcher";case OVERLOAD -> chinese?"过载处理工厂":"overload_processing_factory";
                    case SIMULATION -> chinese?"闪电模拟室":"lightning simulation room";case REACTION -> chinese?"反应仓":"reaction_chamber";case TESLA -> chinese?"特斯拉线圈":"tesla_coil";case FAKE -> chinese?"完美造假核心":"perfect_fake_core";
                    case FLAWED_FAKE -> chinese?"瑕疵造假核心":"flawed_fake_core";case REAL -> chinese?"造真核心":"real_core";
                    case CATALYZER -> chinese?"水晶催化器":"crystal catalyzer";
                    case FUSION -> chinese?"AE聚合核心":"AE Crafting Core";default -> chinese?"待机中":"standby";};
                color=switch(kind){case CUTTER,ASSEMBLER -> 0xFF55FF55;case ETCHER -> 0xFFAA44CC;case OVERLOAD,TESLA,SIMULATION,CATALYZER -> 0xFFFF88CC;case REACTION -> 0xFF5599FF;default -> color;};
            }
        }
        Component component=screenLine(text,bold,teslaRunning,time);
        pose.pushPose();pose.translate(.5,.5,.5);pose.mulPose(Axis.YP.rotationDegrees(180-state.getValue(AdaptiveCompactFactoryBlock.FACING).toYRot()));
        pose.translate(13.25/16-.5,12.25/16-.5,.0615-.5);pose.scale(-1f/96,-1f/96,1f/96);
        font.drawInBatch(component,0,0,color,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);pose.popPose();
    }
    private Component screenLine(String text,boolean bold,boolean teslaRunning,long time){
        String full="> "+text;Component component=Component.literal(full);if(bold)component=component.copy().withStyle(ChatFormatting.BOLD);
        int width=teslaRunning?Math.max(0,SCREEN_WIDTH-font.width(" "+TESLA_BOLT.repeat(3))):SCREEN_WIDTH;
        if(font.width(component)>width){
            String window=full;
            if(!teslaRunning){
                String marquee=full+"   ";int count=marquee.codePointCount(0,marquee.length());int step=(int)(time/8%(count+8));int offset=Math.max(0,step-8);
                int at=marquee.offsetByCodePoints(0,offset);window=marquee.substring(at)+marquee.substring(0,at);
            }
            component=Component.literal(font.plainSubstrByWidth(window,width));
        }
        int bolts=teslaRunning?(int)(time/20%4):0;
        return bolts==0?component:component.copy().append(" "+TESLA_BOLT.repeat(bolts));
    }
}
