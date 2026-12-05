package com.appliedmoremachines;

import appeng.util.InteractionUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

final class MachineWrenchInteraction {
    private static final ItemAbility WRENCH = ItemAbility.get("wrench");
    private static final ItemAbility WRENCH_DISMANTLE = ItemAbility.get("wrench_dismantle");
    private static final ThreadLocal<Target> DISMANTLING = new ThreadLocal<>();

    private record Target(ServerPlayer player, Level level, BlockPos pos, Block block) {}

    private MachineWrenchInteraction() {}

    static boolean isWrench(ItemStack stack) {
        return !stack.isEmpty() && (InteractionUtil.canWrenchDisassemble(stack)
                || stack.canPerformAction(WRENCH) || stack.canPerformAction(WRENCH_DISMANTLE));
    }

    static void rightClick(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        var level = event.getLevel();
        var wrench = event.getItemStack();
        if (event.isCanceled() || !player.isShiftKeyDown() || player.isSpectator()
                || event.getHand() == InteractionHand.OFF_HAND && !player.getMainHandItem().isEmpty()
                || !isWrench(wrench)) return;

        var hit = event.getPos();
        if (!level.hasChunkAt(hit)) return;
        var pos = hit;
        var state = level.getBlockState(hit);
        if (state.is(Blocks.LIGHTNING_ROD) && WorldInteractionBlock.attached(level, hit)) {
            pos = hit.below();
            state = level.getBlockState(pos);
        }
        if (!ModBlocks.isMachine(state.getBlock())) return;
        // Consume denied disassembly too, so a later wrench handler cannot bypass the permission checks.
        if (event.getUseBlock().isFalse() || event.getUseItem().isFalse() || !player.getAbilities().mayBuild
                || !level.getWorldBorder().isWithinBounds(pos) || !level.mayInteract(player, hit)
                || !player.mayUseItemAt(hit, event.getFace(), wrench) || !level.mayInteract(player, pos)
                || state.getBlock() instanceof WorldInteractionBlock && state.getValue(WorldInteractionBlock.ROD)
                && WorldInteractionBlock.attached(level, pos.above()) && !level.mayInteract(player, pos.above())) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            return;
        }

        var result = InteractionResult.sidedSuccess(level.isClientSide);
        if (player instanceof ServerPlayer serverPlayer && !level.isClientSide) {
            var previous = DISMANTLING.get();
            DISMANTLING.set(new Target(serverPlayer, level, pos.immutable(), state.getBlock()));
            try {
                if (!serverPlayer.gameMode.destroyBlock(pos) || level.getBlockState(pos).getBlock() == state.getBlock())
                    result = InteractionResult.FAIL;
            } finally {
                if (previous == null) DISMANTLING.remove();
                else DISMANTLING.set(previous);
            }
        }
        event.setCancellationResult(result);
        event.setCanceled(true);
    }

    static void harvest(PlayerEvent.HarvestCheck event) {
        var target = DISMANTLING.get();
        // Some machines require a pickaxe. The wrench qualifies only for this one dismantle.
        if (target != null && target.player() == event.getEntity() && target.level() == event.getLevel()
                && target.pos().equals(event.getPos()) && target.block() == event.getTargetBlock().getBlock())
            event.setCanHarvest(true);
    }
}
