package com.appliedmoremachines.structure;

import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.ImmersiveTowerOperations;
import com.appliedmoremachines.EnergyHubOperations;
import com.appliedmoremachines.FactoryControllerBlockEntity;
import com.appliedmoremachines.MultiblockDisplayBlockEntity;
import com.appliedmoremachines.ReactorControllerBlockEntity;
import com.appliedmoremachines.factory.FactoryFormation;
import com.appliedmoremachines.factory.FactoryStructure;
import com.appliedmoremachines.factory.FactoryStructures;
import com.appliedmoremachines.reactor.ReactorFormation;
import com.appliedmoremachines.reactor.ReactorStructure;
import com.appliedmoremachines.reactor.ReactorStructures;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.common.world.chunk.TicketHelper;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** One persistent ticket owner per formed structure, independent of player and other mod tickets. */
public final class MultiblockChunks {
    private static final TicketController TICKETS = new TicketController(
            ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, "multiblocks"), MultiblockChunks::restore);
    private static final Map<ServerLevel, Coverage> LEVELS = new IdentityHashMap<>();

    private MultiblockChunks() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterTicketControllersEvent event) -> event.register(TICKETS));
        NeoForge.EVENT_BUS.addListener(MultiblockChunks::validateRestored);
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
            if (event.getLevel() instanceof ServerLevel level) LEVELS.remove(level);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, MultiblockChunks::spawnPlacement);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, MultiblockChunks::spawnPosition);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, MultiblockChunks::finalizeSpawn);
    }

    public static void factory(Level level, FactoryFormation previous, FactoryFormation next) {
        if (!(level instanceof ServerLevel server) || previous == null && next == null) return;
        var anchor = FactoryStructure.definition().controllerOffsets().getFirst();
        if (previous != null && !previous.equals(next)) releaseValidated(server, previous.position(anchor));
        if (next != null) retain(server, next.position(anchor), next, MultiblockChunks::factoryFootprint);
    }

    public static void reactor(Level level, ReactorFormation previous, ReactorFormation next) {
        if (!(level instanceof ServerLevel server) || previous == null && next == null) return;
        var anchor = ReactorStructure.definition().controllerOffsets().getFirst();
        if (previous != null && !previous.equals(next)) releaseValidated(server, previous.position(anchor));
        if (next != null) retain(server, next.position(anchor), next, MultiblockChunks::reactorFootprint);
    }

    public static void energyHub(ServerLevel level, EnergyHubFormation formation) {
        retain(level, formation.anchor(), formation, MultiblockChunks::energyHubFootprint);
    }

    public static void immersiveTower(ServerLevel level, ImmersiveTowerFormation formation) {
        retain(level, formation.anchor(), formation, MultiblockChunks::immersiveTowerFootprint);
    }

    public static void removeImmersiveTower(ServerLevel level, BlockPos anchor) {
        release(level, anchor);
    }

    public static void removeEnergyHub(ServerLevel level, BlockPos anchor) {
        release(level, anchor);
    }

    public static void removeFactoryController(Level level, BlockPos pos, FactoryFormation formation) {
        if (level instanceof ServerLevel server) release(server, formation == null ? pos
                : formation.position(FactoryStructure.definition().controllerOffsets().getFirst()));
    }

    public static boolean isFactoryMachine(ServerLevel level, BlockPos pos) {
        var coverage = LEVELS.get(level);
        if (coverage == null) return false;
        var chunk = new ChunkPos(pos);
        if (!coverage.references.containsKey(chunk)) return false;
        for (var lease : coverage.owners.values()) {
            if (lease.formation() instanceof FactoryFormation factory && lease.chunks().contains(chunk)
                    && com.appliedmoremachines.factory.FactoryMachineTiers.isMachineOffset(
                        FactoryFormation.rotate(pos.subtract(factory.origin()), -factory.quarterTurns()))) return true;
        }
        return false;
    }

    public static void removeReactorController(Level level, BlockPos pos, ReactorFormation formation) {
        if (level instanceof ServerLevel server) release(server, formation == null ? pos
                : formation.position(ReactorStructure.definition().controllerOffsets().getFirst()));
    }

    static Set<ChunkPos> factoryFootprint(FactoryFormation formation) {
        var definition = FactoryStructure.definition();
        return footprint(Stream.concat(definition.cells().stream().map(FactoryStructure.Cell::offset),
                definition.optionalPatternOffsets().stream()), formation::position);
    }

    static Set<ChunkPos> reactorFootprint(ReactorFormation formation) {
        return footprint(ReactorStructure.definition().cells().stream().map(ReactorStructure.Cell::offset), formation::position);
    }

    static Set<ChunkPos> energyHubFootprint(EnergyHubFormation formation) {
        return footprint(EnergyHubFormation.definition().cells().stream().map(MysticProjectionStructure.Cell::offset),
                formation::position);
    }

    static Set<ChunkPos> immersiveTowerFootprint(ImmersiveTowerFormation formation) {
        return footprint(ImmersiveTowerFormation.definition().cells().stream().map(MysticProjectionStructure.Cell::offset),
                formation::position);
    }

    private static Set<ChunkPos> footprint(Stream<BlockPos> offsets, Function<BlockPos, BlockPos> position) {
        var result = new HashSet<ChunkPos>();
        offsets.forEach(offset -> result.add(new ChunkPos(position.apply(offset))));
        return Set.copyOf(result);
    }

    private static <F> void retain(ServerLevel level, BlockPos owner, F formation, Function<F, Set<ChunkPos>> footprint) {
        var coverage = LEVELS.computeIfAbsent(level, ignored -> new Coverage());
        var current = coverage.owners.get(owner);
        if (current != null && formation.equals(current.formation())) return;
        var chunks = footprint.apply(formation);
        var previous = current == null ? Set.<ChunkPos>of() : current.chunks();
        for (var chunk : chunks) if (!previous.contains(chunk)) ticket(level, owner, chunk, true);
        for (var chunk : previous) if (!chunks.contains(chunk)) ticket(level, owner, chunk, false);
        coverage.put(owner, new Lease(formation, chunks));
    }

    private static void releaseValidated(ServerLevel level, BlockPos owner) {
        var coverage = LEVELS.get(level);
        if (coverage != null && !coverage.restoring.contains(owner)) release(level, owner);
    }

    private static void release(ServerLevel level, BlockPos owner) {
        var coverage = LEVELS.get(level);
        if (coverage == null) return;
        var previous = coverage.put(owner, null);
        if (previous != null) for (var chunk : previous.chunks()) ticket(level, owner, chunk, false);
    }

    private static void ticket(ServerLevel level, BlockPos owner, ChunkPos chunk, boolean add) {
        TICKETS.forceChunk(level, owner, chunk.x, chunk.z, add, true);
    }

    private static void restore(ServerLevel level, TicketHelper helper) {
        var coverage = LEVELS.computeIfAbsent(level, ignored -> new Coverage());
        helper.getBlockTickets().forEach((owner, tickets) -> {
            var chunks = new HashSet<ChunkPos>();
            for (long chunk : tickets.ticking()) chunks.add(new ChunkPos(chunk));
            // A 52x52 footprint spans at most twenty-five chunks, including the owner.
            if (level.isOutsideBuildHeight(owner) || chunks.size() > 25 || !chunks.contains(new ChunkPos(owner))) {
                helper.removeAllTickets(owner);
            } else {
                for (long chunk : tickets.nonTicking()) helper.removeTicket(owner, chunk, false);
                coverage.put(owner, new Lease(null, Set.copyOf(chunks)));
            }
        });
        helper.getEntityTickets().keySet().forEach(helper::removeAllTickets);
    }

    private static void validateRestored(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var coverage = LEVELS.get(level);
        if (coverage == null || coverage.restoring.isEmpty()) return;
        for (var owner : List.copyOf(coverage.restoring)) {
            var restored = coverage.owners.get(owner);
            if (restored == null || restored.formation() != null || restored.chunks().stream()
                    .anyMatch(chunk -> level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null)) continue;
            var controller = level.getBlockEntity(owner);
            if (controller instanceof FactoryControllerBlockEntity factory) FactoryStructures.refresh(factory);
            else if (controller instanceof ReactorControllerBlockEntity reactor) ReactorStructures.refresh(reactor);
            else if (controller instanceof MultiblockDisplayBlockEntity display
                    && display.role() == MultiblockDisplayBlockEntity.Role.ENERGY_HUB_CONTROLLER)
                EnergyHubOperations.refresh(level, display);
            else if (controller instanceof MultiblockDisplayBlockEntity display
                    && display.role() == MultiblockDisplayBlockEntity.Role.IMMERSIVE_TOWER_CONTROLLER)
                ImmersiveTowerOperations.refresh(level, display);
            if (coverage.restoring.contains(owner)) release(level, owner);
        }
    }

    static boolean blocksSpawn(MobSpawnType type, Coverage coverage, ChunkPos chunk) {
        return type == MobSpawnType.NATURAL && coverage != null && coverage.references.containsKey(chunk);
    }

    private static void spawnPlacement(MobSpawnEvent.SpawnPlacementCheck event) {
        if (event.getSpawnType() != MobSpawnType.NATURAL) return;
        var coverage = LEVELS.get(event.getLevel().getLevel());
        if (coverage != null && blocksSpawn(event.getSpawnType(), coverage, new ChunkPos(event.getPos()))) {
            event.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
        }
    }

    private static void spawnPosition(MobSpawnEvent.PositionCheck event) {
        if (event.getSpawnType() != MobSpawnType.NATURAL) return;
        var coverage = LEVELS.get(event.getLevel().getLevel());
        if (coverage != null && blocksSpawn(event.getSpawnType(), coverage, event.getEntity().chunkPosition())) {
            event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
        }
    }

    private static void finalizeSpawn(FinalizeSpawnEvent event) {
        if (event.getSpawnType() != MobSpawnType.NATURAL) return;
        var coverage = LEVELS.get(event.getLevel().getLevel());
        if (coverage != null && blocksSpawn(event.getSpawnType(), coverage, event.getEntity().chunkPosition())) {
            event.setSpawnCancelled(true);
        }
    }

    record Lease(Object formation, Set<ChunkPos> chunks) {}

    static final class Coverage {
        private final Map<BlockPos, Lease> owners = new HashMap<>();
        private final Map<ChunkPos, Integer> references = new HashMap<>();
        private final Set<BlockPos> restoring = new HashSet<>();

        Lease put(BlockPos owner, Lease next) {
            var old = next == null ? owners.remove(owner) : owners.put(owner, next);
            if (old != null) for (var chunk : old.chunks()) references.computeIfPresent(chunk, (key, count) -> count == 1 ? null : count - 1);
            if (next != null) for (var chunk : next.chunks()) references.merge(chunk, 1, Integer::sum);
            if (next != null && next.formation() == null) restoring.add(owner);
            else restoring.remove(owner);
            return old;
        }
    }
}
