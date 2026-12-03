package com.appliedmoremachines.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.w3c.dom.Node;

final class EnergyHubWallAnimation extends SimplePreparableReloadListener<EnergyHubWallAnimation.Clip> {
    private static final ResourceLocation GIF = ResourceLocation.parse("ae2mm:textures/pig.gif");
    private static final int GAP_MS = 1000;
    private static final int FRAME_EDGE = 256;
    private static final int PAGE_EDGE = 1024;
    private static final Clip EMPTY = new Clip(0, 0, new long[0], List.of());
    private static List<ResourceLocation> pages = List.of();
    private static Frame[] frames = new Frame[0];
    private static long[] frameEnds = new long[0];
    private static float halfWidth, halfHeight;

    record Clip(int width, int height, long[] ends, List<BufferedImage> pages) {}
    private record Frame(ResourceLocation texture, float u0, float v0, float u1, float v1) {}

    @Override protected Clip prepare(ResourceManager manager, ProfilerFiller profiler) {
        var resource = manager.getResource(GIF);
        if (resource.isEmpty()) return EMPTY;
        try (var stream = resource.get().open()) {
            return decode(stream);
        } catch (IOException | RuntimeException error) {
            LogUtils.getLogger().warn("Could not load the AE Energy Hub animation {}", GIF, error);
            return EMPTY;
        }
    }

    @Override protected void apply(Clip clip, ResourceManager manager, ProfilerFiller profiler) {
        var textures = Minecraft.getInstance().getTextureManager();
        pages.forEach(textures::release);
        var ids = new ArrayList<ResourceLocation>();
        var atlasFrames = new ArrayList<Frame>();
        for (var page : clip.pages()) {
            var id = ResourceLocation.parse("ae2mm:energy_hub/pig_" + ids.size());
            int width = page.getWidth(), height = page.getHeight();
            var pixels = new NativeImage(width, height, false);
            int[] row = new int[width];
            for (int y = 0; y < height; y++) {
                page.getRGB(0, y, width, 1, row, 0, width);
                for (int x = 0; x < width; x++) {
                    int argb = row[x];
                    pixels.setPixelRGBA(x, y, (argb & 0xff00ff00) | ((argb & 255) << 16) | ((argb >>> 16) & 255));
                }
            }
            textures.register(id, new DynamicTexture(pixels));
            ids.add(id);
            for (int y = 0; y < height && atlasFrames.size() < clip.ends().length; y += clip.height()) {
                for (int x = 0; x < width && atlasFrames.size() < clip.ends().length; x += clip.width()) {
                    atlasFrames.add(new Frame(id, (x + .5f) / width, (y + .5f) / height,
                            (x + clip.width() - .5f) / width, (y + clip.height() - .5f) / height));
                }
            }
        }
        pages = List.copyOf(ids);
        frames = atlasFrames.toArray(Frame[]::new);
        frameEnds = clip.ends();
        int max = Math.max(1, Math.max(clip.width(), clip.height()));
        halfWidth = clip.width() / (float) max;
        halfHeight = clip.height() / (float) max;
    }

    static int frameAt(long[] ends, long elapsedMs) {
        if (ends.length == 0) return -1;
        long duration = ends[ends.length - 1];
        long position = Math.max(0, elapsedMs) % (duration + GAP_MS);
        int match = Arrays.binarySearch(ends, Math.min(position, duration - 1) + 1);
        return match >= 0 ? match : -match - 1;
    }

    static void render(Direction front, double elapsedMs, PoseStack pose, MultiBufferSource buffers) {
        int index = frameAt(frameEnds, (long) elapsedMs);
        if (index < 0) return;
        var frame = frames[index];
        pose.pushPose();
        try {
            pose.translate(.5, .5, .5);
            pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
            // The two center columns directly above the bottom-row controller span both upper rows.
            pose.translate(.5, 1.5, .503);
            var vertex = buffers.getBuffer(RenderType.entityTranslucentEmissive(frame.texture()));
            for (int i = 0; i < 4; i++) {
                boolean left = i == 0 || i == 3, bottom = i < 2;
                vertex.addVertex(pose.last(), left ? -halfWidth : halfWidth, bottom ? -halfHeight : halfHeight, 0)
                        .setColor(255, 255, 255, 255).setUv(left ? frame.u0() : frame.u1(), bottom ? frame.v1() : frame.v0())
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose.last(), 0, 0, 1);
            }
        } finally {
            pose.popPose();
        }
    }

    static Clip decode(InputStream stream) throws IOException {
        var readers = ImageIO.getImageReadersByFormatName("gif");
        if (!readers.hasNext()) throw new IOException("GIF decoder unavailable");
        var reader = readers.next();
        try (var input = new MemoryCacheImageInputStream(stream)) {
            reader.setInput(input);
            var meta = reader.getStreamMetadata().getAsTree("javax_imageio_gif_stream_1.0");
            var logical = child(meta, "LogicalScreenDescriptor");
            int width = integer(logical, "logicalScreenWidth", 0), height = integer(logical, "logicalScreenHeight", 0);
            int count = reader.getNumImages(true);
            if (width < 1 || height < 1 || width > 1024 || height > 1024 || count < 1 || count > 128)
                throw new IOException("Unsupported Energy Hub GIF dimensions or frame count");

            int longest = Math.max(FRAME_EDGE, Math.max(width, height));
            int w = Math.max(1, width * FRAME_EDGE / longest), h = Math.max(1, height * FRAME_EDGE / longest);
            int columns = PAGE_EDGE / w, perPage = columns * (PAGE_EDGE / h);
            var sheets = new ArrayList<BufferedImage>();
            long[] ends = new long[count];
            long time = 0;
            var canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            var graphics = canvas.createGraphics();
            try {
                BufferedImage page = null;
                for (int i = 0; i < count; i++) {
                    int cell = i % perPage;
                    if (cell == 0) {
                        int used = Math.min(count - i, perPage);
                        page = new BufferedImage(w * Math.min(used, columns), h * Math.ceilDiv(used, columns), BufferedImage.TYPE_INT_ARGB);
                        sheets.add(page);
                    }
                    var info = reader.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0");
                    var location = child(info, "ImageDescriptor");
                    int x = integer(location, "imageLeftPosition", 0), y = integer(location, "imageTopPosition", 0);
                    var control = child(info, "GraphicControlExtension");
                    String disposal = attribute(control, "disposalMethod", "none");
                    var previous = disposal.equals("restoreToPrevious") ? canvas.copyData(null) : null;
                    var image = reader.read(i);
                    graphics.setComposite(AlphaComposite.SrcOver);
                    graphics.drawImage(image, x, y, null);
                    var atlas = page.createGraphics();
                    try {
                        atlas.setComposite(AlphaComposite.Src);
                        atlas.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                        atlas.drawImage(canvas, cell % columns * w, cell / columns * h, w, h, null);
                    } finally { atlas.dispose(); }
                    time += 10L * Math.max(1, integer(control, "delayTime", 10));
                    ends[i] = time;
                    if (previous != null) canvas.setData(previous);
                    else if (disposal.equals("restoreToBackgroundColor")) {
                        graphics.setComposite(AlphaComposite.Src);
                        graphics.setColor(background(meta, control));
                        graphics.fillRect(x, y, image.getWidth(), image.getHeight());
                    }
                }
            } finally { graphics.dispose(); }
            return new Clip(w, h, ends, List.copyOf(sheets));
        } finally { reader.dispose(); }
    }

    private static Color background(Node stream, Node control) {
        var palette = child(stream, "GlobalColorTable");
        int index = integer(palette, "backgroundColorIndex", -1);
        if (palette != null && !Boolean.parseBoolean(attribute(control, "transparentColorFlag", "false"))) {
            for (var entry = palette.getFirstChild(); entry != null; entry = entry.getNextSibling()) {
                if (integer(entry, "index", -2) == index) return new Color(integer(entry, "red", 0),
                        integer(entry, "green", 0), integer(entry, "blue", 0));
            }
        }
        return new Color(0, true);
    }

    private static Node child(Node parent, String name) {
        for (var child = parent.getFirstChild(); child != null; child = child.getNextSibling())
            if (name.equals(child.getNodeName())) return child;
        return null;
    }

    private static String attribute(Node node, String name, String fallback) {
        var value = node == null ? null : node.getAttributes().getNamedItem(name);
        return value == null ? fallback : value.getNodeValue();
    }

    private static int integer(Node node, String name, int fallback) {
        return Integer.parseInt(attribute(node, name, Integer.toString(fallback)));
    }
}
