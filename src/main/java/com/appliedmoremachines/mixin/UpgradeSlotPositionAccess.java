package com.appliedmoremachines.mixin;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Slot.class)
public interface UpgradeSlotPositionAccess {
    @Mutable @Accessor("y") void ae2mm$setY(int y);
}
