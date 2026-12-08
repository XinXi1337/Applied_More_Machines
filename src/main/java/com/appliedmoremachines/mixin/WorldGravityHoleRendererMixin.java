package com.appliedmoremachines.mixin;

import com.appliedmoremachines.client.WorldGravityHoles;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.lumina.ae2_gvt.hole.GravityHoleBlockEntity;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.lumina.ae2_gvt.client.HoleRenderer", remap = false)
public abstract class WorldGravityHoleRendererMixin {
    @Inject(method = "draw", at = @At(value = "FIELD", target = "Lcom/lumina/ae2_gvt/client/SceneSnapshot;BUFFERS:Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;"))
    private static void amm$appendChamberHoles(CallbackInfo ci, @Local(index = 5) List<GravityHoleBlockEntity> holes) {
        WorldGravityHoles.append(holes);
    }

    @Inject(method = "centre", at = @At("HEAD"), cancellable = true)
    private static void amm$chamberCentre(GravityHoleBlockEntity hole, CallbackInfoReturnable<Vec3> cir) {
        var point = WorldGravityHoles.point(hole);
        if (point != null) cir.setReturnValue(point.center());
    }

    @Inject(method = "draw", at = @At(value = "INVOKE", target = "Lcom/lumina/ae2_gvt/client/HoleRenderer;centre(Lcom/lumina/ae2_gvt/hole/GravityHoleBlockEntity;)Lnet/minecraft/world/phys/Vec3;", ordinal = 1, shift = At.Shift.AFTER))
    private static void amm$chamberRadius(CallbackInfo ci, @Local(index = 14) GravityHoleBlockEntity hole,
                                          @Local(index = 12) LocalFloatRef radius) {
        var point = WorldGravityHoles.point(hole);
        radius.set(point == null ? .35f : point.radius());
    }

    @WrapWithCondition(method = "draw", at = @At(value = "INVOKE",
            target = "Lcom/lumina/ae2_gvt/client/HoleRipples;ambient(Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/world/phys/Vec3;Lcom/lumina/ae2_gvt/hole/GravityHoleBlockEntity;DLorg/joml/Vector3f;Lorg/joml/Vector3f;)V"))
    private static boolean amm$onlyWorldRipples(MultiBufferSource.BufferSource buffers, Vec3 camera,
                                               GravityHoleBlockEntity hole, double time, Vector3f right, Vector3f up) {
        return WorldGravityHoles.point(hole) == null;
    }

    @Inject(method = "draw", at = @At("RETURN"))
    private static void amm$clearChamberHoles(CallbackInfo ci) {
        WorldGravityHoles.clear();
    }
}
