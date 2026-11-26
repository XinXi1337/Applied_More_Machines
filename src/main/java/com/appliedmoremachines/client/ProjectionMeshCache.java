package com.appliedmoremachines.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** Draw stable section meshes and incrementally replace only sections that have changed. */
final class ProjectionMeshCache {
    private static final int REBUILD_CELLS_PER_FRAME = 512;
    private static volatile int resourceGeneration;
    private int generation = -1;
    private final Map<Long, Section> sections = new HashMap<>();

    record Ghost(BlockPos pos, BlockState state, boolean conflict) {}

    static void modelsReloaded() { resourceGeneration++; }

    void clear() {
        sections.values().forEach(Section::close);
        sections.clear();
    }

    void update(Iterable<Ghost> cells) {
        var next = new LinkedHashMap<Long, List<Ghost>>();
        for (Ghost cell : cells) {
            next.computeIfAbsent(SectionPos.asLong(cell.pos()), key -> new ArrayList<>()).add(cell);
        }
        sections.entrySet().removeIf(entry -> {
            if (next.containsKey(entry.getKey())) return false;
            entry.getValue().close();
            return true;
        });
        next.forEach((key, ghosts) -> sections.computeIfAbsent(key, Section::new).wanted = List.copyOf(ghosts));
    }

    void render(RenderLevelStageEvent event) {
        if (generation != resourceGeneration) {
            generation = resourceGeneration;
            sections.values().forEach(Section::close);
        }
        if (sections.isEmpty()) return;
        var camera = event.getCamera().getPosition();
        List<Section> visible = sections.values().stream()
                .filter(section -> event.getFrustum().isVisible(section.bounds))
                .sorted(Comparator.comparingDouble(section -> section.bounds.getCenter().distanceToSqr(camera)))
                .toList();
        int budget = REBUILD_CELLS_PER_FRAME;
        for (Section section : visible) {
            if (!section.wanted.equals(section.built)) budget -= section.rebuild(budget);
            if (budget <= 0) break;
        }
        draw(event, visible.reversed(), RenderType.translucent(), false);
        draw(event, visible.reversed(), RenderType.lines(), true);
    }

    private static void draw(RenderLevelStageEvent event, List<Section> sections, RenderType type, boolean outlines) {
        if (sections.isEmpty()) return;
        var camera = event.getCamera().getPosition();
        // Direct VBO draws do not inherit the world camera transform from BufferUploader.
        var modelView = event.getModelViewMatrix();
        type.setupRenderState();
        try {
            var shader = RenderSystem.getShader();
            if (shader == null) return;
            var matrix = new Matrix4f();
            for (Section section : sections) {
                VertexBuffer buffer = outlines ? section.lines : section.models;
                if (buffer == null) continue;
                sectionModelView(matrix, modelView, section.origin, camera);
                buffer.bind();
                buffer.drawWithShader(matrix, event.getProjectionMatrix(), shader);
            }
        } finally {
            VertexBuffer.unbind();
            type.clearRenderState();
        }
    }

    static void sectionModelView(Matrix4f result, Matrix4fc worldView, BlockPos origin, Vec3 camera) {
        result.set(worldView).translate((float) (origin.getX() - camera.x),
                (float) (origin.getY() - camera.y), (float) (origin.getZ() - camera.z));
    }

    private static final class Section {
        final BlockPos origin;
        final AABB bounds;
        List<Ghost> wanted = List.of(), built = List.of(), building = List.of();
        VertexBuffer models, lines;
        ByteBufferBuilder modelBytes, lineBytes;
        BufferBuilder modelBuilder, lineBuilder;
        int cursor;

        Section(long key) {
            origin = SectionPos.of(key).origin();
            bounds = new AABB(origin.getX(), origin.getY(), origin.getZ(),
                    origin.getX() + 16, origin.getY() + 16, origin.getZ() + 16).inflate(1);
        }

        int rebuild(int limit) {
            if (modelBytes == null) {
                building = wanted;
                modelBytes = new ByteBufferBuilder(32_768);
                lineBytes = new ByteBufferBuilder(32_768);
                var modelsType = RenderType.translucent();
                var linesType = RenderType.lines();
                modelBuilder = new BufferBuilder(modelBytes, modelsType.mode(), modelsType.format());
                lineBuilder = new BufferBuilder(lineBytes, linesType.mode(), linesType.format());
                cursor = 0;
            }
            var pose = new PoseStack();
            var renderer = Minecraft.getInstance().getBlockRenderer();
            int count = Math.min(limit, building.size() - cursor);
            int stop = cursor + count;
            for (; cursor < stop; cursor++) {
                Ghost ghost = building.get(cursor);
                BlockPos local = ghost.pos().subtract(origin);
                if (ghost.state().getRenderShape() == RenderShape.MODEL) {
                    pose.pushPose();
                    pose.translate(local.getX(), local.getY(), local.getZ());
                    var tinted = new Tint(modelBuilder, ghost.conflict());
                    renderer.renderSingleBlock(ghost.state(), pose, ignored -> tinted,
                            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, RenderType.translucent());
                    pose.popPose();
                }
                // Missing shapes already have a model. Keep outlines for conflicts and optional empty slots.
                if (ghost.conflict() || ghost.state().isAir()) {
                    LevelRenderer.renderLineBox(pose, lineBuilder, new AABB(local).inflate(0.004),
                            ghost.conflict() ? 1.0F : 0.12F, ghost.conflict() ? 0.08F : 0.48F,
                            ghost.conflict() ? 0.08F : 0.82F, ghost.conflict() ? 1.0F : 0.55F);
                }
            }
            if (cursor == building.size()) {
                if (models != null) models.close();
                if (lines != null) lines.close();
                models = upload(modelBuilder);
                lines = upload(lineBuilder);
                built = building;
                releaseBuilders();
            }
            return count;
        }

        private static VertexBuffer upload(BufferBuilder builder) {
            var mesh = builder.build();
            if (mesh == null) return null;
            var buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            try {
                buffer.bind();
                buffer.upload(mesh);
                return buffer;
            } catch (RuntimeException failure) {
                buffer.close();
                throw failure;
            } finally {
                VertexBuffer.unbind();
            }
        }

        private void releaseBuilders() {
            if (modelBytes != null) modelBytes.close();
            if (lineBytes != null) lineBytes.close();
            modelBytes = lineBytes = null;
            modelBuilder = lineBuilder = null;
        }

        void close() {
            if (models != null) models.close();
            if (lines != null) lines.close();
            models = lines = null;
            built = building = List.of();
            releaseBuilders();
        }
    }

    private static final class Tint extends VertexConsumerWrapper {
        private final boolean conflict;

        Tint(VertexConsumer parent, boolean conflict) {
            super(parent);
            this.conflict = conflict;
        }

        @Override public VertexConsumer setColor(int r, int g, int b, int a) {
            parent.setColor((int) (r * (conflict ? 1.0F : 0.42F)), (int) (g * (conflict ? 0.16F : 0.72F)),
                    (int) (b * (conflict ? 0.16F : 1.0F)), (int) (a * 0.64F));
            return this;
        }
    }
}
