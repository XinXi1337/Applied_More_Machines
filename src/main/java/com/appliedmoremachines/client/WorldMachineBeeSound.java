package com.appliedmoremachines.client;

import com.appliedmoremachines.WorldInteractionBlockEntity;
import com.appliedmoremachines.world.WorldRecipes.Kind;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

final class WorldMachineBeeSound extends AbstractTickableSoundInstance {
    private static final WeakHashMap<WorldInteractionBlockEntity, WorldMachineBeeSound> SOUNDS = new WeakHashMap<>();
    private final WeakReference<WorldInteractionBlockEntity> machineRef;

    private WorldMachineBeeSound(WorldInteractionBlockEntity machine) {
        super(SoundEvents.BEE_LOOP, SoundSource.BLOCKS, RandomSource.create());
        this.machineRef = new WeakReference<>(machine);
        looping = true;
        volume = .65f;
        var pos = machine.getBlockPos();
        x = pos.getX() + .5;
        y = pos.getY() + .5;
        z = pos.getZ() + .5;
    }

    static void update(WorldInteractionBlockEntity machine) {
        if (machine.effectsDisabled() || machine.displayKind() != Kind.BEE) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.distanceToSqr(machine.getBlockPos().getCenter()) > 16 * 16) return;
        var manager = mc.getSoundManager();
        var previous = SOUNDS.get(machine);
        if (previous != null && manager.isActive(previous)) return;
        var sound = new WorldMachineBeeSound(machine);
        SOUNDS.put(machine, sound);
        manager.play(sound);
    }

    @Override public void tick() {
        var mc = Minecraft.getInstance();
        var machine = machineRef.get();
        if (machine == null || machine.isRemoved() || machine.getLevel() != mc.level
                || machine.effectsDisabled() || machine.displayKind() != Kind.BEE
                || mc.player == null || mc.player.distanceToSqr(machine.getBlockPos().getCenter()) > 16 * 16) {
            SOUNDS.remove(machine, this);
            stop();
        }
    }
}
