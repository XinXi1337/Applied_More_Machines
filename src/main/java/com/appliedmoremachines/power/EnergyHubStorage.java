package com.appliedmoremachines.power;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import com.appliedmoremachines.integration.FactoryFluxEnergy;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

/** One FE balance is mounted as an extract-only storage and exported to other storage. */
public final class EnergyHubStorage implements MEStorage {
    private final Supplier<EnergyHubData> active;

    public EnergyHubStorage(Supplier<EnergyHubData> active) { this.active = active; }

    public static boolean available() { return ModList.get() != null && ModList.get().isLoaded("appflux"); }

    @Override public long extract(AEKey key, long amount, Actionable mode, IActionSource source) {
        var data = available() ? active.get() : null;
        return data != null && FactoryFluxEnergy.feKey().equals(key) ? data.extract(amount, mode == Actionable.SIMULATE) : 0;
    }

    @Override public void getAvailableStacks(KeyCounter out) {
        var data = available() ? active.get() : null;
        if (data != null && data.stored() > 0) out.add(FactoryFluxEnergy.feKey(), data.stored());
    }

    @Override public Component getDescription() { return Component.translatable("gui.ae2mm.energy_hub.title"); }

    static long insertIntoNetwork(MEStorage network, long amount, IActionSource source) {
        return network.insert(FactoryFluxEnergy.feKey(), amount, Actionable.MODULATE, source);
    }

    public void push(MEStorage network, IActionSource source) {
        var data = available() ? active.get() : null;
        if (data != null) data.push(amount -> insertIntoNetwork(network, amount, source));
    }
}
