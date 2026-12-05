package com.appliedmoremachines.structure;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

public record MysticProjectionStructure(BlockPos size, Markers markers, List<Cell> cells) {
    private static final String RESOURCE = "/ae2mm/structures/ae_mystic_projection_factory.json";

    public MysticProjectionStructure {
        cells = List.copyOf(cells);
    }

    private static final class Holder {
        private static final MysticProjectionStructure INSTANCE = load(RESOURCE, true);
    }

    public static MysticProjectionStructure definition() {
        return Holder.INSTANCE;
    }

    public record Markers(BlockPos magma, BlockPos whiteWool) {}

    public record Cell(BlockPos offset, BlockState state) {
        public BlockPos position(BlockPos origin, Rotation rotation) {
            return origin.offset(offset.rotate(rotation));
        }

        public BlockState placementState(Rotation rotation) {
            return state.rotate(rotation);
        }

        public boolean matches(BlockState actual) {
            return actual.is(state.getBlock()) || state.is(Blocks.CAULDRON) && actual.is(Blocks.WATER_CAULDRON);
        }

        public int materialCount() {
            return state.hasProperty(SlabBlock.TYPE) && state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE ? 2 : 1;
        }
    }

    /** 成型不限制装饰或红石状态，装水的炼药锅也视为炼药锅。 */
    public boolean matches(LevelReader level, BlockPos origin, Rotation rotation) {
        for (Cell cell : cells) {
            BlockPos pos = cell.position(origin, rotation);
            if (!level.hasChunkAt(pos) || !cell.matches(level.getBlockState(pos))) return false;
        }
        return true;
    }

    static MysticProjectionStructure load(String resource, boolean hasMarkers) {
        try (var input = MysticProjectionStructure.class.getResourceAsStream(resource)) {
            if (input == null) throw new IllegalStateException("Missing structure resource: " + resource);
            var root = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            BlockPos size = readPos(root.getAsJsonArray("size"));
            int width = size.getX();
            int depth = size.getZ();
            if (width <= 0 || size.getY() <= 0 || depth <= 0) throw new IllegalArgumentException("Invalid size");
            int layerArea = Math.multiplyExact(width, depth);
            int volume = Math.multiplyExact(layerArea, size.getY());
            var occupied = new BitSet(volume);
            Markers markers = null;
            if (hasMarkers) {
                var rawMarkers = root.getAsJsonObject("markers");
                markers = new Markers(readPos(rawMarkers.getAsJsonArray("magma")),
                        readPos(rawMarkers.getAsJsonArray("white_wool")));
                reserve(occupied, markers.magma(), size, layerArea);
                reserve(occupied, markers.whiteWool(), size, layerArea);
            }

            var cells = new ArrayList<Cell>();
            for (var raw : root.getAsJsonArray("palette")) {
                var entry = raw.getAsJsonObject();
                var id = ResourceLocation.parse(entry.get("block").getAsString());
                var block = BuiltInRegistries.BLOCK.getOptional(id).orElseThrow(
                        () -> new IllegalArgumentException("Unknown structure block: " + id));
                var state = block.defaultBlockState();
                for (var property : entry.getAsJsonObject("properties").entrySet()) {
                    var key = block.getStateDefinition().getProperty(property.getKey());
                    if (key == null) throw new IllegalArgumentException(id + " lacks property " + property.getKey());
                    state = withProperty(state, key, property.getValue().getAsString());
                }
                if (state.isAir()) throw new IllegalArgumentException("Air is not a required structure block");
                // 蓝图索引从快到慢为 X、Z、Y。
                for (var index : entry.getAsJsonArray("positions")) {
                    int n = index.getAsInt();
                    if (n < 0 || n >= volume || occupied.get(n)) {
                        throw new IllegalArgumentException("Invalid or duplicate structure index: " + n);
                    }
                    occupied.set(n);
                    cells.add(new Cell(new BlockPos(n % width, n / layerArea, n / width % depth), state));
                }
            }
            if (cells.isEmpty()) throw new IllegalArgumentException("Empty structure");
            return new MysticProjectionStructure(size, markers, cells);
        } catch (Exception error) {
            throw new IllegalStateException("Cannot load structure: " + resource, error);
        }
    }

    private static BlockPos readPos(JsonArray xyz) {
        if (xyz.size() != 3) throw new IllegalArgumentException("Expected three coordinates");
        return new BlockPos(xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt());
    }

    private static void reserve(BitSet occupied, BlockPos pos, BlockPos size, int layerArea) {
        if (pos.getX() < 0 || pos.getX() >= size.getX() || pos.getY() < 0 || pos.getY() >= size.getY()
                || pos.getZ() < 0 || pos.getZ() >= size.getZ()) throw new IllegalArgumentException("Marker outside structure");
        int index = pos.getX() + pos.getZ() * size.getX() + pos.getY() * layerArea;
        if (occupied.get(index)) throw new IllegalArgumentException("Duplicate structure marker");
        occupied.set(index);
    }

    private static <T extends Comparable<T>> BlockState withProperty(BlockState state, Property<T> key, String raw) {
        return state.setValue(key, key.getValue(raw).orElseThrow(
                () -> new IllegalArgumentException("Invalid " + key.getName() + "=" + raw + " for " + state)));
    }
}
