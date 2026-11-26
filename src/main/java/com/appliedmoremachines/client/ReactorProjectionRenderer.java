package com.appliedmoremachines.client;

import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.ReactorComponentBlock;
import com.appliedmoremachines.ReactorControllerBlockEntity;
import com.appliedmoremachines.reactor.ReactorFormation;
import com.appliedmoremachines.reactor.ReactorStructure;
import com.appliedmoremachines.reactor.ReactorStructures;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Client snapshot for the reactor's section-cached hologram. */
@EventBusSubscriber(modid = AppliedMoreMachines.MOD_ID, value = Dist.CLIENT)
public final class ReactorProjectionRenderer {
    private static final ProjectionMeshCache MESHES = new ProjectionMeshCache();
    private static ClientLevel cachedLevel;
    private static long checkedAt = Long.MIN_VALUE;

    private ReactorProjectionRenderer() {}

    @SubscribeEvent public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() == cachedLevel) {
            cachedLevel = null;
            checkedAt = Long.MIN_VALUE;
            MESHES.clear();
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null || !ReactorStructures.enabled()) {
            MESHES.clear();
            cachedLevel = null;
            return;
        }
        if (cachedLevel != level || checkedAt == Long.MIN_VALUE || level.getGameTime() - checkedAt >= 10) {
            if (cachedLevel != level) MESHES.clear();
            cachedLevel = level;
            checkedAt = level.getGameTime();
            MESHES.update(findProjections(level));
        }
        MESHES.render(event);
    }

    private static List<ProjectionMeshCache.Ghost> findProjections(ClientLevel level) {
        LinkedHashSet<ReactorFormation> formations = new LinkedHashSet<>();
        int cx = Minecraft.getInstance().player.blockPosition().getX() >> 4;
        int cz = Minecraft.getInstance().player.blockPosition().getZ() >> 4;
        for (int x = cx - 3; x <= cx + 3; x++) {
            for (int z = cz - 3; z <= cz + 3; z++) {
                var chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (var entity : chunk.getBlockEntities().values()) {
                    if (!(entity instanceof ReactorControllerBlockEntity controller)
                            || !controller.projectionEnabled()
                            || entity.getBlockPos().distToCenterSqr(Minecraft.getInstance().player.position()) > 64 * 64) {
                        continue;
                    }
                    ReactorFormation formation = controller.formation();
                    if (formation == null) {
                        formation = ReactorStructures.prospective(
                                ReactorStructures.view(level),
                                controller.getBlockState().getValue(ReactorComponentBlock.FACING),
                                controller.getBlockPos());
                    }
                    formations.add(formation);
                }
            }
        }

        Map<BlockPos, ProjectionMeshCache.Ghost> states = new LinkedHashMap<>();
        var structure = ReactorStructure.definition();
        var view = ReactorStructures.view(level);
        for (ReactorFormation formation : formations) {
            for (ReactorStructure.Cell cell : structure.cells()) {
                BlockPos pos = formation.position(cell.offset());
                if (!view.loaded(pos) || cell.block().equals(view.block(pos))) continue;
                states.putIfAbsent(pos, new ProjectionMeshCache.Ghost(pos,
                        structure.state(cell, formation.quarterTurns()), !level.getBlockState(pos).isAir()));
            }
        }
        return new ArrayList<>(states.values());
    }
}
