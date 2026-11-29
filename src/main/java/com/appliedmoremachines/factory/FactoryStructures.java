package com.appliedmoremachines.factory;

import com.appliedmoremachines.FactoryControllerBlockEntity;
import com.appliedmoremachines.FactoryCasingBlock;
import com.appliedmoremachines.FactoryPatternBlockEntity;
import java.util.LinkedHashSet;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.ModList;

/** Authoritative formation updates; optional compatibility uses registry IDs only. */
public final class FactoryStructures {
    private static final ResourceLocation AIR = ResourceLocation.parse("minecraft:air");

    private FactoryStructures() {}

    public static boolean enabled() {
        return ModList.get().isLoaded("mekanism") && FactoryStructure.definition().blocksAvailable();
    }

    public static FactoryStructure.View view(Level level) {
        return new FactoryStructure.View() {
            @Override public boolean loaded(BlockPos pos) {
                return !level.isOutsideBuildHeight(pos) && level.hasChunkAt(pos);
            }
            @Override public ResourceLocation block(BlockPos pos) {
                return BuiltInRegistries.BLOCK.getKey(state(pos).getBlock());
            }
            @Override public net.minecraft.world.level.block.state.BlockState state(BlockPos pos) {
                return level.getBlockState(pos);
            }
        };
    }

    /** Uses the clicked controller as the schematic's first controller anchor. */
    public static FactoryFormation prospective(Direction facing, BlockPos controller) {
        return prospective(null, facing, controller);
    }

    /**
     * Tries both controller anchors at the clicked controller's facing and keeps
     * the plan with the fewest conflicts, then the fewest missing blocks.
     */
    public static FactoryFormation prospective(FactoryStructure.View view, Direction facing, BlockPos controller) {
        FactoryStructure structure = FactoryStructure.definition();
        int turns = 0;
        while (turns < 3 && FactoryFormation.rotation(turns).rotate(structure.front()) != facing) turns++;
        FactoryFormation best = null;
        int bestConflicts = Integer.MAX_VALUE;
        int bestMissing = Integer.MAX_VALUE;
        for (BlockPos anchor : structure.controllerOffsets()) {
            FactoryFormation candidate = new FactoryFormation(
                    controller.subtract(FactoryFormation.rotate(anchor, turns)), turns);
            if (view == null) return candidate;
            int conflicts = 0;
            int missing = 0;
            for (FactoryStructure.Cell cell : structure.cells()) {
                BlockPos pos = candidate.position(cell.offset());
                if (!view.loaded(pos)) {
                    conflicts++;
                    continue;
                }
                ResourceLocation actual = view.block(pos);
                if (structure.accepts(cell, view, pos, turns)) {
                    continue;
                }
                var state = view.state(pos);
                if (state == null ? AIR.equals(actual) : state.isAir()) missing++;
                else conflicts++;
            }
            for (var offset : structure.optionalPatternOffsets()) {
                var pos = candidate.position(offset);
                if (!view.loaded(pos) || !structure.acceptsOptionalPattern(view, pos)) conflicts++;
            }
            if (conflicts < bestConflicts || conflicts == bestConflicts && missing < bestMissing) {
                best = candidate;
                bestConflicts = conflicts;
                bestMissing = missing;
            }
        }
        return best;
    }

    public static void refreshIfDue(FactoryControllerBlockEntity controller) {
        var level = controller.getLevel();
        if (level != null && controller.structureCheck().due(level.getGameTime())) refresh(controller);
    }

    public static void refresh(FactoryControllerBlockEntity controller) {
        Level level = controller.getLevel();
        if (level == null || level.isClientSide) return;
        FactoryFormation next = enabled() ? FactoryStructure.definition().find(
                view(level), controller.getBlockPos(), controller.formation()) : null;
        confirmPlacement(controller, next);
    }

    /** The automatic builder has just checked every block before committing. */
    public static void confirmPlacement(FactoryControllerBlockEntity controller, FactoryFormation next) {
        var level = controller.getLevel();
        com.appliedmoremachines.structure.MultiblockChunks.factory(level, controller.formation(), next);
        update(controller, next, true);
    }

    public static void update(FactoryControllerBlockEntity controller, FactoryFormation next) {
        update(controller, next, false);
    }

    private static void update(FactoryControllerBlockEntity controller, FactoryFormation next, boolean validated) {
        Level level = controller.getLevel();
        if (level == null || level.isClientSide) return;
        FactoryFormation previous = controller.formation();
        if (validated) controller.structureCheck().checked(level.getGameTime());
        var positions = new LinkedHashSet<BlockPos>();
        positions.add(controller.getBlockPos());
        if (previous != null) FactoryStructure.definition().controllerOffsets().forEach(offset -> positions.add(previous.position(offset)));
        if (next != null) FactoryStructure.definition().controllerOffsets().forEach(offset -> positions.add(next.position(offset)));
        for (BlockPos pos : positions) {
            if (!level.hasChunkAt(pos)) continue;
            if (level.getBlockEntity(pos) instanceof FactoryControllerBlockEntity member) {
                boolean belongsToNext = next != null && FactoryStructure.definition().controllerOffsets()
                        .stream().anyMatch(offset -> next.position(offset).equals(pos));
                if (belongsToNext || member == controller || previous != null && previous.equals(member.formation())) {
                    if (validated) member.structureCheck().checked(level.getGameTime());
                    member.setFormation(belongsToNext ? next : null);
                    if (belongsToNext) member.setProjectionState(controller.projectionEnabled());
                }
            }
        }
        // Publish controller identity before AE2 exposure changes can call back into factory services.
        if (previous != null && !previous.equals(next)) updateParts(level, previous, next);
        if (next != null) updateParts(level, next, next);
    }

    private static void updateParts(Level level, FactoryFormation formation, FactoryFormation next) {
        var retainedCasings = new HashSet<BlockPos>();
        var retainedPatterns = new HashSet<BlockPos>();
        boolean same = formation.equals(next);
        var structure = FactoryStructure.definition();
        if (next != null && !same) {
            structure.casingOffsets().forEach(offset -> retainedCasings.add(next.position(offset)));
            structure.patternOffsets().forEach(offset -> retainedPatterns.add(next.position(offset)));
        }
        for (var offset : structure.casingOffsets()) {
            BlockPos pos = formation.position(offset);
            if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) continue;
            boolean formed = same || retainedCasings.contains(pos);
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof FactoryCasingBlock && state.getValue(FactoryCasingBlock.FORMED) != formed) {
                level.setBlock(pos, state.setValue(FactoryCasingBlock.FORMED, formed), Block.UPDATE_CLIENTS);
            }
        }
        for (var offset : structure.patternOffsets()) {
            BlockPos pos = formation.position(offset);
            if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) continue;
            if (level.getBlockEntity(pos) instanceof FactoryPatternBlockEntity pattern) {
                pattern.setStructureFormed(same || retainedPatterns.contains(pos));
            }
        }
    }
}
