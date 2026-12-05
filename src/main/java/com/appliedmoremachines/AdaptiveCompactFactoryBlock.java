package com.appliedmoremachines;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Adaptive recipe machine with six-sided ME and input capabilities. */
public final class AdaptiveCompactFactoryBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<AdaptiveCompactFactoryBlock> CODEC = simpleCodec(AdaptiveCompactFactoryBlock::new);
    public static final BooleanProperty ONLINE = BooleanProperty.create("online");

    public AdaptiveCompactFactoryBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ONLINE, false));
    }
    @Override public MapCodec<AdaptiveCompactFactoryBlock> codec() { return CODEC; }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ONLINE);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AdaptiveCompactFactoryBlockEntity(pos, state);
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlockEntities.AE_ADAPTIVE_COMPACT_FACTORY.get()) return null;
        return (world, pos, current, entity) -> ((AdaptiveCompactFactoryBlockEntity) entity).serverTick();
    }
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer instanceof Player player
                && level.getBlockEntity(pos) instanceof AdaptiveCompactFactoryBlockEntity machine) {
            machine.getMainNode().setOwningPlayer(player);
        }
    }

    @Override protected net.minecraft.world.MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof AdaptiveCompactFactoryBlockEntity machine ? machine : null;
    }
    @Override protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level,
            BlockPos pos, Player player, net.minecraft.world.phys.BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof AdaptiveCompactFactoryBlockEntity machine)
            machine.openMachineMenu(player);
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!level.isClientSide && !state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof AdaptiveCompactFactoryBlockEntity machine) {
            for (var extra : machine.takeExtraDrops()) com.appliedmoremachines.processing.AltarInputs.splitForExit(extra, stack ->
                net.minecraft.world.Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack));
            for (int i = 0; i < machine.getContainerSize(); i++) com.appliedmoremachines.processing.AltarInputs.splitForExit(machine.getItem(i), stack ->
                net.minecraft.world.Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack));
            machine.clearContent(); level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, next, moving);
    }
}
