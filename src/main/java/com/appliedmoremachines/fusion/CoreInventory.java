package com.appliedmoremachines.fusion;

import static com.appliedmoremachines.CraftingCoreBlockEntity.*;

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

    default void arrangeAutomaticInputs() {
        var level = getLevel();
        if (level == null || isResult() || isWorking()) return;
        var recipes = CoreRecipes.get(level);
        for (var recipe : recipes) if (recipe.prepare(level, level.registryAccess(), this) != null) return;
        for (var recipe : recipes) {
            var layout = recipe.automaticLayout(level, level.registryAccess(), this);
            if (layout == null) continue;
            for (int slot = 0; slot < INPUT_COUNT; slot++) setItem(slot, layout.get(slot).copy());
            setItem(CENTER_SLOT, layout.get(CENTER_SLOT).copy());
            return;
        }
    }
}
