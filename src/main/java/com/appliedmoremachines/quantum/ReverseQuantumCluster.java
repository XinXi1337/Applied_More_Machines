package com.appliedmoremachines.quantum;

import appeng.api.features.Locatables;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridNode;
import appeng.blockentity.qnb.QuantumBridgeBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.me.cluster.implementations.QuantumCluster;
import appeng.me.service.helpers.ConnectionWrapper;
import com.appliedmoremachines.mixin.QuantumClusterAccess;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.LevelEvent;

/** A native physical cluster with an independent locatable endpoint at each link chamber. */
public final class ReverseQuantumCluster extends QuantumCluster {
    private List<Endpoint> endpoints;
    private boolean updating;
    private boolean destroying;
    private final Consumer<LevelEvent.Unload> unloadListener = this::onUnload;

    public ReverseQuantumCluster(BlockPos min, BlockPos max) {
        super(min, max);
    }

    public void registerUnload(IEventBus bus) {
        bus.addListener(LevelEvent.Unload.class, unloadListener);
    }

    public void unregisterUnload(IEventBus bus) {
        bus.unregister(unloadListener);
    }

    public static boolean matches(ServerLevel level, BlockPos min, BlockPos max) {
        int x = max.getX() - min.getX(), y = max.getY() - min.getY(), z = max.getZ() - min.getZ();
        if (x + y + z != 4 || (x != 0 && x != 2) || (y != 0 && y != 2) || (z != 0 && z != 2)) return false;
        var center = min.offset(x / 2, y / 2, z / 2);
        for (var pos : BlockPos.betweenClosed(min, max)) {
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof QuantumBridgeBlockEntity part) || !part.isValid()
                    || !level.getBlockState(pos).is(pos.equals(center) ? AEBlocks.QUANTUM_RING.block() : AEBlocks.QUANTUM_LINK.block())) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void updateStatus(boolean updateGrid) {
        if (updating || destroying || isDestroyed()) return;
        updating = true;
        try {
            if (endpoints == null) {
                var parts = new ArrayList<Endpoint>(8);
                getBlockEntities().forEachRemaining(part -> {
                    if (part != getCenter()) parts.add(new Endpoint(this, part));
                });
                endpoints = List.copyOf(parts);
            }
            // Release old registrations before any part claims a new frequency.
            for (var endpoint : endpoints) endpoint.releaseChangedFrequency();
            for (var endpoint : endpoints) endpoint.claimFrequency();
            for (var endpoint : endpoints) endpoint.connect();
        } finally {
            updating = false;
        }
    }

    @Override
    public void destroy() {
        if (destroying || isDestroyed()) return;
        destroying = true;
        try {
            if (endpoints != null) endpoints.forEach(Endpoint::release);
            super.destroy();
        } finally {
            endpoints = null;
            destroying = false;
        }
    }

    private static QuantumClusterAccess access(QuantumCluster cluster) {
        return (QuantumClusterAccess) cluster;
    }

    /** Shares native registry and connection state so an original quantum bridge can be the other half. */
    private static final class Endpoint extends QuantumCluster {
        private final ReverseQuantumCluster structure;
        private final QuantumBridgeBlockEntity chamber;
        private long frequency;

        Endpoint(ReverseQuantumCluster structure, QuantumBridgeBlockEntity chamber) {
            super(chamber.getBlockPos(), chamber.getBlockPos());
            this.structure = structure;
            this.chamber = chamber;
            access(this).amm$setCenter(chamber);
        }

        void releaseChangedFrequency() {
            if (frequency != 0 && (chamber.isRemoved() || Math.abs(frequency) != chamber.getQEFrequency())) release();
        }

        void claimFrequency() {
            if (frequency != 0 || chamber.isRemoved() || chamber.getLevel() == null) return;
            long qe = chamber.getQEFrequency();
            if (qe <= 0) return;
            var registry = Locatables.quantumNetworkBridges();
            var level = chamber.getLevel();
            if (registry.get(level, -qe) == null) frequency = -qe;
            else if (registry.get(level, qe) == null) frequency = qe;
            else return;
            access(this).amm$setFrequency(frequency);
            access(this).amm$setRegistered(true);
            registry.register(level, frequency, this);
        }

        void connect() {
            var level = chamber.getLevel();
            if (frequency == 0 || level == null) return;
            var registry = Locatables.quantumNetworkBridges();
            if (registry.get(level, frequency) != this) {
                release();
                return;
            }
            var other = registry.get(level, -frequency);
            if (!(other instanceof QuantumCluster peer) || peer.isDestroyed() || !access(peer).amm$isRegistered()
                    || peer instanceof Endpoint e && e.structure == structure) {
                detach(this);
                return;
            }
            var peerCenter = peer.getCenter();
            if (peerCenter == null || peerCenter.isRemoved() || peerCenter.getQEFrequency() != Math.abs(frequency)) {
                detach(this);
                return;
            }
            var a = chamber.getGridNode();
            var b = peerCenter.getGridNode();
            if (a == null || b == null || a == b) {
                detach(this);
                return;
            }
            var link = access(this).amm$getConnection();
            var edge = link == null ? null : link.getConnection();
            if (edge != null && (edge.a() == a && edge.b() == b || edge.a() == b && edge.b() == a)
                    && a.getConnections().contains(edge)) return;

            detach(this);
            detach(peer);
            if (alreadyConnected(a, b)) return;
            var made = new ConnectionWrapper(GridHelper.createConnection(a, b));
            access(this).amm$setConnection(made);
            access(peer).amm$setConnection(made);
        }

        private static boolean alreadyConnected(IGridNode a, IGridNode b) {
            return a.getConnections().stream().anyMatch(connection -> connection.getOtherSide(a) == b);
        }

        void release() {
            var level = chamber.getLevel();
            var registry = Locatables.quantumNetworkBridges();
            if (frequency != 0 && level != null && registry.get(level, frequency) == this) registry.unregister(level, frequency);
            frequency = 0;
            access(this).amm$setRegistered(false);
            access(this).amm$setFrequency(0);
            detach(this);
        }

        private static void detach(QuantumCluster cluster) {
            var access = access(cluster);
            var wrapper = access.amm$getConnection();
            if (wrapper == null) return;
            access.amm$setConnection(null);
            var connection = wrapper.getConnection();
            if (connection == null) return;
            wrapper.setConnection(null);
            if (connection.a().getConnections().contains(connection) || connection.b().getConnections().contains(connection)) {
                connection.destroy();
            }
        }
    }
}
