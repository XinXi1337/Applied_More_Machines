package com.appliedmoremachines.mixin;

import appeng.blockentity.qnb.QuantumBridgeBlockEntity;
import appeng.me.cluster.implementations.QuantumCluster;
import appeng.me.service.helpers.ConnectionWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = QuantumCluster.class, remap = false)
public interface QuantumClusterAccess {
    @Accessor("center") void amm$setCenter(QuantumBridgeBlockEntity chamber);
    @Accessor("thisSide") void amm$setFrequency(long value);
    @Accessor("registered") boolean amm$isRegistered();
    @Accessor("registered") void amm$setRegistered(boolean value);
    @Accessor("connection") ConnectionWrapper amm$getConnection();
    @Accessor("connection") void amm$setConnection(ConnectionWrapper connection);
}
