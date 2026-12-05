package com.appliedmoremachines;

import com.appliedmoremachines.structure.ImmersiveTowerFormation;
import com.appliedmoremachines.structure.MultiblockChunks;
import com.appliedmoremachines.structure.StructureUnlocks;
import com.appliedmoremachines.structure.StructureUnlocks.Structure;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Rotation;

public final class ImmersiveTowerOperations {
    private ImmersiveTowerOperations() {}

    public static ImmersiveTowerFormation placement(MultiblockDisplayBlockEntity display) {
        if (display.immersiveTower() != null && display.immersiveTower().anchor().equals(display.getBlockPos())) return display.immersiveTower();
        if (display.towerViewRotation() != null) return ImmersiveTowerFormation.at(display.getBlockPos(), display.towerViewRotation());
        return ImmersiveTowerFormation.at(display.getBlockPos(), display.getBlockState().getValue(MultiblockDisplayBlock.FACING));
    }

    public static boolean refresh(ServerLevel level, MultiblockDisplayBlockEntity display) {
        var previous = display.immersiveTower();
        if (previous != null) {
            if (!previous.anchor().equals(display.getBlockPos())) return true;
            if (matches(level, previous)) {
                publish(level, previous, true);
                return true;
            }
            invalidate(level, previous);
            return false;
        }
        var facing = placement(display);
        if (tryForm(level, facing)) return true;
        // 屏幕朝向只用于搭建，手动调整后仍能重新识别同一座塔。
        for (var rotation : Rotation.values()) {
            if (rotation != facing.rotation() && tryForm(level, ImmersiveTowerFormation.at(display.getBlockPos(), rotation))) return true;
        }
        return false;
    }

    private static boolean tryForm(ServerLevel level, ImmersiveTowerFormation formation) {
        if (!matches(level, formation)) return false;
        publish(level, formation, true);
        return true;
    }

    private static boolean matches(ServerLevel level, ImmersiveTowerFormation formation) {
        return level.getBlockEntity(formation.anchor()) instanceof MultiblockDisplayBlockEntity anchor
                && StructureUnlocks.allowed(level, anchor.formationOwner(), Structure.TOWER) && wallAvailable(level, formation)
                && ImmersiveTowerFormation.definition().matches(level, formation.origin(), formation.rotation());
    }

    private static boolean wallAvailable(ServerLevel level, ImmersiveTowerFormation formation) {
        for (int i = 0; i < ImmersiveTowerFormation.SCREENS.size(); i++) {
            var pos = formation.screen(i);
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof MultiblockDisplayBlockEntity screen)
                    || !screen.canJoinImmersiveTower(formation, i)) return false;
        }
        return true;
    }

    static void place(MultiblockDisplayBlockEntity display, Player player) {
        if (!(display.getLevel() instanceof ServerLevel level) || display.formed()
                || !(display.canOpenSetup() || display.role() == MultiblockDisplayBlockEntity.Role.IMMERSIVE_TOWER_CONTROLLER)
                || !display.mayUseStructure(player, Structure.TOWER)) return;
        var formation = placement(display);
        MysticProjectionOperations.placeBlueprint(display, player, ImmersiveTowerFormation.definition(),
                formation.origin(), formation.rotation(), "immersive_tower", true,
                () -> wallAvailable(level, formation), () -> {
                    if (display.formationOwner() == null) display.setOwner(player);
                    publish(level, formation, true);
                });
    }

    static boolean confirmWork(MultiblockDisplayBlockEntity anchor) {
        return anchor.formed() && anchor.immersiveTower() != null && anchor.getLevel() instanceof ServerLevel level && refresh(level, anchor);
    }

    static void dismantle(MultiblockDisplayBlockEntity anchor, Player player) {
        if (!confirmWork(anchor) || !(anchor.getLevel() instanceof ServerLevel level)) return;
        var formation = anchor.immersiveTower();
        MysticProjectionOperations.dismantleBlueprint(anchor, player, ImmersiveTowerFormation.definition(), formation.origin(),
                formation.rotation(), java.util.Set.of(formation.anchor()), "immersive_tower", () -> invalidate(level, formation));
    }

    static void remove(MultiblockDisplayBlockEntity screen) {
        if (!(screen.getLevel() instanceof ServerLevel level)) return;
        if (screen.immersiveTower() != null) invalidate(level, screen.immersiveTower());
        else if (screen.role() == MultiblockDisplayBlockEntity.Role.IMMERSIVE_TOWER_CONTROLLER)
            MultiblockChunks.removeImmersiveTower(level, screen.getBlockPos());
    }

    private static void invalidate(ServerLevel level, ImmersiveTowerFormation formation) {
        MultiblockChunks.removeImmersiveTower(level, formation.anchor());
        publish(level, formation, false);
    }

    private static void publish(ServerLevel level, ImmersiveTowerFormation formation, boolean active) {
        if (active) MultiblockChunks.immersiveTower(level, formation);
        for (int i = 0; i < ImmersiveTowerFormation.SCREENS.size(); i++) {
            var pos = formation.screen(i);
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof MultiblockDisplayBlockEntity screen
                    && (active || formation.equals(screen.immersiveTower()))) {
                screen.updateImmersiveTower(formation, i, active, level.getGameTime());
            }
        }
    }
}
