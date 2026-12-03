package com.appliedmoremachines.client;

import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.structure.MysticRitualAnimation;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;

final class MysticOccultismPreview {
    private static final ResourceLocation RITUAL = ResourceLocation.parse("occultism:contact_eldritch_spirit");
    private static final ResourceLocation OTHERSTONE = ResourceLocation.parse("occultism:otherstone");
    private static final ResourceLocation OTHERROCK = ResourceLocation.parse("occultism:otherrock");
    private static WeakReference<Object> cachedRitual = new WeakReference<>(null);
    private static Mesh mesh;
    private static final java.util.Map<ResourceLocation, Cached> MESHES = new java.util.HashMap<>();
    private record Cached(Object definition, Mesh mesh) {}
    private static volatile int modelGeneration;
    private static int cachedGeneration = -1;
    private static boolean lookupFailed;

    private MysticOccultismPreview() {}

    static boolean available() {
        return MysticRitualAnimation.available();
    }

    static void modelsReloaded() { modelGeneration++; }

    private record NativeApi(Method instance, Method getMultiblock, Method getSize) {
        static NativeApi resolve() {
            try {
                var api = Class.forName("com.klikli_dev.modonomicon.api.ModonomiconAPI");
                var structure = Class.forName("com.klikli_dev.modonomicon.api.multiblock.Multiblock");
                return new NativeApi(api.getMethod("get"), api.getMethod("getMultiblock", ResourceLocation.class),
                        structure.getMethod("getSize"));
            } catch (ReflectiveOperationException | LinkageError error) {
                AppliedMoreMachines.LOGGER.warn("Mystic platform ritual preview API is unavailable", error);
                return null;
            }
        }
    }

    private static final class Bridge {
        private static final NativeApi API = NativeApi.resolve();
    }

    static Mesh currentMesh() {
        var api = Bridge.API;
        if (api == null || lookupFailed) return null;
        try {
            // Read the synchronized definition without touching Modonomicon's global world-preview state.
            var ritual = api.getMultiblock().invoke(api.instance().invoke(null), RITUAL);
            if (!(ritual instanceof BlockAndTintGetter view)) {
                cachedRitual.clear();
                mesh = null;
                return null;
            }
            if (ritual != cachedRitual.get() || cachedGeneration != modelGeneration) {
                mesh = bake(collect(view, (Vec3i)api.getSize().invoke(ritual)));
                cachedRitual = new WeakReference<>(ritual);
                cachedGeneration = modelGeneration;
            }
            return mesh;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            lookupFailed = true;
            AppliedMoreMachines.LOGGER.warn("Could not build the mystic platform ritual preview", error);
            return null;
        }
    }

    static Mesh mesh(ResourceLocation id) {
        if (modelGeneration != cachedGeneration) { MESHES.clear(); cachedGeneration = modelGeneration; }
        var shape = com.appliedmoremachines.occultism.OccultismRecipes.shape(id);
        if (shape == null) { MESHES.remove(id); return null; }
        var retained = MESHES.get(id);
        if (retained == null || retained.definition() != shape.identity()) {
            retained = new Cached(shape.identity(), bake(collect(shape.view(), shape.size())));
            MESHES.put(id, retained);
        }
        return retained.mesh();
    }

    static void clearMeshes() { MESHES.clear(); }

    record Cell(BlockPos position, BlockState state) {}

    static List<Cell> collect(BlockAndTintGetter view, Vec3i size) {
        int width = size.getX(), height = size.getY(), length = size.getZ();
        if (width < 1 || length < 1 || height < 1 || width > 64 || length > 64 || height > 16) return List.of();
        var cells = new ArrayList<Cell>();
        var cursor = new BlockPos.MutableBlockPos();
        var floorStone = BuiltInRegistries.BLOCK.getOptional(OTHERSTONE).orElse(null);
        var floorRock = BuiltInRegistries.BLOCK.getOptional(OTHERROCK).orElse(null);
        for (int y = 0; y < height; y++) for (int z = 0; z < length; z++) for (int x = 0; x < width; x++) {
            var state = view.getBlockState(cursor.set(x, y, z));
            if (y == 0 && (state.getBlock() == floorStone || state.getBlock() == floorRock)) continue;
            if (!state.isAir() && state.getRenderShape() == RenderShape.MODEL) cells.add(new Cell(cursor.immutable(), state));
        }
        return cells;
    }

    private record Vertex(float x, float y, float z, float u, float v) {}
    private record Face(List<Vertex> vertices, int color, Direction normal) {}
    record Mesh(List<Face> faces, AABB bounds) {
        float smallScale() { return oneBlockScale(bounds); }
        Vec3 center() { return bounds.getCenter(); }
    }

    static float oneBlockScale(AABB bounds) {
        return (float)(1 / Math.max(1, Math.max(bounds.getXsize(), Math.max(bounds.getYsize(), bounds.getZsize()))));
    }

    private static Mesh bake(List<Cell> cells) {
        var minecraft = Minecraft.getInstance();
        var renderer = minecraft.getBlockRenderer();
        var colors = minecraft.getBlockColors();
        var random = RandomSource.create(0);
        var raw = new ArrayList<Face>();
        for (var cell : cells) {
            var model = renderer.getBlockModel(cell.state());
            long seed = cell.state().getSeed(cell.position());
            random.setSeed(seed);
            addFaces(raw, cell, model.getQuads(cell.state(), null, random, ModelData.EMPTY, null), colors);
            for (var direction : Direction.values()) {
                random.setSeed(seed);
                addFaces(raw, cell, model.getQuads(cell.state(), direction, random, ModelData.EMPTY, null), colors);
            }
        }
        if (raw.isEmpty()) return null;
        float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        for (var face : raw) for (var vertex : face.vertices()) {
            minX = Math.min(minX, vertex.x()); maxX = Math.max(maxX, vertex.x());
            minY = Math.min(minY, vertex.y()); maxY = Math.max(maxY, vertex.y());
            minZ = Math.min(minZ, vertex.z()); maxZ = Math.max(maxZ, vertex.z());
        }
        return new Mesh(List.copyOf(raw), new AABB(minX, minY, minZ, maxX, maxY, maxZ));
    }

    private static void addFaces(List<Face> target, Cell cell, List<BakedQuad> quads,
            net.minecraft.client.color.block.BlockColors colors) {
        for (var quad : quads) {
            int[] data = quad.getVertices();
            int stride = data.length / 4;
            var vertices = new ArrayList<Vertex>(4);
            for (int i = 0; i < 4; i++) {
                int at = i * stride;
                vertices.add(new Vertex(cell.position().getX() + Float.intBitsToFloat(data[at]),
                        cell.position().getY() + Float.intBitsToFloat(data[at + 1]),
                        cell.position().getZ() + Float.intBitsToFloat(data[at + 2]),
                        Float.intBitsToFloat(data[at + 4]), Float.intBitsToFloat(data[at + 5])));
            }
            int color = quad.isTinted() ? colors.getColor(cell.state(), null, null, quad.getTintIndex()) : -1;
            target.add(new Face(vertices, displayColor(color), quad.getDirection()));
        }
    }

    static int displayColor(int color) {
        return 0xff000000 | lift(color >> 16 & 255) << 16 | lift(color >> 8 & 255) << 8 | lift(color & 255);
    }

    private static int lift(int channel) { return channel + (255 - channel) / 10; }

    static void render(Mesh mesh, PoseStack.Pose pose, MultiBufferSource buffers) {
        var out = buffers.getBuffer(Sheets.cutoutBlockSheet());
        for (var face : mesh.faces()) for (var vertex : face.vertices()) {
            out.addVertex(pose, vertex.x(), vertex.y(), vertex.z()).setColor(face.color()).setUv(vertex.u(), vertex.v())
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                    .setNormal(pose, face.normal().getStepX(), face.normal().getStepY(), face.normal().getStepZ());
        }
    }
}
