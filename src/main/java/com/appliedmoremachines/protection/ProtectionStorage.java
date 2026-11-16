package com.appliedmoremachines.protection;

import appeng.api.config.Actionable;
import appeng.api.ids.AEComponents;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.*;
import appeng.api.storage.MEStorage;
import appeng.me.cells.BasicCellInventory;
import appeng.me.storage.DriveWatcher;
import com.appliedmoremachines.mixin.*;
import java.util.*;

/** A complete batch is tested on isolated cell copies, including shared bytes and type slots.
 * Unknown storage implementations are not mutated to discover whether a batch fits.
 */
public final class ProtectionStorage {
    private ProtectionStorage() {}
    public record Cell(MEStorage live, BasicCellInventory copy) {}
    public static List<Cell> cells(MEStorage network) {
        List<Cell> cells = new ArrayList<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        if (network instanceof ProtectionNetworkStorageAccess access) {
            for (var mounted : access.ae2mm$mountedStorage().values()) for (var storage : List.copyOf(mounted)) add(storage, cells, seen);
        } else add(network, cells, seen);
        return cells;
    }
    private static void add(MEStorage storage, List<Cell> cells, Set<Object> seen) {
        MEStorage raw = storage instanceof DriveWatcher watcher ? watcher.getCell() : storage;
        if (raw.getClass() != BasicCellInventory.class || !(raw instanceof ProtectionCellAccess access) || !seen.add(raw)) return;
        // A void card reports destroyed overflow as accepted. Never treat it as storage capacity.
        if (access.ae2mm$voidsOverflow()) return;
        var item = access.ae2mm$cellItem().copy();
        var stacks = new ArrayList<GenericStack>();
        for (var entry : raw.getAvailableStacks()) stacks.add(new GenericStack(entry.getKey(), entry.getLongValue()));
        item.set(AEComponents.STORAGE_CELL_INV, List.copyOf(stacks));
        var copy = BasicCellInventory.createInventory(item, null);
        if (copy != null) cells.add(new Cell(storage, copy));
    }
    public static boolean fits(MEStorage network, Map<AEItemKey, Long> items, IActionSource source) {
        return fits(cells(network), items, source);
    }
    public static boolean fits(List<Cell> cells, Map<AEItemKey, Long> items, IActionSource source) {
        for (var item : items.entrySet()) {
            long remaining = item.getValue();
            for (var cell : cells) {
                long allowed = cell.live().insert(item.getKey(), remaining, Actionable.SIMULATE, source);
                remaining -= cell.copy().insert(item.getKey(), Math.min(remaining, Math.max(0, allowed)), Actionable.MODULATE, source);
                if (remaining == 0) break;
            }
            if (remaining != 0) return false;
        }
        return true;
    }
    /** Return exact receipts. Any anomalous rejection remains owned by the host, never by the world. */
    public static Map<AEItemKey, Long> deliver(MEStorage network, Map<AEItemKey, Long> items, IActionSource source) {
        var cells = cells(network);
        if (!fits(cells, items, source)) return Map.of();
        Map<AEItemKey, Long> received = new LinkedHashMap<>();
        for (var item : items.entrySet()) {
            long remaining = item.getValue();
            for (var cell : cells) {
                long accepted = cell.live().insert(item.getKey(), remaining, Actionable.MODULATE, source);
                remaining -= Math.clamp(accepted, 0, remaining);
                if (remaining == 0) break;
            }
            if (remaining < item.getValue()) received.put(item.getKey(), item.getValue() - remaining);
        }
        return received;
    }
}
