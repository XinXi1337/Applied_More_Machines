package com.appliedmoremachines;

import com.appliedmoremachines.world.WorldInteractionItems;
import com.appliedmoremachines.world.WorldGravity;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class WorldInteractionUpgradeInteraction {
    private WorldInteractionUpgradeInteraction() {}

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled()) return;
        var player = event.getEntity();
        var level = event.getLevel();
        var held = event.getItemStack();
        if (event.getUseBlock() == TriState.FALSE || event.getUseItem() == TriState.FALSE
                || player.isSpectator() || !player.getAbilities().mayBuild || !level.mayInteract(player, event.getPos())
                || !player.mayUseItemAt(event.getPos(), event.getHitVec().getDirection(), held)
                || !(level.getBlockEntity(event.getPos()) instanceof WorldInteractionBlockEntity grower)) return;
        int gravity = WorldGravity.upgrade(held);
        if (gravity != 0) {
            if (!level.isClientSide && grower.installGravityUpgrade(gravity)) held.shrink(1);
        } else if (!player.isShiftKeyDown() || WorldInteractionItems.speedSteps(held) == 0) return;
        else if (!level.isClientSide) {
            int installed = grower.installUpgradeCards(held);
            if (!player.getAbilities().instabuild) held.shrink(installed);
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }
}
