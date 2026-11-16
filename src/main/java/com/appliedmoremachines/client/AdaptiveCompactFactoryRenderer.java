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
    private final Font font;
    public AdaptiveCompactFactoryRenderer(BlockEntityRendererProvider.Context context){font=context.getFont();}
    @Override public void render(AdaptiveCompactFactoryBlockEntity machine,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        boolean chinese="zh_cn".equals(Minecraft.getInstance().getLanguageManager().getSelected());
        long time=machine.getLevel()==null?0:machine.getLevel().getGameTime();
        var state=machine.getBlockState();String text;int color=0xFFD5A9FF;boolean bold=false;
        if(!state.getValue(AdaptiveCompactFactoryBlock.ONLINE))text=chinese?"未联网":"offline";
        else switch(machine.status()){
            case AdaptiveCompactFactoryBlockEntity.BLOCKAGE -> {text=chinese?"堵塞":"blockage";color=0xFFFF5555;bold=!chinese;}
            case AdaptiveCompactFactoryBlockEntity.ENERGY -> {text=chinese?"☹能量不足☹":"☹energy☹";color=0xFFFF5555;}
            case AdaptiveCompactFactoryBlockEntity.LIGHTNING -> {text=chinese?"☹闪电缺失☹":"☹lightning☹";color=0xFFFF88CC;}
            case AdaptiveCompactFactoryBlockEntity.RESIDUE -> {text=chinese?"残留":"residue";color=0xFFFFFF55;}
            case AdaptiveCompactFactoryBlockEntity.FAKE_LIMIT -> {text=chinese?"造假适可而止":"enough counterfeiting";color=0xFFFF5555;}
            case AdaptiveCompactFactoryBlockEntity.RUNNING -> {
                var kind=machine.displayKind();
                text=(kind.isFake()?(kind==com.appliedmoremachines.adaptive.AdaptiveKind.REAL?(chinese?"造真中":"making real"):(chinese?"造假中":"counterfeiting")):(chinese?"运行中ing":"run"))
                        +".".repeat((int)(time/20%4));
                color=kind.isFake()?0xFFD5A9FF:0xFF55FF55;
            }
            default -> {
                var kind=machine.displayKind();
                text=switch(kind){case CUTTER -> chinese?"电路切片器":"circuit_cutter";case ASSEMBLER -> chinese?"水晶装配器":"crystal_assembler";
                    case ETCHER -> chinese?"电路蚀刻器":"circuit_etcher";case OVERLOAD -> chinese?"过载处理工厂":"overload_processing_factory";
                    case REACTION -> chinese?"反应仓":"reaction_chamber";case FAKE -> chinese?"完美造假核心":"perfect_fake_core";
                    case FLAWED_FAKE -> chinese?"瑕疵造假核心":"flawed_fake_core";case REAL -> chinese?"造真核心":"real_core";default -> chinese?"待机中":"standby";};
                color=switch(kind){case CUTTER,ASSEMBLER -> 0xFF55FF55;case ETCHER -> 0xFFAA44CC;case OVERLOAD -> 0xFFFF88CC;case REACTION -> 0xFF5599FF;default -> color;};
            }
        }
        String full="> "+text;Component component=Component.literal(full);if(bold)component=component.copy().withStyle(ChatFormatting.BOLD);
        if(font.width(component)>63){
            String marquee=full+"   ";int count=marquee.codePointCount(0,marquee.length());int step=(int)(time/8%(count+8));int offset=Math.max(0,step-8);
            int at=marquee.offsetByCodePoints(0,offset);String window=marquee.substring(at)+marquee.substring(0,at);
            component=Component.literal(font.plainSubstrByWidth(window,63));
        }
        pose.pushPose();pose.translate(.5,.5,.5);pose.mulPose(Axis.YP.rotationDegrees(180-state.getValue(AdaptiveCompactFactoryBlock.FACING).toYRot()));
        pose.translate(13.25/16-.5,12.25/16-.5,.0615-.5);pose.scale(-1f/96,-1f/96,1f/96);
        font.drawInBatch(component,0,0,color,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);pose.popPose();
    }
}
