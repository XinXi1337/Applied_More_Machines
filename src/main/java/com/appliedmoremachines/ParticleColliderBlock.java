package com.appliedmoremachines;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ParticleColliderBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final String ID = "ae_particle_collider";
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 26);
    private static final MapCodec<ParticleColliderBlock> CODEC = simpleCodec(ParticleColliderBlock::new);
    private static final int CENTER = 13, FOOT = 4;
    private static final BlockPos[] OFFSETS = new BlockPos[27];
    private static final VoxelShape[][] SHAPES = createShapes();
    static final List<BlockPos> PORT_OFFSETS = ports();
    private static final ThreadLocal<Removal> REMOVING = new ThreadLocal<>();

    private record Removal(Level level, BlockPos center, Removal outer) {
        boolean contains(Level world, BlockPos pos) {
            for (var entry = this; entry != null; entry = entry.outer)
                if (entry.level == world && entry.center.equals(pos)) return true;
            return false;
        }
    }

    public ParticleColliderBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(PART, CENTER));
    }

    @Override protected MapCodec<ParticleColliderBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, PART); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()).setValue(PART, FOOT);
    }

    @Override protected RenderShape getRenderShape(BlockState state) {
        return state.getValue(PART) == CENTER ? RenderShape.MODEL : RenderShape.INVISIBLE;
    }

    public static boolean isCore(BlockState state) { return state.getValue(PART)==CENTER; }
    public static boolean hasMachineEntity(BlockState state) { return isCore(state) || !portSides(state).isEmpty(); }
    static BlockPos center(BlockPos pos,BlockState state) { return pos.subtract(OFFSETS[state.getValue(PART)]); }

    static EnumSet<Direction> portSides(BlockState state) {
        var offset=OFFSETS[state.getValue(PART)];
        var sides=EnumSet.noneOf(Direction.class);
        if (offset.getY()==-1) {
            if (offset.getX()!=0) sides.add(offset.getX()<0?Direction.WEST:Direction.EAST);
            if (offset.getZ()!=0) sides.add(offset.getZ()<0?Direction.NORTH:Direction.SOUTH);
        }
        return sides;
    }

    private static List<BlockPos> ports() {
        var list=new ArrayList<BlockPos>();
        for (var off:OFFSETS) if (off.getY()==-1 && (off.getX()!=0 || off.getZ()!=0)) list.add(off);
        return List.copyOf(list);
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {
        return hasMachineEntity(state)?new ParticleColliderBlockEntity(pos,state):null;
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
        return !level.isClientSide && isCore(state) && type==ModBlockEntities.AE_PARTICLE_COLLIDER.get()
                ? (world,pos,block,entity)->((ParticleColliderBlockEntity)entity).serverTick() : null;
    }

    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
        if (!level.isClientSide && placer instanceof Player player) {
            var center=center(pos,state);
            if (level.getBlockEntity(center) instanceof ParticleColliderBlockEntity be) be.setOwner(player);
            for (var off:PORT_OFFSETS) if (level.getBlockEntity(center.offset(off)) instanceof ParticleColliderBlockEntity port) port.setOwner(player);
        }
    }

    @Override protected InteractionResult useWithoutItem(BlockState state,Level world,BlockPos pos,Player player,BlockHitResult hit) {
        var center=center(pos,state);
        if (!world.hasChunkAt(center) || !world.mayInteract(player,center) || player.isSpectator()) return InteractionResult.PASS;
        if (world.isClientSide) return InteractionResult.SUCCESS;
        if (world.getBlockEntity(center) instanceof ParticleColliderBlockEntity be && be.stillValid(player)) {
            player.openMenu(be); return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        var offset = OFFSETS[state.getValue(PART)].rotate(rotation);
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING))).setValue(PART, part(offset));
    }

    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        var offset = OFFSETS[state.getValue(PART)];
        var mirrored = switch (mirror) {
            case FRONT_BACK -> new BlockPos(-offset.getX(), offset.getY(), offset.getZ());
            case LEFT_RIGHT -> new BlockPos(offset.getX(), offset.getY(), -offset.getZ());
            default -> offset;
        };
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING))).setValue(PART, part(mirrored));
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(FACING).get2DDataValue()][state.getValue(PART)];
    }

    @Override public boolean onDestroyedByPlayer(BlockState state, Level world, BlockPos pos, Player player,
            boolean willHarvest, FluidState fluid) {
        if (!world.isClientSide && !mayRemove(world, player, pos, state)) return false;
        return super.onDestroyedByPlayer(state, world, pos, player, willHarvest, fluid);
    }

    boolean mayRemove(Level world, Player player, BlockPos pos, BlockState state) {
        var center = pos.subtract(OFFSETS[state.getValue(PART)]);
        for (int part = 0; part < OFFSETS.length; part++) {
            var member = center.offset(OFFSETS[part]);
            if (!world.hasChunkAt(member)) return false;
            if (world.getBlockState(member) == state.setValue(PART, part)
                    && (!world.getWorldBorder().isWithinBounds(member) || !world.mayInteract(player, member))) return false;
        }
        return true;
    }

    @Override protected void onRemove(BlockState state, Level world, BlockPos pos, BlockState replacement, boolean moved) {
        if (world instanceof ServerLevel server && !world.restoringBlockSnapshots && !state.is(replacement.getBlock())
                && isCore(state) && world.getBlockEntity(pos) instanceof ParticleColliderBlockEntity core) core.drop(server);
        super.onRemove(state, world, pos, replacement, moved);
        if (world.isClientSide || world.restoringBlockSnapshots || state.is(replacement.getBlock())) return;
        var center = pos.subtract(OFFSETS[state.getValue(PART)]);
        var previous = REMOVING.get();
        if (previous != null && previous.contains(world, center)) return;
        REMOVING.set(new Removal(world, center, previous));
        try {
            for (int part = 0; part < OFFSETS.length; part++) {
                var member = center.offset(OFFSETS[part]);
                if (!member.equals(pos) && world.getBlockState(member) == state.setValue(PART, part))
                    world.removeBlock(member, false);
            }
        } finally {
            if (previous == null) REMOVING.remove();
            else REMOVING.set(previous);
        }
    }

    private static int part(BlockPos offset) {
        return (offset.getY()+1)*9 + (offset.getZ()+1)*3 + offset.getX()+1;
    }

    private static VoxelShape[][] createShapes() {
        // 碰撞轮廓按本体、球芯和夹臂分段，并在每个占位方块边界裁切
        double[][] boxes = {
                {-16,-16,-9, -11,-14,25}, {27,-16,-9, 32,-14,25},
                {-14,-14,-14, 30,-8,30}, {-13,-8,-13, 29,-6,29},
                {-5,-8.8,-3, 21,-7,19}, {1,-7.2,1, 15,-5,15}, {4,-5,4, 12,0,12},
                {4,0,4, 12,20,12}, {0,2,2, 16,18,14}, {-2,6,4, 18,14,12}, {4,6,-2, 12,14,18},
                {14,15,3, 21,22.5,13}, {19,18.3,2.6, 25,25,13.5}, {22,21,2.6, 27.5,26,13.5},
                {-4,-2.7,3, 3,4.8,13}, {-8,-6.7,2.6, -2,-0.4,13.5}, {-11.1,-8,2.6, -5.4,-3,13.5}
        };
        var shapes = new VoxelShape[4][OFFSETS.length];
        for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
            var offset = new BlockPos(x, y, z);
            int part = part(offset);
            OFFSETS[part] = offset;
            for (var direction : Direction.Plane.HORIZONTAL) {
                var shape = Shapes.empty();
                for (var box : boxes) {
                    double x0 = box[0], x1 = box[3], z0 = box[2], z1 = box[5];
                    switch (direction) {
                        case EAST -> { x0 = 16-box[5]; x1 = 16-box[2]; z0 = box[0]; z1 = box[3]; }
                        case SOUTH -> { x0 = 16-box[3]; x1 = 16-box[0]; z0 = 16-box[5]; z1 = 16-box[2]; }
                        case WEST -> { x0 = box[2]; x1 = box[5]; z0 = 16-box[3]; z1 = 16-box[0]; }
                        default -> { }
                    }
                    x0 = Math.max(0, x0-x*16); x1 = Math.min(16, x1-x*16);
                    z0 = Math.max(0, z0-z*16); z1 = Math.min(16, z1-z*16);
                    double y0 = Math.max(0, box[1]-y*16), y1 = Math.min(16, box[4]-y*16);
                    if (x0 < x1 && y0 < y1 && z0 < z1)
                        shape = Shapes.or(shape, Block.box(x0,y0,z0,x1,y1,z1));
                }
                shapes[direction.get2DDataValue()][part] = shape;
            }
        }
        return shapes;
    }

    public static final class Item extends BlockItem {
        public Item(ParticleColliderBlock block) { super(block, new Properties()); }

        @Override protected BlockState getPlacementState(BlockPlaceContext context) {
            var stateTag = context.getItemInHand().getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
            return stateTag.get(PART) != null || stateTag.get(FACING) != null ? null : super.getPlacementState(context);
        }

        @Override protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
            var world = context.getLevel();
            var player = context.getPlayer();
            var center = context.getClickedPos().above();
            var collision = player == null ? CollisionContext.empty() : CollisionContext.of(player);
            var prior = new BlockState[OFFSETS.length];
            for (int part = 0; part < OFFSETS.length; part++) {
                var pos = center.offset(OFFSETS[part]);
                if (!world.isInWorldBounds(pos) || !world.hasChunkAt(pos) || !world.getWorldBorder().isWithinBounds(pos)
                        || player != null && (!world.mayInteract(player, pos)
                        || !player.mayUseItemAt(pos, context.getClickedFace(), context.getItemInHand()))) return false;
                var old = world.getBlockState(pos);
                if (!(part == FOOT ? old.canBeReplaced(context) : old.canBeReplaced()) || old.hasBlockEntity()
                        || !old.getFluidState().isEmpty()
                        || !world.isUnobstructed(state.setValue(PART, part), pos, collision)) return false;
                prior[part] = old;
            }
            // 走原生物品放置入口，NeoForge 会把这 27 格一起交给多格放置事件
            for (int part = 0; part < OFFSETS.length; part++) {
                if (world.setBlock(center.offset(OFFSETS[part]), state.setValue(PART, part), Block.UPDATE_ALL_IMMEDIATE)) continue;
                boolean restoring = world.restoringBlockSnapshots;
                world.restoringBlockSnapshots = true;
                try {
                    for (int i = part-1; i >= 0; i--)
                        world.setBlock(center.offset(OFFSETS[i]), prior[i], Block.UPDATE_ALL_IMMEDIATE);
                } finally {
                    world.restoringBlockSnapshots = restoring;
                }
                return false;
            }
            return true;
        }
    }
}
