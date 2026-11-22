package com.appliedmoremachines.world;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class WorldInteractionItems {
    public static final String ID = "ae_world_interaction_machine";
    public static final int INPUT = 0;
    public static final int OUTPUT = 9;
    public static final int UPGRADE = 12;
    public static final int SIZE = UPGRADE + 4;
    private static final ResourceLocation SPEED = ResourceLocation.parse("ae2:speed_card");
    private static final ResourceLocation OVERCLOCK = ResourceLocation.parse("ae2cs:overload_card");

    private WorldInteractionItems() {}

    public static int speedSteps(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return SPEED.equals(id) ? 1 : OVERCLOCK.equals(id) ? 2 : 0;
    }
}
