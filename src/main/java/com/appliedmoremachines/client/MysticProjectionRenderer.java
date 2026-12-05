package com.appliedmoremachines.client;

import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.ImmersiveTowerOperations;
import com.appliedmoremachines.EnergyHubOperations;
import com.appliedmoremachines.MultiblockDisplayBlockEntity;
import com.appliedmoremachines.MysticProjectionOperations;
import com.appliedmoremachines.structure.MysticProjectionFormation;
import com.appliedmoremachines.structure.ImmersiveTowerFormation;
import com.appliedmoremachines.structure.EnergyHubFormation;
import com.appliedmoremachines.structure.MysticProjectionStructure;
import com.appliedmoremachines.structure.MysticRitualAnimation;
import com.mojang.math.Axis;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

@EventBusSubscriber(modid = AppliedMoreMachines.MOD_ID, value = Dist.CLIENT)
public final class MysticProjectionRenderer {
    private static final ProjectionMeshCache MESHES = new ProjectionMeshCache();
    private static ClientLevel cachedLevel;
    private static long checkedAt = Long.MIN_VALUE;
    private static List<MultiblockDisplayBlockEntity> ritualControllers = List.of();

    private MysticProjectionRenderer() {}

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() == cachedLevel) reset();
    }

    private static void reset() {
        MESHES.clear();
        cachedLevel = null;
        checkedAt = Long.MIN_VALUE;
        ritualControllers = List.of();
        MysticOccultismPreview.clearMeshes();
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
        var minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        var player = minecraft.player;
        if (level == null || player == null) {
            if (cachedLevel != null) reset();
            return;
        }
        if (cachedLevel != level) reset();
        long now = level.getGameTime();
        if (checkedAt == Long.MIN_VALUE || now < checkedAt || now - checkedAt >= 10) {
            cachedLevel = level;
            checkedAt = now;
            var formations = new LinkedHashSet<MysticProjectionFormation>();
            var energyHubs = new LinkedHashSet<EnergyHubFormation>();
            var towers = new LinkedHashSet<ImmersiveTowerFormation>();
            var ritual = new ArrayList<MultiblockDisplayBlockEntity>();
            boolean occultism = MysticOccultismPreview.available();
            int cx = player.blockPosition().getX() >> 4;
            int cz = player.blockPosition().getZ() >> 4;
            for (int x = cx - 4; x <= cx + 4; x++) for (int z = cz - 4; z <= cz + 4; z++) {
                var chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (var entity : chunk.getBlockEntities().values()) {
                    if (!(entity instanceof MultiblockDisplayBlockEntity display)) continue;
                    if (occultism && display.displayWallFront() != null) ritual.add(display);
                    if (display.projectionEnabled() && display.getBlockPos().distToCenterSqr(player.position()) <= 64 * 64) {
                        if (display.immersiveTowerSelected() || display.role() == MultiblockDisplayBlockEntity.Role.IMMERSIVE_TOWER_CONTROLLER)
                            towers.add(ImmersiveTowerOperations.placement(display));
                        else if (display.energyHubSelected() || display.role() == MultiblockDisplayBlockEntity.Role.ENERGY_HUB_CONTROLLER)
                            energyHubs.add(EnergyHubOperations.placement(display));
                        else formations.add(MysticProjectionOperations.placement(display));
                    }
                }
            }
            ritualControllers = List.copyOf(ritual);
            var ghosts = new LinkedHashMap<BlockPos, ProjectionMeshCache.Ghost>();
            if (!formations.isEmpty()) for (var formation : formations) {
                for (var cell : MysticProjectionStructure.definition().cells()) {
                    BlockPos pos = cell.position(formation.origin(), formation.rotation());
                    if (!level.hasChunkAt(pos)) continue;
                    var actual = level.getBlockState(pos);
                    if (!cell.matches(actual)) ghosts.putIfAbsent(pos,
                            new ProjectionMeshCache.Ghost(pos, cell.placementState(formation.rotation()), !actual.isAir()));
                }
            }
            if (!energyHubs.isEmpty()) for (var formation : energyHubs) {
                for (var cell : EnergyHubFormation.definition().cells()) {
                    var pos = formation.position(cell.offset());
                    if (!level.hasChunkAt(pos)) continue;
                    var actual = level.getBlockState(pos);
                    var expected = cell.placementState(formation.rotation());
                    if (!actual.is(expected.getBlock()) || cell.state().is(com.appliedmoremachines.ModBlocks.AE_MULTIBLOCK_DISPLAY.get())
                            && actual != expected) ghosts.putIfAbsent(pos,
                            new ProjectionMeshCache.Ghost(pos, expected, !actual.isAir()));
                }
            }
            for (var tower : towers) {
                for (var cell : ImmersiveTowerFormation.definition().cells()) {
                    var pos = tower.position(cell.offset());
                    if (!level.hasChunkAt(pos)) continue;
                    var actual = level.getBlockState(pos);
                    var expected = cell.placementState(tower.rotation());
                    if (actual != expected) ghosts.putIfAbsent(pos,
                            new ProjectionMeshCache.Ghost(pos, expected, !actual.isAir()));
                }
            }
            MESHES.update(ghosts.values());
        }
        MESHES.render(event);
        renderRituals(minecraft, level, event);
    }

    private static void renderRituals(Minecraft minecraft, ClientLevel level, RenderLevelStageEvent event) {
        if (ritualControllers.isEmpty()) return;
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        var buffers = minecraft.renderBuffers().bufferSource();
        double time = level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        boolean drew = false;
        var beams = new ArrayList<MysticProjectionBeam>();
        for (var controller : ritualControllers) {
            var front = controller.displayWallFront();
            if (front == null || controller.effectsDisabled() || controller.isRemoved()
                    || !level.hasChunkAt(controller.getBlockPos()) || level.getBlockEntity(controller.getBlockPos()) != controller) continue;
            var formation = MysticProjectionFormation.at(controller.getBlockPos(), front, MysticProjectionFormation.BUILD_ANCHOR);
            var marks = MysticProjectionStructure.definition().markers();
            var start = Vec3.atCenterOf(formation.at(marks.magma()));
            var end = Vec3.atCenterOf(formation.at(marks.whiteWool()));
            if (!level.hasChunkAt(BlockPos.containing(start)) || start.distanceToSqr(camera) > 96 * 96) continue;
            var id = controller.clientRitual();
            if (id == null && !MultiblockDisplayBlockEntity.RITUAL_TECH_TEST) continue;
            var mesh = MultiblockDisplayBlockEntity.RITUAL_TECH_TEST ? MysticOccultismPreview.currentMesh() : MysticOccultismPreview.mesh(id);
            if (mesh == null) continue;
            var frame = MultiblockDisplayBlockEntity.RITUAL_TECH_TEST
                    ? MysticRitualAnimation.at(time - controller.ritualAnimationStart(), mesh.smallScale())
                    : MysticRitualAnimation.work(time, id, controller.clientRitualStart(), controller.clientRitualEnd(), mesh.smallScale());
            if (!frame.visible()) continue;
            var place = frame.center(start, end);
            var beam = MysticProjectionBeam.forFrame(start, place, mesh.bounds(), frame.scale(), mesh.smallScale());
            if (beam != null && event.getFrustum().isVisible(beam.bounds())) beams.add(beam);
            double radius = frame.scale() * Math.max(mesh.bounds().getXsize(), mesh.bounds().getZsize()) / 2;
            double halfHeight = frame.scale() * mesh.bounds().getYsize() / 2;
            if (!event.getFrustum().isVisible(new AABB(place.x - radius, place.y - halfHeight, place.z - radius,
                    place.x + radius, place.y + halfHeight, place.z + radius))) continue;
            pose.pushPose();
            try {
                pose.translate(place.x - camera.x, place.y - camera.y, place.z - camera.z);
                pose.mulPose(Axis.YP.rotationDegrees(-90 * formation.rotation().ordinal()));
                pose.scale(frame.scale(), frame.scale(), frame.scale());
                var center = mesh.center();
                pose.translate(-center.x, -center.y, -center.z);
                MysticOccultismPreview.render(mesh, pose.last(), buffers);
                drew = true;
            } finally {
                pose.popPose();
            }
        }
        if (drew) buffers.endBatch(Sheets.cutoutBlockSheet());
        if (!beams.isEmpty()) {
            var type = RenderType.dragonRays();
            var vertices = buffers.getBuffer(type);
            for (var beam : beams) {
                var source = beam.source();
                pose.pushPose();
                try {
                    pose.translate(source.x - camera.x, source.y - camera.y, source.z - camera.z);
                    beam.render(pose.last(), vertices);
                } finally {
                    pose.popPose();
                }
            }
            buffers.endBatch(type);
        }
    }
}
