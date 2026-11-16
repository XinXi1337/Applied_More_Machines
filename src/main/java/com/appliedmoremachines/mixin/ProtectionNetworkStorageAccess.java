package com.appliedmoremachines.mixin;

import appeng.api.storage.MEStorage;
import appeng.me.storage.NetworkStorage;
import java.util.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(NetworkStorage.class)
public interface ProtectionNetworkStorageAccess {
    @Accessor("priorityInventory") NavigableMap<Integer, List<MEStorage>> ae2mm$mountedStorage();
}
