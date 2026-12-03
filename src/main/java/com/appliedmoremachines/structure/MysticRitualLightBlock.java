package com.appliedmoremachines.structure;

import com.mojang.serialization.MapCodec;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class MysticRitualLightBlock extends Block {
    private static final MapCodec<MysticRitualLightBlock> CODEC = simpleCodec(MysticRitualLightBlock::new);
    private static final IntegerProperty AIR_TYPE = IntegerProperty.create("air_type", 0, 2);
    private static final int CLEANUP_DELAY = 4;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final Direction[] FALLBACK = {Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    // Only live controllers hold claims. Scheduled cleanup also handles light saved without its controller.
    private static final Map<ServerLevel, Map<BlockPos, Integer>> CLAIMS = new WeakHashMap<>();

    private MysticRitualLightBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(AIR_TYPE, 0));
    }

    public static MysticRitualLightBlock create() {
        return new MysticRitualLightBlock(Properties.of().noCollission().noOcclusion().replaceable().noLootTable()
                .pushReaction(PushReaction.DESTROY).lightLevel(state -> 15));
    }

    @Override protected MapCodec<MysticRitualLightBlock> codec() { return CODEC; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> states) { states.add(AIR_TYPE); }

    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moving) {
        if (level instanceof ServerLevel server && !previous.is(this)) server.scheduleTick(pos, this, CLEANUP_DELAY);
    }

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        var claims = CLAIMS.get(level);
        if (claims != null && claims.containsKey(pos)) level.scheduleTick(pos, this, CLEANUP_DELAY);
        else restore(level, pos);
    }

    private static int airType(BlockState state) {
        if (state.is(Blocks.AIR)) return 0;
        if (state.is(Blocks.CAVE_AIR)) return 1;
        if (state.is(Blocks.VOID_AIR)) return 2;
        return -1;
    }

    private void restore(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return;
        var state = level.getBlockState(pos);
        if (!state.is(this)) return;
        var air = switch (state.getValue(AIR_TYPE)) {
            case 1 -> Blocks.CAVE_AIR;
            case 2 -> Blocks.VOID_AIR;
            default -> Blocks.AIR;
        };
        level.setBlock(pos, air.defaultBlockState(), FLAGS);
    }

    private boolean canUse(ServerLevel level, BlockPos pos) {
        if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)) return false;
        var state = level.getBlockState(pos);
        return state.is(this) || airType(state) >= 0;
    }

    public BlockPos move(ServerLevel level, BlockPos previous, BlockPos target) {
        BlockPos next = null;
        if (target != null && level.hasChunkAt(target)) {
            if (canUse(level, target)) next = target;
            else for (var side : FALLBACK) {
                var neighbor = target.relative(side);
                if (canUse(level, neighbor)) {
                    next = neighbor;
                    break;
                }
            }
        }
        if (next == null) {
            release(level, previous, true);
            return null;
        }
        if (next.equals(previous) && level.getBlockState(next).is(this)) return previous;
        release(level, previous, true);
        var state = level.getBlockState(next);
        int air = airType(state);
        if (!state.is(this) && (air < 0 || !level.setBlock(next, defaultBlockState().setValue(AIR_TYPE, air), FLAGS))) return null;
        CLAIMS.computeIfAbsent(level, unused -> new HashMap<>()).merge(next, 1, Integer::sum);
        level.scheduleTick(next, this, CLEANUP_DELAY);
        return next;
    }

    public void release(ServerLevel level, BlockPos pos, boolean restoreNow) {
        if (pos == null) return;
        var claims = CLAIMS.get(level);
        if (claims == null || !claims.containsKey(pos)) return;
        if (claims.computeIfPresent(pos, (key, count) -> count > 1 ? count - 1 : null) != null) return;
        if (claims.isEmpty()) CLAIMS.remove(level);
        if (restoreNow) restore(level, pos);
    }
}
