package com.appliedmoremachines.structure;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;

public record ImmersiveTowerFormation(BlockPos origin, Rotation rotation) {
    public static final int CONTROLLER = 1;
    public static final List<BlockPos> SCREENS = List.of(
            new BlockPos(10, 2, 3), new BlockPos(11, 2, 3), new BlockPos(12, 2, 3),
            new BlockPos(10, 3, 3), new BlockPos(11, 3, 3), new BlockPos(12, 3, 3));
    private static final BlockPos ANCHOR = SCREENS.get(CONTROLLER);

    private static final class Definition {
        private static final MysticProjectionStructure VALUE =
                MysticProjectionStructure.load("/ae2mm/structures/ae_immersive_tower.json", false);
    }

    public static MysticProjectionStructure definition() { return Definition.VALUE; }

    public static ImmersiveTowerFormation at(BlockPos anchor, Direction front) {
        for (var rotation : Rotation.values()) {
            if (rotation.rotate(Direction.SOUTH) == front) return at(anchor, rotation);
        }
        throw new IllegalArgumentException("Tower front must be horizontal");
    }

    public static ImmersiveTowerFormation at(BlockPos anchor, Rotation rotation) {
        return new ImmersiveTowerFormation(anchor.subtract(ANCHOR.rotate(rotation)), rotation);
    }

    public BlockPos position(BlockPos offset) { return origin.offset(offset.rotate(rotation)); }
    public BlockPos screen(int index) { return position(SCREENS.get(index)); }
    public BlockPos anchor() { return screen(CONTROLLER); }
    public static boolean defaultPattern(int index) { return index == 0 || index == 2; }
    public static boolean optionalPattern(int index) { return index >= 3 && index < SCREENS.size(); }
}
