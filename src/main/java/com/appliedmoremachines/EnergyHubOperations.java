package com.appliedmoremachines;

import com.appliedmoremachines.power.EnergyHubData;
import com.appliedmoremachines.structure.EnergyHubFormation;
import com.appliedmoremachines.structure.StructureUnlocks;
import com.appliedmoremachines.structure.StructureUnlocks.Structure;
import com.appliedmoremachines.structure.MultiblockChunks;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

public final class EnergyHubOperations {
    private EnergyHubOperations() {}

    public static EnergyHubFormation placement(MultiblockDisplayBlockEntity display) {
        return EnergyHubFormation.at(display.getBlockPos(), display.getBlockState().getValue(MultiblockDisplayBlock.FACING));
    }

    public static boolean refresh(ServerLevel level, MultiblockDisplayBlockEntity anchor) {
        var formation = placement(anchor);
        var previous = anchor.energyHub();
        if (previous != null && !previous.anchor().equals(anchor.getBlockPos())) return true;
        if (previous != null && !previous.equals(formation)) invalidate(level, previous);
        boolean formed = mayForm(anchor)
                && wallAvailable(level, formation)
                && EnergyHubFormation.definition().matches(level, formation.origin(), formation.rotation());
        if (formed) formed = publish(level, formation, anchor, anchor.energyOwner());
        else if (previous != null && previous.equals(formation)) invalidate(level, formation);
        return formed;
    }

    static boolean maySelect(MultiblockDisplayBlockEntity display, UUID player) {
        return player != null && display.getLevel() instanceof ServerLevel level
                && (display.energyOwner() == null || display.energyOwner().equals(player)) && EnergyHubData.get(level, player).vacant();
    }

    static boolean mayForm(MultiblockDisplayBlockEntity display) {
        if (!(display.getLevel() instanceof ServerLevel level)) return false;
        UUID owner = display.energyOwner();
        if (owner == null || !StructureUnlocks.allowed(level, owner, Structure.ENERGY)) return false;
        var data = EnergyHubData.get(level, owner);
        data.migrateLegacy(level, display.getBlockPos());
        return data.vacant() || data.owns(level, display.getBlockPos());
    }

    private static boolean wallAvailable(ServerLevel level, EnergyHubFormation formation) {
        var front = formation.rotation().rotate(net.minecraft.core.Direction.SOUTH);
        for (var offset : EnergyHubFormation.SCREENS) {
            var pos = formation.position(offset);
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof MultiblockDisplayBlockEntity screen)
                    || screen.getBlockState().getValue(MultiblockDisplayBlock.FACING) != front
                    || !screen.canJoinEnergyHub(formation, offset)) return false;
        }
        return true;
    }

    private static boolean publish(ServerLevel level, EnergyHubFormation formation, MultiblockDisplayBlockEntity anchor, UUID owner) {
        if (owner == null || !EnergyHubData.get(level, owner).claim(level, formation.anchor())) return false;
        anchor.bindEnergyOwner(owner);
        MultiblockChunks.energyHub(level, formation);
        for (var offset : EnergyHubFormation.SCREENS) {
            if (level.getBlockEntity(formation.position(offset)) instanceof MultiblockDisplayBlockEntity screen)
                screen.updateEnergyHub(formation, offset, true, level.getGameTime());
        }
        return true;
    }

    static void remove(MultiblockDisplayBlockEntity screen) {
        if (!(screen.getLevel() instanceof ServerLevel level)) return;
        if (screen.role() == MultiblockDisplayBlockEntity.Role.ENERGY_HUB_CONTROLLER) {
            var wallet = screen.energyWallet();
            if (wallet == null && screen.energyOwner() == null) {
                var legacy = EnergyHubData.get(level);
                if (legacy.owns(level, screen.getBlockPos())) wallet = legacy;
            }
            if (wallet != null) {
                wallet.keepOverflow(screen.generator().takeUnstoredCredit());
                wallet.release(level, screen.getBlockPos());
            }
        }
        if (screen.energyHub() != null) invalidate(level, screen.energyHub());
        else if (screen.role() == MultiblockDisplayBlockEntity.Role.ENERGY_HUB_CONTROLLER)
            MultiblockChunks.removeEnergyHub(level, screen.getBlockPos());
    }

    private static void invalidate(ServerLevel level, EnergyHubFormation formation) {
        MultiblockChunks.removeEnergyHub(level, formation.anchor());
        for (BlockPos offset : EnergyHubFormation.SCREENS) {
            var pos = formation.position(offset);
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof MultiblockDisplayBlockEntity screen
                    && formation.equals(screen.energyHub()))
                screen.updateEnergyHub(formation, offset, false, level.getGameTime());
        }
    }

    static void place(MultiblockDisplayBlockEntity display, Player player) {
        if (!(display.getLevel() instanceof ServerLevel level) || display.formed() || !display.mayUseStructure(player, Structure.ENERGY)
                || !(display.canOpenSetup() && maySelect(display, player.getUUID())
                || display.role() == MultiblockDisplayBlockEntity.Role.ENERGY_HUB_CONTROLLER && display.mayManageEnergy(player) && mayForm(display))) return;
        var owner = player.getUUID();
        var formation = placement(display);
        MysticProjectionOperations.placeBlueprint(display, player, EnergyHubFormation.definition(),
                formation.origin(), formation.rotation(), "energy_hub",
                () -> (maySelect(display, owner) || display.mayManageEnergy(player) && mayForm(display))
                        && wallAvailable(level, formation), () -> publish(level, formation, display, owner));
    }

    static void dismantle(MultiblockDisplayBlockEntity display, Player player) {
        if (!(display.getLevel() instanceof ServerLevel level) || !display.mayManageEnergy(player) || !display.formed()
                || display.energyHub() == null || !refresh(level, display)) return;
        var formation = display.energyHub();
        var retained = Set.of(formation.anchor(), formation.position(EnergyHubFormation.UPGRADE));
        MysticProjectionOperations.dismantleBlueprint(display, player, EnergyHubFormation.definition(),
                formation.origin(), formation.rotation(), retained, "energy_hub", () -> invalidate(level, formation));
    }
}
