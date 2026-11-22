package com.appliedmoremachines.mixin;
import com.appliedmoremachines.WorldInteractionBlock;
import com.appliedmoremachines.WorldInteractionBlockEntity;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(LightningRodBlock.class)
abstract class WorldRodMixin {
    @Inject(method="onLightningStrike",at=@At("TAIL"))
    private void ae2mm$strike(BlockState rod, Level level, BlockPos pos, CallbackInfo ci) {
        if (!level.isClientSide && rod.getValue(LightningRodBlock.FACING)==Direction.UP && level.getBlockEntity(pos.below()) instanceof WorldInteractionBlockEntity machine && machine.getBlockState().getValue(WorldInteractionBlock.ROD)) machine.onRodStrike();
    }
}
