package com.appliedmoremachines.factory;

import com.google.gson.JsonParser;
import com.google.gson.JsonArray;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/** Placement uses the full schematic state. Formation checks geometry only for stairs and slabs. */
public final class FactoryStructure {
    public static final int SIZE_X = 29, SIZE_Y = 49, SIZE_Z = 31;
    public static final ResourceLocation CASING = id("ae2mm:ae_factory_casing");
    public static final ResourceLocation PATTERN = id("ae2mm:ae_factory_pattern");
    public static final ResourceLocation CONTROLLER = id("ae2mm:ae_factory_controller");
    public static final ResourceLocation MEKMM_OXIDIZER = id("mekmm:ultimate_oxidizing_factory");
    public static final ResourceLocation CHEMICAL_OXIDIZER = id("mekanism:chemical_oxidizer");
    public static final ResourceLocation MEKMM_CRYSTALLIZER = id("mekmm:ultimate_crystallizing_factory");
    public static final ResourceLocation CHEMICAL_CRYSTALLIZER = id("mekanism:chemical_crystallizer");
    public static final ResourceLocation BOUNDING = id("mekanism:bounding_block");
    private final List<Cell> cells;
    private final List<Cell> machineCells;
    private final List<BlockPos> controllers;
    private final List<BlockPos> casings;
    private final List<BlockPos> optionalPatterns;
    private final List<BlockPos> patterns;
    private final List<BlockPos> bounding;
    private final Set<ResourceLocation> requiredBlocks;
    private final Direction front;
    private final Map<Upgrade, List<Cell>> upgrades;

    public enum Upgrade {
        NUCLEOSYNTHESIZER("mekanism:antiprotonic_nucleosynthesizer", 1),
        ACTIVATOR("mekanism:solar_neutron_activator", 2),
        CENTRIFUGE("mekanism:isotopic_centrifuge", 2),
        FISSION("mekanismgenerators:fission_reactor_port", 249),
        SPS("mekanism:sps_port", 112),
        ALLOY_SMELTER("enderio:alloy_smelter", 1),
        SAG_MILL("enderio:sag_mill", 1);

        public final ResourceLocation machine;
        private final int size;
        Upgrade(String machine, int size) { this.machine = id(machine); this.size = size; }
        public int bit() { return 1 << ordinal(); }
        String key() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public interface View {
        boolean loaded(BlockPos pos);
        ResourceLocation block(BlockPos pos);
        default BlockState state(BlockPos pos) { return null; }
    }

    public record Cell(BlockPos offset, PaletteState palette) {
        public ResourceLocation block() { return palette.block; }
        public boolean generated() { return BOUNDING.equals(block()); }
        public BlockState placementState(int turns) { return palette.state(turns); }
    }

    private FactoryStructure(List<Cell> cells, List<BlockPos> optionalPatterns, Direction front, Map<Upgrade, List<Cell>> upgrades) {
        this.cells = List.copyOf(cells);
        machineCells = cells.stream().filter(cell -> cell.block().getNamespace().equals("mekanism")
                || cell.block().getNamespace().equals("mekmm")).toList();
        this.front = front;
        this.optionalPatterns = List.copyOf(optionalPatterns);
        controllers = cells.stream().filter(cell -> cell.block().equals(CONTROLLER)).map(Cell::offset).toList();
        casings = cells.stream().filter(cell -> cell.block().equals(CASING)).map(Cell::offset).toList();
        var allPatterns = new ArrayList<>(cells.stream().filter(cell -> cell.block().equals(PATTERN)).map(Cell::offset).toList());
        allPatterns.addAll(optionalPatterns);
        patterns = List.copyOf(allPatterns);
        this.upgrades = Map.copyOf(upgrades);
        bounding = upgrades.values().stream().flatMap(List::stream).filter(Cell::generated).map(Cell::offset).toList();
        requiredBlocks = Set.copyOf(cells.stream().map(Cell::block).toList());
        if (cells.size() != 6182 || controllers.size() != 2 || casings.size() != 187
                || optionalPatterns.size() != 21 || patterns.size() - optionalPatterns.size() != 1 || bounding.size() != 2) {
            throw new IllegalStateException("Invalid AE factory structure definition");
        }
    }

    private static final class Holder {
        static final FactoryStructure INSTANCE = load();
    }

    public static FactoryStructure definition() {
        return Holder.INSTANCE;
    }

    public List<Cell> cells() { return cells; }
    public List<Cell> machineCells() { return machineCells; }
    public Direction front() { return front; }
    public boolean blocksAvailable() { return requiredBlocks.stream().allMatch(BuiltInRegistries.BLOCK::containsKey); }
    public List<BlockPos> controllerOffsets() { return controllers; }
    public List<BlockPos> casingOffsets() { return casings; }
    public List<BlockPos> optionalPatternOffsets() { return optionalPatterns; }
    public List<BlockPos> patternOffsets() { return patterns; }
    public List<BlockPos> boundingOffsets() { return bounding; }
    public List<Cell> upgradeCells(Upgrade upgrade) { return upgrades.get(upgrade); }
    public boolean upgradeAvailable(Upgrade upgrade) {
        return upgradeCells(upgrade).stream().allMatch(cell -> BuiltInRegistries.BLOCK.containsKey(cell.block()));
    }

    public boolean upgradeMatches(Upgrade upgrade, View view, FactoryFormation formation) {
        for (var cell : upgradeCells(upgrade)) {
            var pos = formation.position(cell.offset());
            if (!view.loaded(pos) || !cell.block().equals(view.block(pos))) return false;
        }
        return true;
    }

    public int installedUpgrades(View view, FactoryFormation formation) {
        int mask = 0;
        for (var upgrade : Upgrade.values()) if (upgradeMatches(upgrade, view, formation)) mask |= upgrade.bit();
        return mask;
    }

    public boolean accepts(Cell cell, ResourceLocation actual) {
        return cell.block().equals(actual) || FactoryMachineTiers.matches(cell.block(), actual);
    }

    public boolean accepts(Cell cell, View view, BlockPos pos, int turns) {
        if (!accepts(cell, view.block(pos))) return false;
        if (!cell.palette.geometry) return true;
        BlockState actual = view.state(pos);
        if (actual == null) return false;
        BlockState expected = cell.placementState(turns);
        if (expected.getBlock() instanceof StairBlock) {
            return actual.getValue(StairBlock.FACING) == expected.getValue(StairBlock.FACING)
                    && actual.getValue(StairBlock.HALF) == expected.getValue(StairBlock.HALF)
                    && actual.getValue(StairBlock.SHAPE) == expected.getValue(StairBlock.SHAPE);
        }
        return !(expected.getBlock() instanceof SlabBlock)
                || actual.getValue(SlabBlock.TYPE) == expected.getValue(SlabBlock.TYPE);
    }

    public boolean acceptsOptionalPattern(View view, BlockPos pos) {
        return PATTERN.equals(view.block(pos)) || air(view, pos);
    }

    private static boolean air(View view, BlockPos pos) {
        var state = view.state(pos);
        return state == null ? id("minecraft:air").equals(view.block(pos)) : state.isAir();
    }

    public boolean matches(View view, FactoryFormation formation) {
        for (Cell cell : cells()) {
            BlockPos pos = formation.position(cell.offset());
            if (!view.loaded(pos)) return false;
            if (!accepts(cell, view, pos, formation.quarterTurns())) return false;
        }
        for (var offset : optionalPatterns) {
            var pos = formation.position(offset);
            if (!view.loaded(pos) || !acceptsOptionalPattern(view, pos)) return false;
        }
        return true;
    }

    public FactoryFormation find(View view, BlockPos controller, FactoryFormation previous) {
        if (previous != null && controllers.stream().anyMatch(offset -> previous.position(offset).equals(controller))
                && matches(view, previous)) return previous;
        for (int turns = 0; turns < 4; turns++) {
            for (BlockPos offset : controllers) {
                var formation = new FactoryFormation(controller.subtract(FactoryFormation.rotate(offset, turns)), turns);
                // Check the two anchors before traversing the rest of the pattern.
                boolean anchors = controllers.stream().allMatch(anchor -> {
                    BlockPos pos = formation.position(anchor);
                    return view.loaded(pos) && CONTROLLER.equals(view.block(pos));
                });
                if (anchors && matches(view, formation)) return formation;
            }
        }
        return null;
    }

    /** Empty optional pattern positions, regardless of the assembly's orientation. */
    public List<BlockPos> availablePatternSlots(View view, FactoryFormation formation) {
        return optionalPatterns.stream().map(formation::position).filter(view::loaded)
                .filter(pos -> air(view, pos)).toList();
    }

    private static FactoryStructure load() {
        // Private schema: keep it outside data-pack directories scanned by other mods.
        String path = "/ae2mm/structures/ae_factory.json";
        try (var input = FactoryStructure.class.getResourceAsStream(path)) {
            if (input == null) throw new IllegalStateException("Missing factory structure: " + path);
            var root = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            var size = root.getAsJsonArray("size");
            int sx = size.get(0).getAsInt(), sy = size.get(1).getAsInt(), sz = size.get(2).getAsInt();
            if (sx != SIZE_X || sy != SIZE_Y || sz != SIZE_Z) throw new IllegalStateException("Invalid factory dimensions");
            Direction front = Direction.byName(root.get("front").getAsString());
            if (front == null || !front.getAxis().isHorizontal()) throw new IllegalStateException("Invalid factory front");
            var palette = new ArrayList<PaletteState>();
            for (var element : root.getAsJsonArray("palette")) {
                var entry = element.getAsJsonObject();
                Map<String, String> properties = new LinkedHashMap<>();
                if (entry.has("state")) entry.getAsJsonObject("state").entrySet()
                        .forEach(value -> properties.put(value.getKey(), value.getValue().getAsString()));
                palette.add(new PaletteState(id(entry.get("block").getAsString()), properties));
            }
            Set<BlockPos> seen = new HashSet<>();
            var cells = new ArrayList<Cell>();
            for (var element : root.getAsJsonArray("cells")) {
                var entry = element.getAsJsonArray();
                if (entry.size() != 4) throw new IllegalStateException("Invalid factory cell");
                cells.add(new Cell(offset(entry, seen), palette.get(entry.get(3).getAsInt())));
            }
            var optional = new ArrayList<BlockPos>();
            for (var element : root.getAsJsonArray("optional_pattern_slots")) {
                var entry = element.getAsJsonArray();
                if (entry.size() != 3) throw new IllegalStateException("Invalid factory pattern slot");
                optional.add(offset(entry, seen));
            }
            Map<Upgrade, List<Cell>> upgrades = new java.util.EnumMap<>(Upgrade.class);
            var groups = root.getAsJsonObject("upgrades");
            for (var upgrade : Upgrade.values()) {
                var group = new ArrayList<Cell>();
                for (var element : groups.getAsJsonArray(upgrade.key())) {
                    var entry = element.getAsJsonArray();
                    if (entry.size() != 4) throw new IllegalStateException("Invalid factory upgrade cell");
                    group.add(new Cell(offset(entry, seen), palette.get(entry.get(3).getAsInt())));
                }
                if (group.size() != upgrade.size || group.stream().noneMatch(cell -> cell.block().equals(upgrade.machine)))
                    throw new IllegalStateException("Invalid factory upgrade " + upgrade);
                upgrades.put(upgrade, List.copyOf(group));
            }
            return new FactoryStructure(cells, optional, front, upgrades);
        } catch (Exception error) {
            throw new IllegalStateException("Cannot load AE factory structure", error);
        }
    }

    private static BlockPos offset(JsonArray entry, Set<BlockPos> seen) {
        int x = entry.get(0).getAsInt(), y = entry.get(1).getAsInt(), z = entry.get(2).getAsInt();
        BlockPos pos = new BlockPos(x, y, z);
        if (x < 0 || x >= SIZE_X || y < 0 || y >= SIZE_Y || z < 0 || z >= SIZE_Z || !seen.add(pos)) {
            throw new IllegalStateException("Invalid or duplicate factory position " + pos);
        }
        return pos;
    }

    public static final class PaletteState {
        private final ResourceLocation block;
        private final Map<String, String> properties;
        private final boolean geometry;
        private volatile BlockState[] rotated;

        private PaletteState(ResourceLocation block, Map<String, String> properties) {
            this.block = block;
            this.properties = Map.copyOf(properties);
            geometry = block.getPath().endsWith("_stairs") || block.getPath().endsWith("_slab");
        }

        private BlockState state(int turns) {
            var states = rotated;
            if (states == null) {
                var registered = BuiltInRegistries.BLOCK.getOptional(block).orElseThrow(
                        () -> new IllegalStateException("Missing factory block " + block));
                BlockState state = registered.defaultBlockState();
                for (var entry : properties.entrySet()) {
                    var property = registered.getStateDefinition().getProperty(entry.getKey());
                    if (property == null) throw new IllegalStateException(block + " has no property " + entry.getKey());
                    state = withValue(state, property, entry.getValue());
                }
                states = new BlockState[4];
                for (int i = 0; i < states.length; i++) states[i] = state.rotate(FactoryFormation.rotation(i));
                rotated = states;
            }
            return states[Math.floorMod(turns, 4)];
        }
    }

    private static <T extends Comparable<T>> BlockState withValue(BlockState state, Property<T> property, String value) {
        return state.setValue(property, property.getValue(value).orElseThrow(
                () -> new IllegalStateException("Invalid " + property.getName() + "=" + value + " for " + state.getBlock())));
    }

    private static ResourceLocation id(String value) { return ResourceLocation.parse(value); }
}
