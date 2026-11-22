package com.appliedmoremachines;

import com.appliedmoremachines.world.WorldInteractionItems;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class WorldInteractionUpgradeInteraction {
    private WorldInteractionUpgradeInteraction() {}

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled()) return;
        var player = event.getEntity();
        var level = event.getLevel();
        var held = event.getItemStack();
        if (!player.isShiftKeyDown() || player.isSpectator() || !player.getAbilities().mayBuild
                || WorldInteractionItems.speedSteps(held) == 0 || !level.mayInteract(player, event.getPos())
                || !player.mayUseItemAt(event.getPos(), event.getHitVec().getDirection(), held)
                || !(level.getBlockEntity(event.getPos()) instanceof WorldInteractionBlockEntity grower)) return;
        if (!level.isClientSide) {
            int installed = grower.installUpgradeCards(held);
            if (!player.getAbilities().instabuild) held.shrink(installed);
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }
}
