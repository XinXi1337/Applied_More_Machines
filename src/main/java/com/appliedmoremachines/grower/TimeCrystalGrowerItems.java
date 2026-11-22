package com.appliedmoremachines.grower;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public final class TimeCrystalGrowerItems {
    public static final String ID = "ae_time_crystal_grower";
    public static final int INPUT = 0;
    public static final int OUTPUT = 1;
    public static final int UPGRADE = 2;
    public static final int SIZE = UPGRADE + 4;
    public static final int FINAL_STAGE = 3;
    public static final int BASE_TICKS = 160;
    public static final int STAGE_COST = 64_000;
    private static final ResourceLocation BUDDING = ResourceLocation.parse("justdirethings:time_crystal_budding_block");
    private static final ResourceLocation SPEED = ResourceLocation.parse("ae2:speed_card");
    private static final ResourceLocation OVERCLOCK = ResourceLocation.parse("ae2cs:overload_card");

    private TimeCrystalGrowerItems() {}

    private static IntegerProperty stageProperty(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)
                || !BUDDING.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) return null;
        return blockItem.getBlock().getStateDefinition().getProperty("stage") instanceof IntegerProperty stage
                && stage.getPossibleValues().contains(FINAL_STAGE) ? stage : null;
    }

    public static int stage(ItemStack stack) {
        var property = stageProperty(stack);
        if (property == null) return -1;
        var state = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
        var value = state.get(property);
        return value != null ? value : state.properties().containsKey(property.getName()) ? -1 : 0;
    }

    public static boolean isMaterial(ItemStack stack) {
        int stage = stage(stack);
        return stage >= 0 && stage < FINAL_STAGE;
    }

    public static ItemStack withStage(ItemStack stack, int stage) {
        var property = stageProperty(stack);
        if (property == null || !property.getPossibleValues().contains(stage)) return ItemStack.EMPTY;
        var result = stack.copyWithCount(1);
        var state = result.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
        result.set(DataComponents.BLOCK_STATE, state.with(property, stage));
        return result;
    }

    public static int speedSteps(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return SPEED.equals(id) ? 1 : OVERCLOCK.equals(id) ? 2 : 0;
    }
}
