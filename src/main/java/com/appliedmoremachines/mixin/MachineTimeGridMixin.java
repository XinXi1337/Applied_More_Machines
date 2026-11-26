package com.appliedmoremachines.mixin;

import appeng.api.networking.IGridNode;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.me.service.TickManagerService;
import com.appliedmoremachines.processing.MachineTime;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = TickManagerService.class, remap = false)
abstract class MachineTimeGridMixin {
    @WrapOperation(method = "unsafeTickingRequest", at = @At(value = "INVOKE", target =
            "Lappeng/api/networking/ticking/IGridTickable;tickingRequest(Lappeng/api/networking/IGridNode;I)Lappeng/api/networking/ticking/TickRateModulation;"))
    private TickRateModulation ae2mm$scheduled(IGridTickable tickable, IGridNode node, int elapsed,
            Operation<TickRateModulation> original) {
        if (tickable instanceof BlockEntity entity && entity instanceof MachineTime.Target) {
            return MachineTime.scheduled(entity, TickRateModulation.SAME, () -> original.call(tickable, node, elapsed));
        }
        return original.call(tickable, node, elapsed);
    }
}
