package com.appliedmoremachines;

import appeng.api.networking.security.IActionSource;
import appeng.api.config.Actionable;
import appeng.api.stacks.AEItemKey;
import appeng.core.definitions.AEBlocks;
import com.appliedmoremachines.factory.FactoryUpgrades;
import com.appliedmoremachines.structure.StructureUnlocks;
import com.appliedmoremachines.structure.StructureUnlocks.Structure;
import com.appliedmoremachines.structure.MysticProjectionFormation;
import com.appliedmoremachines.structure.MysticProjectionStructure;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class MysticProjectionOperations {
    private static final int INTERVAL = 160;
    private static final List<Integer> WALL_CORNERS = List.of(0, 4, 15, 19);
    private static final Rotation[] ROTATIONS = Rotation.values();
    private static final Map<ServerLevel, Checks> CHECKS = new WeakHashMap<>();

    private MysticProjectionOperations() {}

    private record Check(long tick, boolean formed) {}
    private static final class Checks {
        long swept = Long.MIN_VALUE;
        final Map<MysticProjectionFormation, Check> results = new HashMap<>();
    }

    public static MysticProjectionFormation placement(MultiblockDisplayBlockEntity display) {
        if (display.role() == MultiblockDisplayBlockEntity.Role.CONTROLLER && display.formation() != null) return display.formation();
        return MysticProjectionFormation.at(display.getBlockPos(), display.getBlockState().getValue(MultiblockDisplayBlock.FACING),
                MysticProjectionFormation.BUILD_ANCHOR);
    }

    static boolean confirmWork(MultiblockDisplayBlockEntity display) {
        if (!(display.getLevel() instanceof ServerLevel level) || !display.formed() || display.formation() == null) return false;
        var formation = display.formation();
        if (!display.getBlockPos().equals(formation.screen(MysticProjectionFormation.BUILD_ANCHOR))) return false;
        boolean formed = meetsUnlock(level, formation) && MysticProjectionStructure.definition().matches(level, formation.origin(), formation.rotation());
        if (!formed) {
            long now = level.getGameTime();
            CHECKS.computeIfAbsent(level, unused -> new Checks()).results.put(formation, new Check(now, false));
            publish(level, formation, false, now);
        }
        return formed;
    }

    static void refresh(ServerLevel level, MultiblockDisplayBlockEntity display) {
        long now = level.getGameTime();
        if (!display.checkDue(now)) return;
        display.checked(now);
        var checks = CHECKS.computeIfAbsent(level, key -> new Checks());
        if (checks.swept == Long.MIN_VALUE || now < checks.swept || now - checks.swept >= INTERVAL) {
            checks.swept = now;
            checks.results.values().removeIf(result -> now < result.tick() || now - result.tick() >= INTERVAL);
        }
        var previous = display.formation();
        if (previous != null && verify(level, checks, previous, now, true)) return;

        int start = placement(display).rotation().ordinal();
        for (int step = 0; step < ROTATIONS.length; step++) {
            var selected = ROTATIONS[(start + step) % ROTATIONS.length];
            for (int index = 0; index < MysticProjectionFormation.SCREENS.size(); index++) {
                var candidate = MysticProjectionFormation.at(display.getBlockPos(), selected, index);
                if (!candidate.equals(previous) && verify(level, checks, candidate, now, false)) return;
            }
        }
    }

    private static boolean verify(ServerLevel level, Checks checks, MysticProjectionFormation formation, long now, boolean watched) {
        var known = checks.results.get(formation);
        if (known != null && now >= known.tick() && now - known.tick() < INTERVAL) {
            return known.formed();
        }
        // Reject incomplete screen walls before reading the rest of the blueprint.
        for (int corner : WALL_CORNERS) {
            BlockPos pos = formation.screen(corner);
            if (!level.hasChunkAt(pos) || !level.getBlockState(pos).is(ModBlocks.AE_MULTIBLOCK_DISPLAY.get())) {
                if (watched) publish(level, formation, false, now);
                return false;
            }
        }
        boolean formed = meetsUnlock(level, formation) && unclaimedByEnergyHub(level, formation)
                && MysticProjectionStructure.definition().matches(level, formation.origin(), formation.rotation());
        checks.results.put(formation, new Check(now, formed));
        if (formed || watched) publish(level, formation, formed, now);
        return formed;
    }

    private static boolean meetsUnlock(ServerLevel level, MysticProjectionFormation formation) {
        var pos = formation.screen(MysticProjectionFormation.BUILD_ANCHOR);
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof MultiblockDisplayBlockEntity anchor
                && StructureUnlocks.allowed(level, anchor.formationOwner(), Structure.MYSTIC);
    }

    private static boolean unclaimedByEnergyHub(ServerLevel level, MysticProjectionFormation formation) {
        for (int i = 0; i < MysticProjectionFormation.SCREENS.size(); i++) {
            var pos = formation.screen(i);
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof MultiblockDisplayBlockEntity screen
                    && (screen.energyHub() != null || screen.role() == MultiblockDisplayBlockEntity.Role.ENERGY_HUB_CONTROLLER
                    || screen.role() == MultiblockDisplayBlockEntity.Role.ENERGY_HUB_UPGRADE
                    || screen.isImmersiveTowerMember())) return false;
        }
        return true;
    }

    private static void publish(ServerLevel level, MysticProjectionFormation formation, boolean formed, long now) {
        for (int i = 0; i < MysticProjectionFormation.SCREENS.size(); i++) {
            var pos = formation.screen(i);
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof MultiblockDisplayBlockEntity display
                    && (formed || formation.equals(display.formation()))) {
                display.updateFormation(formation, i, formed, now);
            }
        }
    }

    public static boolean isAssignmentTool(ItemStack stack) { return stack.is(AEBlocks.PATTERN_PROVIDER.asItem()); }

    static void leftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
        if (assign(event.getEntity(), event.getPos(), event.getItemStack(), false)) {
            event.setUseBlock(TriState.FALSE);
            event.setUseItem(TriState.FALSE);
            event.setCanceled(true);
        }
    }

    static void rightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.getUseBlock().isFalse() || event.getUseItem().isFalse()) return;
        if (assign(event.getEntity(), event.getPos(), event.getItemStack(), true) || clickMaterialScreen(event.getEntity(), event.getPos())) {
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            event.setCanceled(true);
        }
    }

    static boolean clickMaterialScreen(Player player, BlockPos pos) {
        if (!(player.level() instanceof ServerLevel level) || !level.mayInteract(player, pos)
                || !(level.getBlockEntity(pos) instanceof MultiblockDisplayBlockEntity screen) || !screen.canAccess(player)
                || !screen.formed() || screen.formation() == null) return false;
        var formation = screen.formation();
        boolean order = pos.equals(formation.screen(MysticProjectionFormation.ORDER_SCREEN));
        boolean bookmark = pos.equals(formation.screen(MysticProjectionFormation.BOOKMARK_SCREEN));
        if (!order && !bookmark) return false;
        var controller = screen.leftMysticController();
        if (controller == null || !controller.formed()) return false;
        if (controller.mystic().visual() != null && controller.mystic().visualEnd() == 0) return false;
        controller.mystic().inspect(level, level.getGameTime());
        var missing = controller.mystic().missing();
        if (missing.isEmpty()) return false;
        if (order) controller.requestMysticMaterials(player);
        else if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            var stacks = missing.stream().limit(512).map(stack -> stack.copyWithCount(Math.min(stack.getCount(), stack.getMaxStackSize()))).toList();
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(serverPlayer,
                    new com.appliedmoremachines.occultism.MysticMaterialBookmarks(stacks));
        }
        return true;
    }

    private static boolean assign(Player player, BlockPos pos, ItemStack tool, boolean allowTower) {
        var level = player.level();
        if (!(level.getBlockEntity(pos) instanceof MultiblockDisplayBlockEntity display) || !(allowTower ? display.canBecomePattern() : display.canBecomeMysticPattern())
                || !isAssignmentTool(tool) || player.isSpectator() || !player.getAbilities().mayBuild
                || !player.canInteractWithBlock(pos, 1) || !level.mayInteract(player, pos)
                || !player.mayUseItemAt(pos, display.getBlockState().getValue(MultiblockDisplayBlock.FACING), tool)) return false;
        if (!level.isClientSide) {
            if (!display.assignPattern()) return false;
            tool.shrink(1);
            player.getInventory().setChanged();
        }
        return true;
    }

    static void place(MultiblockDisplayBlockEntity display, Player player) {
        if (!(display.getLevel() instanceof ServerLevel level) || !(display.canOpenSetup() || display.role() == MultiblockDisplayBlockEntity.Role.CONTROLLER && !display.formed())
                || display.role() == MultiblockDisplayBlockEntity.Role.ENERGY_HUB_CONTROLLER
                || !display.mayUseStructure(player, Structure.MYSTIC)) return;
        var formation = placement(display);
        placeBlueprint(display, player, MysticProjectionStructure.definition(), formation.origin(), formation.rotation(),
                "mystic_projection", () -> unclaimedByEnergyHub(level, formation), () -> {
                    if (display.formationOwner() == null) display.setOwner(player);
                    long now = level.getGameTime();
                    CHECKS.computeIfAbsent(level, key -> new Checks()).results.put(formation, new Check(now, true));
                    publish(level, formation, true, now);
                });
    }

    static void placeBlueprint(MultiblockDisplayBlockEntity display, Player player, MysticProjectionStructure structure,
            BlockPos origin, Rotation rotation, String messages, java.util.function.BooleanSupplier validate,
            Runnable onPlaced) {
        placeBlueprint(display, player, structure, origin, rotation, messages, false, validate, onPlaced);
    }

    static void placeBlueprint(MultiblockDisplayBlockEntity display, Player player, MysticProjectionStructure structure,
            BlockPos origin, Rotation rotation, String messages, boolean strict, java.util.function.BooleanSupplier validate,
            Runnable onPlaced) {
        if (!(display.getLevel() instanceof ServerLevel level) || !player.getAbilities().mayBuild
                || !level.mayInteract(player, display.getBlockPos())) return;
        List<Placement> missing = new ArrayList<>();
        Map<AEItemKey, Long> required = new LinkedHashMap<>();
        int conflicts = 0;
        for (var cell : structure.cells()) {
            var pos = cell.position(origin, rotation);
            if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)) {
                conflicts++;
                continue;
            }
            var actual = level.getBlockState(pos);
            if (strict ? actual == cell.placementState(rotation) : cell.matches(actual)) continue;
            if (!actual.isAir() || !level.mayInteract(player, pos) || cell.state().getBlock().asItem() == Items.AIR) {
                conflicts++;
                continue;
            }
            missing.add(new Placement(pos, actual, cell.placementState(rotation)));
            required.merge(AEItemKey.of(cell.state().getBlock()), (long) cell.materialCount(), Long::sum);
        }
        if (conflicts != 0) {
            buildFeedback(player, messages, "conflicts", ChatFormatting.RED, conflicts);
            return;
        }

        boolean placed;
        if (player.getAbilities().instabuild || missing.isEmpty()) {
            placed = placeMissing(level, player, structure, origin, rotation, missing, strict, validate);
        } else {
            var grid = display.getMainNode().getGrid();
            var storage = grid == null || !display.getMainNode().isActive() ? null : grid.getStorageService().getInventory();
            var source = IActionSource.ofPlayer(player);
            var funding = new FactoryUpgrades.MaterialSources(storage, player.getInventory(), source).fund(required);
            if (!funding.missing().isEmpty()) {
                var items = Component.empty();
                funding.missing().forEach((key, count) -> {
                    if (!items.getSiblings().isEmpty()) items.append(Component.translatable("gui.ae2mm.factory.upgrades.material_separator"));
                    items.append(key.getDisplayName()).append(" \u00d7" + count);
                });
                player.displayClientMessage(Component.translatable("gui.ae2mm.factory.build_missing_materials", items)
                        .withStyle(ChatFormatting.RED), false);
                return;
            }
            placed = FactoryOperations.placeFunded(player, storage, source, funding,
                    () -> placeMissing(level, player, structure, origin, rotation, missing, strict, validate));
        }
        if (!placed) {
            buildFeedback(player, messages, "failed", ChatFormatting.RED);
            return;
        }
        onPlaced.run();
        display.notifyStructureGuide(level, player.getUUID());
        buildFeedback(player, messages, "placed", ChatFormatting.GREEN);
    }

    static void dismantle(MultiblockDisplayBlockEntity controller, Player player) {
        if (!(controller.getLevel() instanceof ServerLevel level) || !confirmWork(controller)) return;
        var formation = controller.formation();
        dismantleBlueprint(controller, player, MysticProjectionStructure.definition(), formation.origin(), formation.rotation(),
                java.util.Set.of(formation.screen(MysticProjectionFormation.BUILD_ANCHOR), formation.screen(MysticProjectionFormation.RIGHT_CONTROLLER)),
                "mystic_projection", () -> {
                    var now = level.getGameTime();
                    CHECKS.computeIfAbsent(level, unused -> new Checks()).results.put(formation, new Check(now, false));
                    publish(level, formation, false, now);
                });
    }

    static void dismantleBlueprint(MultiblockDisplayBlockEntity controller, Player player, MysticProjectionStructure structure,
            BlockPos origin, Rotation rotation, java.util.Set<BlockPos> retained, String messages, Runnable onDismantled) {
        if (!(controller.getLevel() instanceof ServerLevel level) || !player.getAbilities().mayBuild) return;
        var positions = new ArrayList<BlockPos>();
        var planned = new ArrayList<ItemStack>();
        var byBlock = new LinkedHashMap<BlockPos, List<ItemStack>>();
        var tool = new ItemStack(Items.DIAMOND_PICKAXE);
        level.registryAccess().registry(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .flatMap(r -> r.getHolder(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH)).ifPresent(silk -> tool.enchant(silk, 1));
        for (var cell : structure.cells()) {
            var pos = cell.position(origin, rotation);
            if (retained.contains(pos)) continue;
            if (!level.mayInteract(player, pos)) { buildFeedback(player, messages, "failed", ChatFormatting.RED); return; }
            var entity = level.getBlockEntity(pos);
            if (entity instanceof net.minecraft.world.Container storage && !storage.isEmpty()) {
                feedback(player, "dismantle_inventory", ChatFormatting.RED); return;
            }
            var drops = FactoryOperations.preciseDrops(level, pos, level.getBlockState(pos), entity, player, tool);
            positions.add(pos); byBlock.put(pos, drops); planned.addAll(drops);
            if (entity instanceof MultiblockDisplayBlockEntity screen && screen.isPatternAssembly())
                for (var pattern : screen.getTerminalPatternInventory()) if (!pattern.isEmpty()) planned.add(pattern.copy());
        }
        var grid = controller.getMainNode().isActive() ? controller.getMainNode().getGrid() : null;
        var network = grid == null ? null : grid.getStorageService().getInventory();
        var source = IActionSource.ofPlayer(player);
        var predicted = FactoryOperations.countByKey(planned);
        if (network != null) predicted.replaceAll((key, amount) -> amount - Math.clamp(network.insert(key, amount, Actionable.SIMULATE, source), 0, amount));
        if (!FactoryOperations.canFitInPlayer(player, predicted)) { feedback(player, "dismantle_space", ChatFormatting.RED); return; }
        var recovered = new ArrayList<ItemStack>();
        int removed;
        try {
            removed = com.appliedmoremachines.structure.StructureDismantle.remove(level, positions, List.of(), unused -> false,
                    pos -> recovered.addAll(byBlock.get(pos)), recovered::add);
        } finally {
            var totals = FactoryOperations.countByKey(recovered);
            if (network != null) totals.replaceAll((key, amount) -> amount - Math.clamp(network.insert(key, amount, Actionable.MODULATE, source), 0, amount));
            var slots = FactoryOperations.playerSlots(player);
            totals.replaceAll((key, amount) -> amount - FactoryOperations.insertAmount(slots, key.getReadOnlyStack(), amount));
            FactoryOperations.restorePlayer(player, slots);
            totals.forEach((key, amount) -> {
                for (long left = amount; left > 0;) {
                    int count = (int)Math.min(left, key.getReadOnlyStack().getMaxStackSize());
                    player.drop(key.toStack(count), false); left -= count;
                }
            });
            onDismantled.run();
        }
        buildFeedback(player, messages, removed == positions.size() ? "dismantled" : "failed",
                removed == positions.size() ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    private static void feedback(Player player, String key, ChatFormatting color, Object... args) {
        player.displayClientMessage(Component.translatable("gui.ae2mm.mystic_projection." + key, args).withStyle(color), false);
    }

    private static void buildFeedback(Player player, String structure, String key, ChatFormatting color, Object... args) {
        player.displayClientMessage(Component.translatable("gui.ae2mm." + structure + "." + key, args).withStyle(color), false);
    }

    private record Placement(BlockPos pos, BlockState before, BlockState state) {}

    private static boolean placeMissing(ServerLevel level, Player player, MysticProjectionStructure structure,
            BlockPos origin, Rotation rotation, List<Placement> missing, boolean strict, java.util.function.BooleanSupplier validate) {
        var placed = new ArrayList<Placement>();
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        boolean committed = false;
        try {
            for (var cell : missing) {
                if (!level.hasChunkAt(cell.pos()) || level.getBlockState(cell.pos()) != cell.before()
                        || !level.mayInteract(player, cell.pos())) return false;
                placed.add(cell);
                if (!level.setBlock(cell.pos(), cell.state(), flags)) return false;
            }
            for (var cell : missing) {
                var actual = level.getBlockState(cell.pos());
                if (!actual.is(cell.state().getBlock())) return false;
                if (actual != cell.state() && !level.setBlock(cell.pos(), cell.state(), flags)) return false;
            }
            if (strict) {
                for (var cell : structure.cells()) {
                    var pos = cell.position(origin, rotation);
                    if (!level.hasChunkAt(pos) || level.getBlockState(pos) != cell.placementState(rotation)) return false;
                }
            } else if (!structure.matches(level, origin, rotation)) return false;
            if (!validate.getAsBoolean()) return false;
            for (var cell : missing) {
                if (level.getBlockState(cell.pos()) != cell.state()) return false;
                if (cell.state().is(ModBlocks.AE_MULTIBLOCK_DISPLAY.get())
                        && level.getBlockEntity(cell.pos()) instanceof MultiblockDisplayBlockEntity display) display.setOwner(player);
            }
            committed = true;
            return true;
        } catch (RuntimeException error) {
            AppliedMoreMachines.LOGGER.warn("Could not place display multiblock at {}", origin, error);
            return false;
        } finally {
            if (!committed) for (var cell : placed.reversed()) {
                if (level.getBlockState(cell.pos()).is(cell.state().getBlock())) level.setBlock(cell.pos(), cell.before(), flags);
            }
        }
    }
}
