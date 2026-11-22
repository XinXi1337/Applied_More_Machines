package com.appliedmoremachines.automation;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

public final class BulkItemExport {
    private BulkItemExport() {}

    /** Return only the rejected balance. Each offer respects the item's native stack limit. */
    public static ItemStack insert(IItemHandler target, ItemStack product) {
        int remaining = product.getCount();
        int limit = product.getMaxStackSize();
        int slots = target.getSlots();
        // Top off occupied compatible slots first, then visit the empty ones.
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            for (int slot = 0; slot < slots && remaining > 0; slot++) {
                var present = target.getStackInSlot(slot);
                if (pass == 0 ? !ItemStack.isSameItemSameComponents(present, product) : !present.isEmpty()) continue;
                while (remaining > 0) {
                    int offered = Math.min(remaining, limit);
                    var rejected = target.insertItem(slot, product.copyWithCount(offered), false);
                    int accepted = Math.clamp(offered - rejected.getCount(), 0, offered);
                    if (accepted == 0) break;
                    remaining -= accepted;
                }
            }
        }
        return product.copyWithCount(remaining);
    }
}
