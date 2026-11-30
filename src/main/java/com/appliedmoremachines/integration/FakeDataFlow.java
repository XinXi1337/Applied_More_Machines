package com.appliedmoremachines.integration;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.StorageCells;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class FakeDataFlow {
    public static final ResourceLocation RECIPE = ResourceLocation.parse("ae2mm:fake/data_corrosion_liquid");
    public static final ResourceLocation CORROSION_FLUID = ResourceLocation.parse("data_energistics:data_corrosion_liquid");
    private static final String MOD = "data_energistics";
    private static final ResourceLocation METEORITE = ResourceLocation.fromNamespaceAndPath(MOD, "data_meteorite_2");
    private static final IActionSource SOURCE = IActionSource.empty();

    private FakeDataFlow() {}

    public static AEKey key() { return Key.VALUE; }

    private static final class Key {
        private static final AEKey VALUE = resolve();

        private static AEKey resolve() {
            if (!BuiltInRegistries.ITEM.containsKey(METEORITE)) return null;
            try {
                return (AEKey) Class.forName("com.fish_dan_.data_energistics.integration.ae.ae2.key.DataFlowKey")
                        .getMethod("of").invoke(null);
            } catch (ReflectiveOperationException | LinkageError unavailable) {
                return null;
            }
        }
    }

    public static boolean isCarrier(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals(MOD) && id.getPath().startsWith("portable_digital_storage_cell_");
    }

    public static GenericStack wrappedData(ItemStack stack) {
        var wrapped = GenericStack.unwrapItemStack(stack);
        return wrapped != null && wrapped.amount() > 0 && wrapped.what().equals(key()) ? wrapped : null;
    }

    public static long available(List<ItemStack> inputs, long limit) {
        AEKey key = key();
        if (key == null) return 0;
        long available = 0;
        for (ItemStack stack : inputs) {
            if (stack.getCount() != 1) continue;
            var wrapped = wrappedData(stack);
            if (wrapped != null) {
                available += Math.min(limit - available, wrapped.amount());
                if (available == limit) break;
                continue;
            }
            if (!isCarrier(stack)) continue;
            var cell = StorageCells.getCellInventory(stack.copy(), null);
            if (cell == null) continue;
            available += Math.clamp(cell.extract(key, limit - available, Actionable.SIMULATE, SOURCE), 0, limit - available);
            if (available == limit) break;
        }
        return available;
    }

    /** The originals are untouched until the whole amount can be consumed. */
    public static Map<Integer, ItemStack> planDebit(List<ItemStack> inputs, long amount) {
        Map<Integer, ItemStack> changes = new LinkedHashMap<>();
        AEKey key = key();
        if (key == null) return null;
        for (int i = 0; i < inputs.size() && amount > 0; i++) {
            ItemStack stack = inputs.get(i);
            if (stack.getCount() != 1) continue;
            var wrapped = wrappedData(stack);
            if (wrapped != null) {
                long taken = Math.min(wrapped.amount(), amount);
                changes.put(i, taken == wrapped.amount() ? ItemStack.EMPTY : GenericStack.wrapInItemStack(
                        new GenericStack(key, wrapped.amount() - taken)));
                amount -= taken;
                continue;
            }
            if (!isCarrier(stack)) continue;
            var copy = stack.copy();
            var cell = StorageCells.getCellInventory(copy, null);
            if (cell == null) continue;
            long taken = Math.clamp(cell.extract(key, amount, Actionable.MODULATE, SOURCE), 0, amount);
            if (taken == 0) continue;
            cell.persist();
            changes.put(i, copy);
            amount -= taken;
        }
        return amount == 0 ? changes : null;
    }
}
