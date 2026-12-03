package com.appliedmoremachines.client;

import com.appliedmoremachines.structure.EnergyHubFormation;
import com.appliedmoremachines.structure.MysticProjectionStructure;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Comparator;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** Static axonometric image made from the blueprint, independent of the current world. */
public final class EnergyHubThumbnail {
    private static final int WIDTH = 218, HEIGHT = 152;
    private static final ResourceLocation SCREENSHOT = ResourceLocation.parse("ae2mm:textures/ae_energy_hub.png");
    private static ResourceLocation texture;

    private EnergyHubThumbnail() {}

    public static void draw(GuiGraphics graphics, int x, int y, int width, int height) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.getResourceManager().getResource(SCREENSHOT).isPresent()) {
            int drawWidth = Math.max(1, Math.min(width, height * 415 / 348));
            int drawHeight = Math.max(1, Math.min(height, width * 348 / 415));
            graphics.blit(SCREENSHOT, x + (width - drawWidth) / 2, y + (height - drawHeight) / 2,
                    drawWidth, drawHeight, 0, 0, 415, 348, 415, 348);
            return;
        }
        if (texture == null) {
            var preview = image();
            var pixels = new NativeImage(WIDTH, HEIGHT, false);
            for (int py = 0; py < HEIGHT; py++) for (int px = 0; px < WIDTH; px++) {
                int argb = preview.getRGB(px, py);
                int abgr = (argb & 0xff00ff00) | ((argb & 255) << 16) | ((argb >>> 16) & 255);
                pixels.setPixelRGBA(px, py, abgr);
            }
            texture = minecraft.getTextureManager().register("ae2mm_energy_hub", new DynamicTexture(pixels));
        }
        graphics.blit(texture, x, y, width, height, 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT);
    }

    public static BufferedImage image() {
        var image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        var cells = EnergyHubFormation.definition().cells();
        var occupied = cells.stream().map(MysticProjectionStructure.Cell::offset).collect(Collectors.toSet());
        var sorted = cells.stream().sorted(Comparator.comparingInt(cell -> {
            var pos = cell.offset();
            return 4 * (pos.getX() + pos.getZ()) + 3 * pos.getY();
        })).toList();
        var graphics = image.createGraphics();
        try {
            for (var cell : sorted) {
                var pos = cell.offset();
                int rgb = color(BuiltInRegistries.BLOCK.getKey(cell.state().getBlock()).getPath());
                int x = pos.getX(), y = pos.getY(), z = pos.getZ();
                if (!occupied.contains(pos.east())) face(graphics, rgb, 0.69,
                        pos.east(), new BlockPos(x+1,y,z+1), new BlockPos(x+1,y+1,z+1), new BlockPos(x+1,y+1,z));
                if (!occupied.contains(pos.south())) face(graphics, rgb, 0.86,
                        pos.south(), new BlockPos(x+1,y,z+1), new BlockPos(x+1,y+1,z+1), new BlockPos(x,y+1,z+1));
                if (!occupied.contains(pos.above())) face(graphics, rgb, 1.0,
                        pos.above(), new BlockPos(x+1,y+1,z), new BlockPos(x+1,y+1,z+1), new BlockPos(x,y+1,z+1));
            }
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private static void face(java.awt.Graphics2D graphics, int rgb, double light, BlockPos... corners) {
        var xs = new int[4];
        var ys = new int[4];
        for (int i = 0; i < corners.length; i++) {
            var pos = corners[i];
            xs[i] = (int)Math.round(109 + (pos.getX() - pos.getZ()) * 1.96);
            ys[i] = (int)Math.round(70 + (pos.getX() + pos.getZ()) * .70 - pos.getY() * 2.18);
        }
        graphics.setColor(new Color((int)((rgb >> 16 & 255)*light), (int)((rgb >> 8 & 255)*light), (int)((rgb & 255)*light)));
        graphics.fillPolygon(xs, ys, 4);
    }

    private static int color(String block) {
        if (block.contains("orange") || block.contains("magma") || block.contains("campfire")) return 0xda7836;
        if (block.contains("deepslate") || block.contains("black")) return 0x414654;
        if (block.contains("quartz") || block.contains("diorite") || block.contains("white")) return 0xe2e0d9;
        if (block.contains("lantern") || block.contains("beacon") || block.contains("end_rod")) return 0xd7f4ee;
        if (block.contains("glass") || block.contains("cyan")) return 0x72999e;
        if (block.contains("red_sandstone")) return 0xa85f42;
        if (block.contains("display")) return 0x63578c;
        if (block.contains("iron")) return 0xa1a7ac;
        if (block.contains("hay")) return 0xbda259;
        if (block.contains("gray")) return 0x757981;
        return 0xa4a6aa;
    }
}
