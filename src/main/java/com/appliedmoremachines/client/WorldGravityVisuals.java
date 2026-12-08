package com.appliedmoremachines.client;

import com.appliedmoremachines.WorldInteractionBlockEntity;
import com.appliedmoremachines.world.WorldGravity;
import com.appliedmoremachines.world.WorldGravity.Operation;
import com.appliedmoremachines.world.WorldRecipes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.math.Axis;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.Block;

final class WorldGravityVisuals {
    private static final WeakHashMap<WorldInteractionBlockEntity, Long> BURSTS = new WeakHashMap<>();
    private static final float CUBE = .23f;
    private WorldGravityVisuals() {}

    static void draw(WorldInteractionBlockEntity machine, float partial, float time, PoseStack pose,
                     MultiBufferSource buffers, int light, int overlay) {
        var mc = Minecraft.getInstance();
        if (machine.showsGravitonCollector()) {
            var item = WorldGravity.item("graviton_collector");
            if (!item.isEmpty()) {
                pose.pushPose();
                pose.translate(.77, .405, .22);
                pose.scale(.24f, .24f, .24f);
                mc.getItemRenderer().renderStatic(item, ItemDisplayContext.NONE, light, overlay, pose, buffers,
                        machine.getLevel(), 0);
                pose.popPose();
            }
        }

        float age = machine.paradoxAge(partial);
        boolean finishing = age < WorldGravity.BREAK_TICKS + WorldGravity.RESET_TICKS;
        boolean restored = machine.displayKind() == null
                && age < WorldGravity.BREAK_TICKS + WorldGravity.RESET_TICKS + WorldGravity.RESTORED_TICKS;
        var current = machine.animating() ? machine.gravityOperation() : Operation.NONE;
        var visual = finishing || restored ? Operation.PARADOX : machine.gravityEffect().holes != 0
                && machine.lastEffect() == WorldRecipes.Kind.EXPLOSION && machine.effectAge(partial) < 10
                ? machine.gravityEffect() : current;
        if (visual.holes != 0) WorldGravityHoles.queue(machine, visual.holes);
        if (visual != Operation.PARADOX || finishing && age >= WorldGravity.BREAK_TICKS) return;

        Block block = finishing ? WorldGravity.block("almost_flawless_budding_paradox").orElse(null)
                : Block.byItem(WorldRecipes.item("ae2:fluix_block").getItem());
        if (block == null) return;
        var state = block.defaultBlockState();
        pose.pushPose();
        pose.translate(.5 - CUBE / 2, .435, .5 - CUBE / 2);
        pose.scale(CUBE, CUBE, CUBE);
        var renderer = mc.getBlockRenderer();
        renderer.renderSingleBlock(state, pose, buffers, light, overlay);
        if (finishing) {
            int stage = Math.clamp((int) age, 0, ModelBakery.DESTROY_TYPES.size() - 1);
            var crack = new SheetedDecalTextureGenerator(buffers.getBuffer(ModelBakery.DESTROY_TYPES.get(stage)), pose.last(), 1f);
            renderer.renderBreakingTexture(state, machine.getBlockPos(), machine.getLevel(), pose, crack);
        }
        pose.popPose();
        if (finishing) return;

        var seed = WorldGravity.item("paradox_crystal_seed");
        if (!seed.isEmpty()) {
            pose.pushPose();
            pose.translate(.5, .71 + .025 * Math.sin(time * .16), .5);
            pose.mulPose(Axis.YP.rotationDegrees(time * 5));
            pose.scale(.32f, .32f, .32f);
            mc.getItemRenderer().renderStatic(seed, ItemDisplayContext.GROUND, light, overlay, pose, buffers,
                    machine.getLevel(), 0);
            pose.popPose();
        }
    }

    static void tick(WorldInteractionBlockEntity machine) {
        if (machine.effectsDisabled() || !(machine.getLevel() instanceof ClientLevel level)) return;
        int age = (int) machine.paradoxAge(0);
        if (age < WorldGravity.BREAK_TICKS || age >= WorldGravity.BREAK_TICKS + WorldGravity.RESET_TICKS) return;
        long completed = level.getGameTime() - age;
        if (Long.valueOf(completed).equals(BURSTS.put(machine, completed))) return;
        WorldGravity.block("almost_flawless_budding_paradox").ifPresent(block -> {
            var pos = machine.getBlockPos();
            var engine = Minecraft.getInstance().particleEngine;
            for (int i = 0; i < 16; i++) {
                double x = (level.random.nextDouble() - .5) * CUBE;
                double y = (level.random.nextDouble() - .5) * CUBE;
                double z = (level.random.nextDouble() - .5) * CUBE;
                engine.add(new TerrainParticle(level, pos.getX() + .5 + x, pos.getY() + .55 + y,
                        pos.getZ() + .5 + z, x * .6, y * .6, z * .6, block.defaultBlockState(), pos).scale(.45f));
            }
        });
    }
}
