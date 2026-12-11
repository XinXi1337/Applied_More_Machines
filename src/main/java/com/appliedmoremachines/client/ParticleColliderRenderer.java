package com.appliedmoremachines.client;

import com.appliedmoremachines.ColliderCycle;
import com.appliedmoremachines.ParticleColliderBlock;
import com.appliedmoremachines.ParticleColliderBlockEntity;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class ParticleColliderRenderer implements BlockEntityRenderer<ParticleColliderBlockEntity> {
    private static final ResourceLocation GEOMETRY=ResourceLocation.parse("ae2mm:models/block/ae_particle_collider/collider_visuals.json");
    private static final String BASE="ae2mm:textures/block/ae_oritech/ae_particle_collider/";
    private static final ResourceLocation ORB=ResourceLocation.parse(BASE+"orb.png"), FLOW=ResourceLocation.parse(BASE+"collider_flow.png");
    private static final ResourceLocation RAY=ResourceLocation.parse(BASE+"collider_ray.png");
    private static final Vec3 UPPER=new Vec3(17.28,19.28,8).scale(1D/16), LOWER=new Vec3(-1.28,.72,8).scale(1D/16);
    private static final Vec3 CORE=new Vec3(.5,.65,.5);
    private static final Vec3 LOWER_MOUTH=LOWER.add(-.0625,-.0625,0);
    private static final Vec3 LOWER_EXIT_CONTROL=LOWER_MOUTH.add(LOWER_MOUTH.subtract(LOWER).scale(2.5));
    private record Point(Vec3 xyz,float u,float v) { }
    private record Model(List<Point[]> sphere,List<Vec3> path,int lowerEntry) { }
    private final ItemRenderer items;
    private Model model;

    public ParticleColliderRenderer(BlockEntityRendererProvider.Context ctx) { items=ctx.getItemRenderer(); }

    @Override public AABB getRenderBoundingBox(ParticleColliderBlockEntity machine) {
        var p=machine.getBlockPos();
        return new AABB(p.getX()-1,p.getY()-1,p.getZ()-1,p.getX()+2,p.getY()+2,p.getZ()+2);
    }

    @Override public void render(ParticleColliderBlockEntity machine,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        if (!ParticleColliderBlock.isCore(machine.getBlockState()) || machine.getLevel()==null) return;
        if (model==null) model=load();
        if (model.path.isEmpty()) return;
        long now=machine.getLevel().getGameTime();
        int duration=machine.duration();
        float elapsed=machine.started()<0?-1:Math.clamp(now-machine.started()+partial,0,duration);
        float cooldown=machine.cooledUntil()==0?0:Math.max(0,machine.cooledUntil()-now-partial);
        float alpha=ColliderCycle.opacity(Math.max(elapsed,0),elapsed>=0?duration:0,cooldown);
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YN.rotationDegrees(switch(machine.getBlockState().getValue(ParticleColliderBlock.FACING)) {
            case EAST->90; case SOUTH->180; case WEST->270; default->0;
        }));
        pose.translate(-.5,0,-.5);
        if (cooldown<=0) {
            var a=elapsed<0?UPPER:UPPER.lerp(CORE,Math.clamp((elapsed-duration*.5)/10D,0,1));
            renderItem(machine,0,a,pose,buffers,light,overlay);
            if (elapsed<ColliderCycle.THIRD) {
                var b=elapsed<ColliderCycle.LOAD?loadPosition(elapsed,model.path.get(model.lowerEntry))
                        :at(model,ColliderCycle.lapPosition(elapsed));
                renderItem(machine,1,b,pose,buffers,light,overlay);
            }
        }
        if (elapsed>=ColliderCycle.THIRD) {
            var out=buffers.getBuffer(RenderType.entityTranslucentEmissive(RAY));
            if (elapsed<duration-ColliderCycle.IMPACT) {
                var path=model.path;
                for (int i=1;i<path.size();i++) ray(out,pose.last(),path.get(i-1),path.get(i),.016,208);
            } else {
                float t=Math.clamp((elapsed-duration+ColliderCycle.IMPACT)/ColliderCycle.IMPACT,0,1);
                ray(out,pose.last(),LOWER_MOUTH,impactTip(t),.035,255);
            }
        }
        var shell=buffers.getBuffer(machine.online()?RenderType.entityTranslucentEmissive(FLOW):RenderType.entityTranslucent(ORB));
        int frame=machine.online()?(int)Math.floorMod(now/2,16):0;
        for (var face:model.sphere) {
            var normal=face[1].xyz.subtract(face[0].xyz).cross(face[3].xyz.subtract(face[0].xyz)).normalize();
            for (var p:face) {
                float v=machine.online()?(frame+.015625F+p.v*.96875F)/16:p.v;
                vertex(shell,pose.last(),p.xyz,p.u,v,(int)(alpha*255),machine.online()?LightTexture.FULL_BRIGHT:light,normal);
            }
        }
        pose.popPose();
    }

    private static Vec3 impactTip(float progress) { return LOWER_MOUTH.lerp(CORE,progress); }

    private static Vec3 loadPosition(double elapsed,Vec3 entry) {
        double progress=Math.clamp(elapsed/ColliderCycle.LOAD,0,1);
        double exit=1D/6;
        if (progress<=exit) return LOWER.lerp(LOWER_MOUTH,progress/exit);
        double t=(progress-exit)/(1-exit);
        // Follow the guide axis out of the bore before bending toward the base track.
        return LOWER_MOUTH.lerp(LOWER_EXIT_CONTROL,t).lerp(LOWER_EXIT_CONTROL.lerp(entry,t),t);
    }

    private static int lowerEntry(List<Vec3> path) {
        int closest=0;
        for (int i=1;i<path.size()-1;i++) {
            if (path.get(i).distanceToSqr(LOWER_MOUTH)<path.get(closest).distanceToSqr(LOWER_MOUTH)) closest=i;
        }
        return closest;
    }

    private static Vec3 at(Model model,double lap) {
        int segments=model.path.size()-1;
        double i=(lap-Math.floor(lap))*segments+model.lowerEntry;
        int segment=(int)i%segments;
        return model.path.get(segment).lerp(model.path.get(segment+1),i-(int)i);
    }

    private void renderItem(ParticleColliderBlockEntity machine,int slot,Vec3 p,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        ItemStack stack=machine.model(slot);
        if (stack.isEmpty()) return;
        pose.pushPose(); pose.translate(p.x,p.y,p.z); pose.scale(.38F,.38F,.38F);
        items.renderStatic(stack,ItemDisplayContext.FIXED,light,overlay,pose,buffers,machine.getLevel(),slot);
        pose.popPose();
    }

    private static void ray(VertexConsumer out,PoseStack.Pose pose,Vec3 a,Vec3 b,double width,int alpha) {
        var axis=b.subtract(a).normalize();
        if (axis.lengthSqr()<.000001) return;
        var across=axis.cross(Math.abs(axis.y)>.95?new Vec3(1,0,0):new Vec3(0,1,0)).normalize();
        for (var normal:List.of(across,axis.cross(across))) {
            var w=normal.scale(width);
            vertex(out,pose,a.add(w),.5F,.5F,alpha,LightTexture.FULL_BRIGHT,normal);
            vertex(out,pose,b.add(w),.5F,.5F,alpha,LightTexture.FULL_BRIGHT,normal);
            vertex(out,pose,b.subtract(w),.5F,.5F,alpha,LightTexture.FULL_BRIGHT,normal);
            vertex(out,pose,a.subtract(w),.5F,.5F,alpha,LightTexture.FULL_BRIGHT,normal);
        }
    }

    private static void vertex(VertexConsumer out,PoseStack.Pose pose,Vec3 p,float u,float v,int alpha,int light,Vec3 normal) {
        out.addVertex(pose,(float)p.x,(float)p.y,(float)p.z).setColor(255,255,255,alpha).setUv(u,v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,(float)normal.x,(float)normal.y,(float)normal.z);
    }

    private static Vec3 xyz(JsonArray a) { return new Vec3(a.get(0).getAsDouble(),a.get(1).getAsDouble(),a.get(2).getAsDouble()); }
    private static Model load() {
        try (var in=Minecraft.getInstance().getResourceManager().getResourceOrThrow(GEOMETRY).open();
                var reader=new InputStreamReader(in,StandardCharsets.UTF_8)) {
            var data=JsonParser.parseReader(reader).getAsJsonObject();
            var shell=new ArrayList<Point[]>(); var path=new ArrayList<Vec3>();
            for (var face:data.getAsJsonArray("sphere")) {
                var quad=new Point[4]; int i=0;
                for (var p:face.getAsJsonArray()) {
                    var a=p.getAsJsonArray(); quad[i++]=new Point(xyz(a),a.get(3).getAsFloat(),a.get(4).getAsFloat());
                }
                shell.add(quad);
            }
            for (var p:data.getAsJsonArray("path")) path.add(xyz(p.getAsJsonArray()));
            return new Model(List.copyOf(shell),List.copyOf(path),lowerEntry(path));
        } catch (RuntimeException | java.io.IOException bad) {
            com.appliedmoremachines.AppliedMoreMachines.LOGGER.warn("Cannot load particle collider effects geometry",bad);
            return new Model(List.of(),List.of(),0);
        }
    }
}
