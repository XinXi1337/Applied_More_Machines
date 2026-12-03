package com.appliedmoremachines.structure;

import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;

public record EnergyHubFormation(BlockPos origin, Rotation rotation) {
    public static final BlockPos ANCHOR = new BlockPos(25, 3, 25);
    public static final BlockPos UPGRADE = new BlockPos(26, 3, 25);
    public static final List<BlockPos> SCREENS = BlockPos.betweenClosedStream(24, 3, 25, 27, 5, 25)
            .map(BlockPos::immutable).toList();

    private static final class Definition {
        private static final MysticProjectionStructure VALUE =
                MysticProjectionStructure.load("/ae2mm/structures/ae_energy_hub.json", false);
    }

    public static MysticProjectionStructure definition() { return Definition.VALUE; }

    public static EnergyHubFormation at(BlockPos anchor, Direction front) {
        var rotation = Arrays.stream(Rotation.values()).filter(value -> value.rotate(Direction.SOUTH) == front)
                .findFirst().orElseThrow();
        return new EnergyHubFormation(anchor.subtract(ANCHOR.rotate(rotation)), rotation);
    }

    public BlockPos position(BlockPos offset) { return origin.offset(offset.rotate(rotation)); }
    public BlockPos anchor() { return position(ANCHOR); }
}
