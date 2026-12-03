package com.appliedmoremachines;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

public final class BeeGeneBankBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<BeeGeneBankBlock> CODEC = simpleCodec(BeeGeneBankBlock::new);

    private static final net.minecraft.world.phys.shapes.VoxelShape SHAPE = net.minecraft.world.phys.shapes.Shapes.or(
            Block.box(0,0,0,16,3,16), Block.box(0,3,0,16,4,4), Block.box(0,3,12,16,4,16),
            Block.box(0,3,4,4,4,12), Block.box(12,3,4,16,4,12), Block.box(0,12,0,16,16,16),
            Block.box(0,4,2,2,12,14), Block.box(14,4,2,16,12,14), Block.box(3,4,14,13,12,16));
    @Override protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state,
            net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
        return switch (state.getValue(FACING)) { case EAST -> EAST_WEST; case SOUTH -> SOUTH_SHAPE; case WEST -> WEST_SHAPE; default -> SHAPE; };
    }
    private static final net.minecraft.world.phys.shapes.VoxelShape EAST_WEST = rotateShape(SHAPE);
    private static final net.minecraft.world.phys.shapes.VoxelShape SOUTH_SHAPE = rotateShape(EAST_WEST), WEST_SHAPE = rotateShape(SOUTH_SHAPE);
    private static net.minecraft.world.phys.shapes.VoxelShape rotateShape(net.minecraft.world.phys.shapes.VoxelShape shape) {
        var result = net.minecraft.world.phys.shapes.Shapes.empty();
        for (var box : shape.toAabbs()) result = net.minecraft.world.phys.shapes.Shapes.or(result,
                net.minecraft.world.phys.shapes.Shapes.box(1-box.maxZ,box.minY,box.minX,1-box.minZ,box.maxY,box.maxX));
        return result;
    }

    public BeeGeneBankBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override public MapCodec<BeeGeneBankBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new BeeGeneBankBlockEntity(pos, state); }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlockEntities.AE_BEE_GENE_BANK.get()) return null;
        return (world, pos, current, entity) -> ((BeeGeneBankBlockEntity) entity).serverTick();
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer instanceof Player player
                && level.getBlockEntity(pos) instanceof BeeGeneBankBlockEntity machine) machine.setOwner(player);
    }

    @Override protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof BeeGeneBankBlockEntity machine ? machine : null;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BeeGeneBankBlockEntity machine) player.openMenu(machine);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!level.isClientSide && !state.is(next.getBlock())
                && level.getBlockEntity(pos) instanceof BeeGeneBankBlockEntity machine) {
            machine.preservePoints();
            Containers.dropContents(level, pos, machine);
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, next, moving);
    }
}
