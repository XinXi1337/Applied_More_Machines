package com.appliedmoremachines.adaptive;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.parts.automation.ForgeExternalStorageStrategy;
import com.appliedmoremachines.AdaptiveCompactFactoryBlockEntity;
import com.appliedmoremachines.integration.FakeDataFlow;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Adds one resource key to the normal item and fluid sides without replacing their rules. */
public final class AdaptiveDataFlowStorage implements MEStorage {
    private final AdaptiveCompactFactoryBlockEntity machine;
    private final Direction side;
    private final MEStorage items;
    private final MEStorage fluids;

    private AdaptiveDataFlowStorage(AdaptiveCompactFactoryBlockEntity machine, Direction side, MEStorage items, MEStorage fluids) {
        this.machine = machine;
        this.side = side;
        this.items = items;
        this.fluids = fluids;
    }

    public static MEStorage create(AdaptiveCompactFactoryBlockEntity machine, Direction side) {
        if (!(machine.getLevel() instanceof ServerLevel level) || machine.kind() != AdaptiveKind.REAL || FakeDataFlow.key() == null)
            return null;
        var pos = machine.getBlockPos();
        var items = ForgeExternalStorageStrategy.createItem(level, pos, side).createWrapper(false, () -> {});
        var fluids = ForgeExternalStorageStrategy.createFluid(level, pos, side).createWrapper(false, () -> {});
        return new AdaptiveDataFlowStorage(machine, side, items, fluids);
    }

    @Override public Component getDescription() { return machine.getDisplayName(); }

    private MEStorage standard(AEKey key) {
        if (key instanceof AEItemKey) return items;
        if (key instanceof AEFluidKey) return fluids;
        return null;
    }

    @Override public long insert(AEKey key, long amount, Actionable mode, IActionSource source) {
        var standard = standard(key);
        if (standard != null) return standard.insert(key, amount, mode, source);
        if (amount <= 0 || !key.equals(FakeDataFlow.key()) || machine.kind() != AdaptiveKind.REAL || machine.isRemoved()
                || !machine.getItem(AdaptiveCompactFactoryBlockEntity.OUTPUT).isEmpty()) return 0;
        var recipe = corrosionRecipe();
        if (recipe == null) return 0;

        int slot = -1;
        int empty = -1;
        long inSlot = 0;
        long free = machine.capacity();
        for (int i = 0; i < machine.kind().inputs; i++) {
            var stack = machine.getItem(i);
            if (stack.isEmpty() && empty == -1) empty = i;
            var data = FakeDataFlow.wrappedData(stack);
            if (data == null || stack.getCount() != 1) continue;
            free -= Math.min(free, data.amount());
            if (slot == -1) { slot = i; inSlot = data.amount(); }
        }
        if (slot == -1) slot = empty;
        if (slot == -1 || amount > free) return 0;

        // AE2 simulates each key separately. Reserve room for the companion ingredients
        // without counting the same empty slot for both the wrapper and the meteorites.
        if (mode.isSimulate()) {
            long copies = Math.ceilDiv(amount, recipe.dataFlow());
            var water = recipe.fluidInput();
            long requiredWater = copies * water.getAmount();
            if (requiredWater > machine.capacity() || machine.getFluidHandler(side).fill(
                    water.copyWithAmount((int) requiredWater), IFluidHandler.FluidAction.SIMULATE) != requiredWater) return 0;
            var material = recipe.inputs().getFirst();
            long remaining = copies * material.getCount();
            var target = machine.getAutomationInventory(side);
            for (int i = 0; i < machine.kind().inputs && remaining > 0; i++) {
                if (i == slot) continue;
                ItemStack offer = material.copyWithCount((int) Math.min(remaining, Integer.MAX_VALUE));
                remaining -= offer.getCount() - target.insertItem(i, offer, true).getCount();
            }
            if (remaining > 0) return 0;
        } else {
            machine.setItem(slot, GenericStack.wrapInItemStack(new GenericStack(key, inSlot + amount)));
        }
        return amount;
    }

    private FakeRecipes.Entry corrosionRecipe() {
        return NativeRecipes.all(machine.getLevel(), AdaptiveKind.REAL).stream()
                .map(NativeRecipes.Entry::nativeRecipe)
                .filter(recipe -> recipe instanceof FakeRecipes.Entry fake && fake.dataFlow() > 0)
                .map(FakeRecipes.Entry.class::cast).findFirst().orElse(null);
    }

    @Override public long extract(AEKey key, long amount, Actionable mode, IActionSource source) {
        var standard = standard(key);
        return standard == null ? 0 : standard.extract(key, amount, mode, source);
    }

    @Override public void getAvailableStacks(KeyCounter out) {
        if (items != null) items.getAvailableStacks(out);
        if (fluids != null) fluids.getAvailableStacks(out);
        if (machine.kind() != AdaptiveKind.REAL) return;
        long cap = machine.capacity();
        var slots = machine.getAutomationInventory(side);
        long amount = 0;
        for (int slot = 0; slot < machine.kind().inputs && amount < cap; slot++) {
            var stack = slots.getStackInSlot(slot);
            var data = FakeDataFlow.wrappedData(stack);
            if (data != null && stack.getCount() == 1) amount += Math.min(cap - amount, data.amount());
        }
        if (amount > 0) out.add(FakeDataFlow.key(), amount);
    }
}
