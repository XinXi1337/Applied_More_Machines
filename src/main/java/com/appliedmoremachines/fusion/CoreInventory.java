package com.appliedmoremachines.fusion;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public interface CoreInventory extends Container {
    Level getLevel();
    boolean isResult();
    boolean isWorking();
    int unlockedSlots();
    int slotLimit(int slot, ItemStack stack);
    void restoreResultFlag(boolean value);
    ContainerData getOutputSettings();

    static int materialLimit(ItemStack stack, int machines) {
        int nativeLimit = stack.getMaxStackSize();
        return nativeLimit == 1 ? 1 : nativeLimit * machines;
    }

    default int parallelLimit() { return 1; }

}
