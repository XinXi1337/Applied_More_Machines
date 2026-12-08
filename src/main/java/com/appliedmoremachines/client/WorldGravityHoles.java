package com.appliedmoremachines.client;

import com.appliedmoremachines.WorldInteractionBlock;
import com.appliedmoremachines.WorldInteractionBlockEntity;
import com.appliedmoremachines.world.WorldGravity;
import com.lumina.ae2_gvt.hole.GravityHoleBlockEntity;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.phys.Vec3;

public final class WorldGravityHoles {
    private static final Map<WorldInteractionBlockEntity, View> VIEWS = new WeakHashMap<>();
    private static final Map<GravityHoleBlockEntity, Point> DRAWING = new IdentityHashMap<>();

    public record Point(Vec3 center, float radius) {}
    private static final class View {
        int holes;
        GravityHoleBlockEntity black, white;
    }

    private WorldGravityHoles() {}

    static void queue(WorldInteractionBlockEntity machine, int holes) {
        VIEWS.computeIfAbsent(machine, ignored -> new View()).holes = holes;
    }

    public static void append(List<GravityHoleBlockEntity> holes) {
        DRAWING.clear();
        var level = Minecraft.getInstance().level;
        VIEWS.forEach((machine, view) -> {
            int mask = view.holes;
            view.holes = 0;
            if (mask == 0 || machine.isRemoved() || machine.getLevel() != level || machine.effectsDisabled()) return;
            var front = machine.getBlockState().getValue(WorldInteractionBlock.FACING);
            var right = front.getCounterClockWise();
            var center = machine.getBlockPos().getCenter().add(0, .06, 0);
            boolean paired = mask == (WorldGravity.BLACK | WorldGravity.WHITE);
            float radius = paired ? .075f : .108f;
            if ((mask & WorldGravity.BLACK) != 0) {
                if (view.black == null) view.black = proxy(machine, "black_hole");
                add(holes, view.black, center.add(right.getStepX() * (paired ? -.27 : 0), 0,
                        right.getStepZ() * (paired ? -.27 : 0)), radius);
            }
            if ((mask & WorldGravity.WHITE) != 0) {
                if (view.white == null) view.white = proxy(machine, "white_hole");
                add(holes, view.white, center.add(right.getStepX() * (paired ? .27 : 0), 0,
                        right.getStepZ() * (paired ? .27 : 0)), radius);
            }
        });
    }

    private static GravityHoleBlockEntity proxy(WorldInteractionBlockEntity machine, String name) {
        var block = WorldGravity.block(name).orElse(null);
        // Only the native renderer gets this proxy. It is not installed, loaded or ticked in the world.
        return block instanceof EntityBlock entity && entity.newBlockEntity(machine.getBlockPos(), block.defaultBlockState())
                instanceof GravityHoleBlockEntity hole ? hole : null;
    }

    private static void add(List<GravityHoleBlockEntity> holes, GravityHoleBlockEntity hole, Vec3 center, float radius) {
        if (hole == null) return;
        DRAWING.put(hole, new Point(center, radius));
        holes.add(hole);
    }

    public static Point point(GravityHoleBlockEntity hole) { return DRAWING.get(hole); }
    public static void clear() { DRAWING.clear(); }
}
