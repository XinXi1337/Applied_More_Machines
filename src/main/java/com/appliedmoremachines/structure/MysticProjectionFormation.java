package com.appliedmoremachines.structure;

import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;

public record MysticProjectionFormation(BlockPos origin, Rotation rotation) {
    public static final int LEFT_OPTIONAL = 0;
    public static final int BUILD_ANCHOR = 1;
    public static final int DEFAULT_PATTERN = 2;
    public static final int RIGHT_CONTROLLER = 3;
    public static final int RIGHT_OPTIONAL = 4;
    public static final int BOOKMARK_SCREEN = 5;
    public static final int ORDER_SCREEN = 6;
    public static final List<BlockPos> SCREENS = IntStream.range(0, 20)
            .mapToObj(i -> new BlockPos(60, 5 + i / 5, 16 + i % 5)).toList();

    public static MysticProjectionFormation at(BlockPos screen, Direction facing, int index) {
        for (Rotation rotation : Rotation.values()) {
            if (rotation.rotate(Direction.WEST) == facing) return at(screen, rotation, index);
        }
        throw new IllegalArgumentException("A projection screen must face horizontally");
    }

    public static MysticProjectionFormation at(BlockPos screen, Rotation rotation, int index) {
        return new MysticProjectionFormation(screen.subtract(SCREENS.get(index).rotate(rotation)), rotation);
    }

    public BlockPos at(BlockPos offset) { return origin.offset(offset.rotate(rotation)); }
    public BlockPos screen(int index) { return at(SCREENS.get(index)); }
    public static boolean optional(int index) { return index == LEFT_OPTIONAL || index == RIGHT_OPTIONAL; }
}
