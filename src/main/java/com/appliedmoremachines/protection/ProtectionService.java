package com.appliedmoremachines.protection;

import appeng.api.stacks.AEItemKey;
import com.appliedmoremachines.AEContainerProtectionBlockEntity;
import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Server-local owner index. Event cancellation protects containers without rewriting the world. */
public final class ProtectionService {
    private static final Map<MinecraftServer, Set<AEContainerProtectionBlockEntity>> HOSTS = new WeakHashMap<>();
    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();
    private ProtectionService() {}
    public static void register(MinecraftServer server, AEContainerProtectionBlockEntity host) {
        HOSTS.computeIfAbsent(server, ignored -> Collections.newSetFromMap(new IdentityHashMap<>())).add(host);
    }
    public static void remove(MinecraftServer server, AEContainerProtectionBlockEntity host) {
        var hosts = HOSTS.get(server); if (hosts != null) { hosts.remove(host); if (hosts.isEmpty()) HOSTS.remove(server); }
    }
    public static void stopped(ServerStoppedEvent event) { HOSTS.remove(event.getServer()); CURRENT.remove(); }
    public static List<AEContainerProtectionBlockEntity> active(ServerPlayer player) {
        var hosts = HOSTS.get(player.getServer());
        if (hosts == null) return List.of();
        hosts.removeIf(host -> host.isRemoved() || host.getLevel() == null);
        return hosts.stream().filter(host -> player.getUUID().equals(host.owner()) && host.operational())
                .sorted(Comparator.comparing((AEContainerProtectionBlockEntity host) -> host.getLevel().dimension().location().toString())
                        .thenComparingLong(host -> host.getBlockPos().asLong())).toList();
    }
    public static boolean protectedCount(long count, long threshold) { return count > threshold; }
    /** Reject protected targets before block attack callbacks or mining progress begin. */
    public static void leftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (event.isCanceled() || event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START
                || !(event.getEntity() instanceof ServerPlayer player)) return;
        var level = player.serverLevel();
        var pos = event.getPos();
        if (!player.canInteractWithBlock(pos, 1.0) || !level.hasChunkAt(pos)) return;
        if (!shouldProtect(player, pos)) return;
        event.setCanceled(true);
        // Correct client prediction, including instant mining; arm swings remain independent.
        player.connection.send(new ClientboundBlockUpdatePacket(pos, level.getBlockState(pos)));
        player.connection.send(new ClientboundBlockDestructionPacket(player.getId(), pos, -1));
        var blockEntity = level.getBlockEntity(pos);
        if (blockEntity != null) {
            var update = blockEntity.getUpdatePacket();
            if (update != null) player.connection.send(update);
        }
    }
    public static boolean hasProtection(ServerPlayer player) {
        return active(player).stream().anyMatch(AEContainerProtectionBlockEntity::protection);
    }
    /** Authoritative query shared by the early event and client prediction handshake. */
    public static boolean shouldProtect(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        if (!player.canInteractWithBlock(pos, 1.0) || !level.hasChunkAt(pos)) return false;
        var hosts = active(player).stream().filter(AEContainerProtectionBlockEntity::protection).toList();
        if (hosts.isEmpty()) return false;
        try {
            var view = ProtectionInventory.read(level, pos, true);
            return view.container() && protects(hosts, view.count());
        } catch (RuntimeException ex) {
            return true;
        }
    }
    private static boolean protects(List<AEContainerProtectionBlockEntity> hosts, long count) {
        return hosts.stream().anyMatch(host -> host.protection() && protectedCount(count, host.threshold()));
    }
    public static void breaking(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getPlayer() instanceof ServerPlayer player)) return;
        var hosts = active(player); if (hosts.isEmpty()) return;
        var level = player.serverLevel();
        ProtectionInventory.View view;
        try { view = ProtectionInventory.read(level, event.getPos(), true); }
        catch (RuntimeException ex) { event.setCanceled(true); return; }
        if (!view.container()) return;
        long count = view.count();
        if (protects(hosts, count)) { event.setCanceled(true); return; }
        var collectors = hosts.stream().filter(host -> !host.protection() && host.collect()).toList();
        if (collectors.isEmpty()) return;
        Scope scope = CURRENT.get();
        if (scope == null || scope.player != player || !scope.pos.equals(event.getPos())) { event.setCanceled(true); return; }
        try {
            Map<AEItemKey, Long> expected = new LinkedHashMap<>();
            var drops = player.isCreative() || !event.getState().canHarvestBlock(level, event.getPos(), player) ? List.<ItemStack>of()
                    : Block.getDrops(event.getState(), level, event.getPos(), level.getBlockEntity(event.getPos()), player, player.getMainHandItem().copy());
            drops.forEach(stack -> ProtectionInventory.add(expected, stack));
            var inventory = ProtectionInventory.read(level, event.getPos(), false).items();
            Map<AEItemKey, Long> sealed = new LinkedHashMap<>();
            for (var drop : drops) {
                var contents = drop.get(DataComponents.CONTAINER);
                if (contents != null) for (var item : contents.nonEmptyItems()) {
                    long amount = Math.multiplyExact((long) item.getCount(), drop.getCount());
                    sealed.merge(AEItemKey.of(item), amount, Math::addExact);
                }
            }
            // Empty CONTAINER is also a default component on ordinary chests. Only an exact
            // nonempty inventory match means that a sealed block drop already owns these items.
            if (!sealed.equals(inventory))
                inventory.forEach((key, amount) -> expected.merge(key, amount, Math::addExact));
            for (var host : collectors) if (host.fits(expected)) { scope.host = host; return; }
        } catch (RuntimeException ex) { /* An uncertain preflight never authorizes destruction. */ }
        event.setCanceled(true);
    }
    public static boolean breakingScope(ServerPlayer player, BlockPos pos, BooleanSupplier original) {
        Scope previous = CURRENT.get(); Scope scope = new Scope(player, pos.immutable()); CURRENT.set(scope);
        try { return original.getAsBoolean(); }
        finally {
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
            // Captured material has left its source. Retain first, then transfer by actual receipts.
            if (scope.host != null && !scope.items.isEmpty()) scope.host.retain(scope.items);
        }
    }
    public static boolean captureStack(Level level, double x, double y, double z, ItemStack stack) {
        Scope scope = CURRENT.get();
        if (!matches(scope, level, x, y, z)) return false;
        ProtectionInventory.add(scope.items, stack);
        stack.setCount(0); return true;
    }
    public static boolean captureEntity(ServerLevel level, Entity entity) {
        if (!(entity instanceof ItemEntity item)) return false;
        Scope scope = CURRENT.get();
        if (!matches(scope, level, entity.getX(), entity.getY(), entity.getZ())) return false;
        ProtectionInventory.add(scope.items, item.getItem()); return true;
    }
    private static boolean matches(Scope scope, Level level, double x, double y, double z) {
        return scope != null && scope.host != null && level == scope.player.serverLevel()
                && x >= scope.pos.getX()-1 && x <= scope.pos.getX()+2
                && y >= scope.pos.getY()-1 && y <= scope.pos.getY()+2
                && z >= scope.pos.getZ()-1 && z <= scope.pos.getZ()+2;
    }
    private static final class Scope {
        final ServerPlayer player; final BlockPos pos;
        AEContainerProtectionBlockEntity host;
        final Map<AEItemKey, Long> items = new LinkedHashMap<>();
        Scope(ServerPlayer player, BlockPos pos) { this.player = player; this.pos = pos; }
    }
}
