package com.appliedmoremachines;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.damagesource.*;
import net.minecraft.tags.DamageTypeTags;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.bus.api.EventPriority;

@EventBusSubscriber(modid = AppliedMoreMachines.MOD_ID)
public final class WorldInteractionBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final BooleanProperty ROD = BooleanProperty.create("rod");
    public static boolean itemHasRod(ItemStack stack) {
        return !Boolean.FALSE.equals(stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).get(ROD));
    }
    public static final class MachineItem extends BlockItem {
        public MachineItem(Block block) { super(block, new Item.Properties().fireResistant()); }
        @Override public boolean canBeHurtBy(ItemStack stack, DamageSource source) {
            return !source.is(DamageTypeTags.IS_EXPLOSION) && !source.is(DamageTypes.LIGHTNING_BOLT) && super.canBeHurtBy(stack, source);
        }
    }
    public enum Lamp implements StringRepresentable {
        BLACK, GREEN, RED, YELLOW;
        public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    public enum Window implements StringRepresentable {
        PANEL, GHOST;
        public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    public static final EnumProperty<Lamp> LAMP = EnumProperty.create("lamp", Lamp.class);
    public static final EnumProperty<Window> WINDOW = EnumProperty.create("window", Window.class);
    private static final MapCodec<WorldInteractionBlock> CODEC = simpleCodec(WorldInteractionBlock::new);

    public WorldInteractionBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)
                .setValue(ROD,true).setValue(LAMP, Lamp.BLACK).setValue(WINDOW, Window.PANEL));
    }
    @Override protected MapCodec<WorldInteractionBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LAMP, WINDOW, ROD);
    }
    @Override protected BlockState rotate(BlockState state, Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
    private static BlockState rod(Level level, BlockPos pos) {
        return Blocks.LIGHTNING_ROD.defaultBlockState().setValue(LightningRodBlock.FACING, Direction.UP)
                .setValue(LightningRodBlock.WATERLOGGED, level.getBlockState(pos).is(Blocks.WATER));
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        BlockPos top = ctx.getClickedPos().above();
        Player player = ctx.getPlayer();
        if (!itemHasRod(ctx.getItemInHand()))
            return defaultBlockState().setValue(FACING,ctx.getHorizontalDirection().getOpposite()).setValue(ROD,false);
        if (level.isOutsideBuildHeight(top) || !level.getWorldBorder().isWithinBounds(top)) return null;
        BlockState existing = level.getBlockState(top);
        if (!(existing.isAir() || existing.is(Blocks.WATER) && existing.getFluidState().isSource())) return null;
        if (player != null && (!level.mayInteract(player, top) || !player.mayUseItemAt(top, Direction.UP, ctx.getItemInHand()))) return null;
        if (!level.isUnobstructed(rod(level, top), top, CollisionContext.empty())) return null;
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        BlockPos top = pos.above();
        if (state.getValue(ROD)) level.setBlock(top, rod(level, top), Block.UPDATE_ALL);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WorldInteractionBlockEntity machine) {
            if (placer instanceof Player player) machine.setOwner(player);
            machine.loadGravityUpgradeData(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag());
        }
    }
    @Override protected java.util.List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        var drops = super.getDrops(state, builder);
        if (builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof WorldInteractionBlockEntity machine
                && machine.hasGravityUpgradeData()) {
            for (var drop : drops) if (drop.is(asItem())) {
                CustomData.update(DataComponents.CUSTOM_DATA, drop, machine::saveGravityUpgradeData);
                break;
            }
        }
        return drops;
    }
    private static boolean upright(BlockState state) {
        return state.is(Blocks.LIGHTNING_ROD) && state.getValue(LightningRodBlock.FACING) == Direction.UP;
    }
    public static BlockPos nearestRod(Level world, BlockPos hit, net.minecraft.world.phys.Vec3 position) {
        BlockPos best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (BlockPos candidate : BlockPos.betweenClosed(hit.offset(-1,-1,-1), hit.offset(1,1,1))) {
            if (world.isOutsideBuildHeight(candidate) || !world.hasChunkAt(candidate) || !attached(world, candidate)) continue;
            double distance = candidate.getCenter().distanceToSqr(position);
            if (distance < bestDistance) {
                best = candidate.immutable();
                bestDistance = distance;
            }
        }
        return best;
    }
    public static boolean attached(LevelAccessor world, BlockPos top) {
        var base = world.getBlockState(top.below());
        return upright(world.getBlockState(top)) && base.getBlock() instanceof WorldInteractionBlock && base.getValue(ROD);
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moved) {
        if (!level.isClientSide && !replacement.is(this) && state.getValue(ROD) && upright(level.getBlockState(pos.above()))) {
            level.removeBlock(pos.above(), false);
        }
        if (!replacement.is(this) && !level.isClientSide && level.getBlockEntity(pos) instanceof WorldInteractionBlockEntity be) {
            be.dropContents();
        }
        super.onRemove(state, level, pos, replacement, moved);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WorldInteractionBlockEntity(pos, state);
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlockEntities.AE_WORLD_INTERACTION_MACHINE.get()) return null;
        return level.isClientSide
                ? (world, pos, current, entity) -> ((WorldInteractionBlockEntity) entity).clientTick()
                : (world, pos, current, entity) -> ((WorldInteractionBlockEntity) entity).serverTick();
    }

    @Override protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof WorldInteractionBlockEntity machine ? machine : null;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WorldInteractionBlockEntity machine) player.openMenu(machine);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void rodInteraction(PlayerInteractEvent.RightClickBlock event) {
        var level=event.getLevel(); var player=event.getEntity(); var hit=event.getPos(); var held=event.getItemStack();
        BlockPos pos=attached(level,hit)?hit.below():hit;
        var state=level.getBlockState(pos);
        if (!(state.getBlock() instanceof WorldInteractionBlock) || player.isSpectator() || !player.getAbilities().mayBuild) return;
        var top=pos.above();
        if (!level.mayInteract(player,pos) || !player.mayUseItemAt(hit,event.getFace(),held)) return;
        if (!level.mayInteract(player,top)) return;
        boolean taking=player.isShiftKeyDown() && held.isEmpty() && state.getValue(ROD) && attached(level,top);
        boolean installing=held.is(Items.LIGHTNING_ROD) && !state.getValue(ROD) && !level.isOutsideBuildHeight(top)
                && (level.isEmptyBlock(top) || level.getBlockState(top).is(Blocks.WATER) && level.getFluidState(top).isSource())
                && level.isUnobstructed(rod(level,top),top,CollisionContext.empty());
        if(!taking && !installing)return;
        if(!level.isClientSide){
            if(taking && level.removeBlock(top,false)){
                level.setBlock(pos,state.setValue(ROD,false),Block.UPDATE_ALL);
                if(!player.isCreative())player.getInventory().placeItemBackInInventory(new ItemStack(Items.LIGHTNING_ROD));
            } else if(installing && level.setBlock(top,rod(level,top),Block.UPDATE_ALL)){
                level.setBlock(pos,state.setValue(ROD,true),Block.UPDATE_ALL); if(!player.isCreative())held.shrink(1);
            }
        }
        event.setCanceled(true);event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }
    @SubscribeEvent public static void onBreakRod(BlockEvent.BreakEvent event) {
        if (attached(event.getLevel(), event.getPos())) event.setCanceled(true);
    }
    @SubscribeEvent public static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(pos -> attached(event.getLevel(), pos) || event.getLevel().getBlockState(pos).getBlock() instanceof WorldInteractionBlock);
    }
    @SubscribeEvent public static void onPiston(PistonEvent.Pre event) {
        var resolver = event.getStructureHelper();
        if (resolver != null && resolver.resolve() && (resolver.getToPush().stream().anyMatch(pos -> attached(event.getLevel(), pos))
                || resolver.getToDestroy().stream().anyMatch(pos -> attached(event.getLevel(), pos)))) event.setCanceled(true);
    }
}
