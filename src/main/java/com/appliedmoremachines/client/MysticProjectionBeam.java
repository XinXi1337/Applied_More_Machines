package com.appliedmoremachines.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

record MysticProjectionBeam(Vec3 source, Vec3 target, double radius, float strength) {
    private static final double[] RAY_WIDTHS = {1, .64, .84, .46};
    private static final double ROOT_RADIUS = .035;
    private static final float NEAR = .16f;

    static MysticProjectionBeam forFrame(Vec3 source, Vec3 projectionCenter, AABB modelBounds,
            float scale, float smallScale) {
        double bottom = projectionCenter.y - modelBounds.getYsize() * scale / 2;
        if (bottom <= source.y + .01 || scale <= 0) return null;
        double radius = Math.max(ROOT_RADIUS, Math.min(modelBounds.getXsize(), modelBounds.getZsize()) * scale * .38);
        return new MysticProjectionBeam(source, new Vec3(projectionCenter.x, bottom, projectionCenter.z),
                radius, Math.clamp(scale / smallScale, 0, 1));
    }

    AABB bounds() { return new AABB(source, target).inflate(radius, .02, radius); }

    void render(PoseStack.Pose pose, VertexConsumer out) {
        emit((x, y, z, color) -> out.addVertex(pose, x, y, z).setColor(color));
    }

    @FunctionalInterface
    interface VertexSink { void vertex(float x, float y, float z, int color); }

    void emit(VertexSink out) {
        var axis = target.subtract(source);
        for (int i = 0; i < RAY_WIDTHS.length; i++) {
            double angle = (i + .25) * Math.PI / RAY_WIDTHS.length;
            double dx = Math.cos(angle), dz = Math.sin(angle);
            double width = radius * RAY_WIDTHS[i];
            int origin = tint(0xa0dcff, i == 0 ? 99 : 65);
            int near = tint(0x38a7ff, i == 0 ? 43 : 30);
            int tip = tint(0x2687f5, i == 0 ? 21 : 14);
            for (int side = -1; side <= 1; side += 2) {
                double edgeX = dx * side, edgeZ = dz * side;
                ribbon(out, axis, edgeX, edgeZ, 0, NEAR, ROOT_RADIUS,
                        ROOT_RADIUS + (width - ROOT_RADIUS) * NEAR, origin, near);
                ribbon(out, axis, edgeX, edgeZ, NEAR, 1, ROOT_RADIUS + (width - ROOT_RADIUS) * NEAR, width, near, tip);
            }
        }
    }

    private int tint(int rgb, int alpha) { return rgb | Math.round(alpha * strength) << 24; }

    private static void ribbon(VertexSink out, Vec3 axis, double dx, double dz, float start, float end,
            double startWidth, double endWidth, int startColor, int endColor) {
        var a = axis.scale(start);
        var b = a.add(dx * startWidth, 0, dz * startWidth);
        var c = axis.scale(end);
        var d = c.add(dx * endWidth, 0, dz * endWidth);
        int startEdge = startColor & 0xffffff, endEdge = endColor & 0xffffff;
        // Dragon-ray geometry is culled, so each ribbon has both windings.
        triangle(out, a, startColor, b, startEdge, d, endEdge);
        triangle(out, a, startColor, d, endEdge, c, endColor);
    }

    private static void triangle(VertexSink out, Vec3 a, int colorA, Vec3 b, int colorB, Vec3 c, int colorC) {
        vertex(out, a, colorA);
        vertex(out, b, colorB);
        vertex(out, c, colorC);
        vertex(out, c, colorC);
        vertex(out, b, colorB);
        vertex(out, a, colorA);
    }

    private static void vertex(VertexSink out, Vec3 point, int color) {
        out.vertex((float) point.x, (float) point.y, (float) point.z, color);
    }
}
