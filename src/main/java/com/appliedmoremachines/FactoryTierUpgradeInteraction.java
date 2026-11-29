package com.appliedmoremachines;

import com.appliedmoremachines.factory.FactoryMachineTiers;
import com.appliedmoremachines.factory.FactoryRecipes;
import com.appliedmoremachines.factory.FactoryStructures;
import com.appliedmoremachines.factory.FactoryTierUpgradePlan;
import com.appliedmoremachines.integration.FactoryMachineReplacement;
import com.appliedmoremachines.structure.MultiblockChunks;
import java.util.ArrayList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class FactoryTierUpgradeInteraction {
    private FactoryTierUpgradeInteraction() {}
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        var itemId = BuiltInRegistries.ITEM.getKey(held.getItem());
        var tier = FactoryMachineTiers.installer(itemId);
        if ((tier != null || itemId.getNamespace().equals("mekanism") && itemId.getPath().endsWith("_tier_installer"))
                && event.getLevel() instanceof ServerLevel server && targetsStructureMachine(server, event.getPos())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            event.getEntity().displayClientMessage(Component.translatable("gui.ae2mm.factory_upgrade.controller_only"), true);
            return;
        }
        if (tier == null || !(event.getLevel().getBlockEntity(event.getPos()) instanceof FactoryControllerBlockEntity controller)) return;
        var player = event.getEntity();
        if (player.isSpectator() || !player.getAbilities().mayBuild
                || !event.getLevel().mayInteract(player, event.getPos())
                || !player.mayUseItemAt(event.getPos(), event.getHitVec().getDirection(), held)) return;
        if (event.getLevel() instanceof ServerLevel level) {
            var result = upgrade(level, controller, player, held, tier);
            player.displayClientMessage(Component.translatable("gui.ae2mm.factory_upgrade."
                    + result.name().toLowerCase(java.util.Locale.ROOT), Component.translatable(tier.translationKey()), tier.cost()), true);
        }
        // Consume successful and refused attempts, preventing item fallback or the controller menu opening.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
    }

    private static FactoryTierUpgradePlan.Result upgrade(ServerLevel level, FactoryControllerBlockEntity controller,
            Player player, ItemStack held, FactoryMachineTiers.Tier tier) {
        FactoryStructures.refresh(controller);
        var engine = controller.processor();
        var formation = controller.formation();
        if (engine == null || formation == null) return FactoryTierUpgradePlan.Result.NOT_FORMED;
        var view = FactoryStructures.view(level);
        var plan = FactoryTierUpgradePlan.plan(view, formation, tier, held.getCount(), engine.hasWork(),
                BuiltInRegistries.BLOCK::containsKey, engine.paidTiers());
        if (plan.result() != FactoryTierUpgradePlan.Result.SUCCESS) return plan.result();
        if (!ModList.get().isLoaded("mekanism")) return FactoryTierUpgradePlan.Result.NO_TARGET;
        var replacements = new ArrayList<FactoryMachineReplacement>();
        for (var change : plan.changes()) {
            if (!level.mayInteract(player, change.pos()) || !player.mayUseItemAt(change.pos(), eventFace(controller), held)
                    || !FactoryMachineReplacement.accessible(level, change.pos(), player)) return FactoryTierUpgradePlan.Result.ACCESS;
            try {
                var replacement = FactoryMachineReplacement.prepare(level, change);
                if (replacement == null) return FactoryTierUpgradePlan.Result.FAILED;
                replacements.add(replacement);
            } catch (RuntimeException ex) {
                AppliedMoreMachines.LOGGER.warn("Cannot prepare factory machine upgrade at {}", change.pos(), ex);
                return FactoryTierUpgradePlan.Result.FAILED;
            }
        }
        if (!FactoryTierUpgradePlan.commit(replacements, () -> formation.equals(controller.formation())
                && FactoryMachineTiers.effective(view, formation, tier.paymentBit()) == tier
                && engine.consumeTierInstaller(tier, held))) return FactoryTierUpgradePlan.Result.FAILED;
        replacements.forEach(FactoryMachineReplacement::finish);
        FactoryRecipes.invalidate();
        FactoryStructures.refresh(controller);
        return FactoryTierUpgradePlan.Result.SUCCESS;
    }

    private static boolean targetsStructureMachine(ServerLevel level, net.minecraft.core.BlockPos pos) {
        if (MultiblockChunks.isFactoryMachine(level, pos)) return true;
        if (!ModList.get().isLoaded("mekanism")) return false;
        var main = FactoryMachineReplacement.boundingMaster(level, pos);
        return main != null && MultiblockChunks.isFactoryMachine(level, main);
    }

    private static net.minecraft.core.Direction eventFace(FactoryControllerBlockEntity controller) {
        return controller.getBlockState().getValue(FactoryComponentBlock.FACING);
    }
}
