package com.appliedmoremachines.mixin;

import appeng.api.config.Actionable;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.crafting.execution.CraftingCpuLogic;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import com.appliedmoremachines.quests.QuestDetectorSignals;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = CraftingCpuLogic.class, remap = false)
abstract class QuestDetectorCpuMixin {
    @Shadow @Final CraftingCPUCluster cluster;

    @WrapOperation(method = "insert", at = @At(value = "INVOKE",
            target = "Lappeng/crafting/inv/ListCraftingInventory;insert(Lappeng/api/stacks/AEKey;JLappeng/api/config/Actionable;)V"))
    private void ae2mm$intermediate(ListCraftingInventory inventory, AEKey key, long amount, Actionable mode, Operation<Void> original) {
        original.call(inventory, key, amount, mode);
        if (mode == Actionable.MODULATE && amount > 0 && key instanceof AEItemKey item) {
            QuestDetectorSignals.receivedByCpu(cluster.getGrid(), item, inventory.list.get(item));
        }
    }
}
