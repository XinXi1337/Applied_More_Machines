package com.appliedmoremachines.quests;

import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import java.util.UUID;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.MEStorage;
import com.appliedmoremachines.QuestDetectorBlockEntity;

/** The mandatory AE2 hooks never resolve an optional FTB type. */
public final class QuestDetectorSignals {
    interface Handler {
        void changed(QuestDetectorBlockEntity machine);
        void removed(QuestDetectorBlockEntity machine);
        boolean primary(QuestDetectorBlockEntity machine);
        void received(MEStorage storage, AEItemKey key, long peak);
        default void receivedInStorage(MEStorage storage, AEItemKey key, long amount) { received(storage, key, amount); }
        default void submitted(IGrid grid, ICraftingPlan plan, UUID order) {}
        default void finished(UUID order, boolean success) {}
        void mountsChanged(MEStorage storage);
    }

    static Handler handler;

    private QuestDetectorSignals() {}

    public static void changed(QuestDetectorBlockEntity machine) {
        if (handler != null) handler.changed(machine);
    }

    public static void removed(QuestDetectorBlockEntity machine) {
        if (handler != null) handler.removed(machine);
    }

    public static boolean primary(QuestDetectorBlockEntity machine) {
        return handler != null && handler.primary(machine);
    }

    public static void received(MEStorage storage, AEItemKey key) {
        if (handler != null) handler.received(storage, key, 0);
    }

    public static void receivedByCpu(IGrid grid, AEItemKey key, long held) {
        if (handler != null && grid != null && held > 0) handler.received(grid.getStorageService().getInventory(), key, held);
    }

    public static void receivedInStorage(MEStorage storage, AEItemKey key, long amount) {
        if (handler != null && amount > 0) handler.receivedInStorage(storage, key, amount);
    }

    public static void submitted(IGrid grid, ICraftingPlan plan, ICraftingSubmitResult result, ICraftingLink active) {
        if (handler == null || result == null || !result.successful() || grid == null) return;
        try {
            var link = active != null ? active : result.link();
            if (link != null && !link.isCanceled()) {
                var order = link.getCraftingID();
                handler.submitted(grid, plan, order);
                if (link.isDone()) handler.finished(order, true);
            }
        } catch (RuntimeException | LinkageError failure) {
            com.appliedmoremachines.AppliedMoreMachines.LOGGER.warn("Could not observe the AE crafting order for quests", failure);
        }
    }

    public static void finished(ICraftingLink link, boolean success) {
        if (handler == null || link == null) return;
        try { handler.finished(link.getCraftingID(), success && !link.isCanceled()); }
        catch (RuntimeException | LinkageError failure) {
            com.appliedmoremachines.AppliedMoreMachines.LOGGER.warn("Could not observe the AE crafting order result for quests", failure);
        }
    }

    public static void mountsChanged(MEStorage storage) {
        if (handler != null) handler.mountsChanged(storage);
    }
}
