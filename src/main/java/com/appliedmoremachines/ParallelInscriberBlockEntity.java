package com.appliedmoremachines;

import com.appliedmoremachines.processing.MachineTime;

import com.appliedmoremachines.production.*;

import appeng.blockentity.misc.InscriberBlockEntity;
import appeng.recipes.handlers.InscriberRecipe;
import com.appliedmoremachines.inscriber.ParallelInscriberRecipes;
import com.appliedmoremachines.processing.MachineProcessingRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Native AE2 machine with only its completed batch size changed. */
public final class ParallelInscriberBlockEntity extends InscriberBlockEntity implements MultiplicationHost, MachineTime.Target {
    private final MachineTime.State machineTime = new MachineTime.State();
    @Override public MachineTime.State machineTime() { return machineTime; }
    @Override public boolean acceptsMachineTime() { return false; }
    private final MultiplicationUpgrade multiplicationUpgrade = new MultiplicationUpgrade(this);
    @Override public MultiplicationUpgrade multiplicationUpgrade() { return multiplicationUpgrade; }

    private final int parallel;
    private double recipeFee = -1;

    @Override public InscriberRecipe getTask() {
        var world = getLevel();
        if (world == null) return super.getTask();
        var rules = processingRules(world);
        if (rules.additions().isEmpty() && rules.excluded().isEmpty() && rules.fees().isEmpty()) {
            recipeFee = -1;
            return super.getTask();
        }
        var inv = getInternalInventory();
        var match = ParallelInscriberRecipes.find(world, rules, inv.getStackInSlot(2), inv.getStackInSlot(0), inv.getStackInSlot(1));
        recipeFee = match == null ? -1 : match.fee();
        return match == null ? null : match.recipe();
    }

    public MachineProcessingRecipes.Catalog processingRules(net.minecraft.world.level.Level world) {
        return MachineProcessingRecipes.forMachine(world, parallel == 8 ? "inscriber_x8" : "inscriber_x64");
    }

    public double recipeEnergyScale() { return recipeFee < 0 ? 1 : recipeFee / (10 * getMaxProcessingTime()); }

    public ParallelInscriberBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int parallel) {
        super(type, pos, state);
        this.parallel = parallel;
    }

    private appeng.api.upgrades.IUpgradeInventory dedicatedNativeUpgrades;
    @Override public appeng.api.upgrades.IUpgradeInventory getUpgrades() {
        var original = super.getUpgrades();
        if (multiplicationUpgrade == null) return original; // Super construction can call virtual methods.
        if (dedicatedNativeUpgrades == null) dedicatedNativeUpgrades = new com.appliedmoremachines.inscriber.InscriberUpgradeInventory(original, this);
        return dedicatedNativeUpgrades;
    }
    public void ejectDisabledNativeUpgrades() {
        var nativeUpgrades = super.getUpgrades();
        for (int slot = 0; slot < nativeUpgrades.size(); slot++) {
            var stack = nativeUpgrades.getStackInSlot(slot);
            if (stack.isEmpty() || MachineUpgradeRules.allowed(this, stack)) continue;
            nativeUpgrades.setItemDirect(slot, net.minecraft.world.item.ItemStack.EMPTY);
            nativeUpgrades.sendChangeNotification(slot);
            MachineUpgradeRules.refund(this, stack);
        }
    }
    @Override public void onReady() {
        super.onReady();
        if (getLevel() instanceof net.minecraft.server.level.ServerLevel) {
            MachineUpgradeRules.track(this);
            MachineUpgradeRules.tick(this);
        }
    }

    @Override public appeng.api.networking.ticking.TickRateModulation tickingRequest(appeng.api.networking.IGridNode node, int elapsed) {
        if (!MachineTime.enter(this)) return appeng.api.networking.ticking.TickRateModulation.SAME;
        // Migrate the previously accepted card without leaving it visible to DE's native output hooks.
        var nativeUpgrades = super.getUpgrades();
        for (int slot = 0; slot < nativeUpgrades.size(); slot++) {
            var stack = nativeUpgrades.getStackInSlot(slot);
            if (MultiplicationUpgrade.isCard(stack) && multiplicationUpgrade.isEmpty()) {
                multiplicationUpgrade.setItem(0, stack.copyWithCount(1));
                nativeUpgrades.setItemDirect(slot, stack.getCount() == 1 ? net.minecraft.world.item.ItemStack.EMPTY
                        : stack.copyWithCount(stack.getCount() - 1));
            }
        }
        if (!multiplicationUpgrade.tick()) return appeng.api.networking.ticking.TickRateModulation.SLOWER;
        return super.tickingRequest(node, elapsed);
    }
    @Override public appeng.api.networking.ticking.TickingRequest getTickingRequest(appeng.api.networking.IGridNode node) {
        return multiplicationUpgrade.hasPending()
                ? new appeng.api.networking.ticking.TickingRequest(appeng.core.settings.TickRates.Inscriber, false)
                : super.getTickingRequest(node);
    }

    public int parallelLimit() { return parallel; }
    public int outputCapacity() { return parallel == 8 ? 512 : 1024; }

    @Override public void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup) {
        // ItemStack's disk codec limits count to 99. Save its components with count one
        // and the true quantity separately, without changing the item or its stack-size component.
        var output = getInternalInventory().getStackInSlot(3);
        int count = output.getCount();
        try {
            if (!output.isEmpty()) output.setCount(1);
            super.saveAdditional(tag, lookup);
            multiplicationUpgrade.save(tag, lookup);
        } finally {
            if (count > 0) output.setCount(count);
        }
        tag.putInt("ParallelOutputCount", count);
    }

    @Override public void loadTag(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup) {
        super.loadTag(tag, lookup);
        multiplicationUpgrade.load(tag, lookup);
        var output = getInternalInventory().getStackInSlot(3);
        if (!output.isEmpty() && tag.contains("ParallelOutputCount", net.minecraft.nbt.Tag.TAG_INT)) {
            output.setCount(Math.max(0, tag.getInt("ParallelOutputCount")));
        }
    }

    @Override public void addAdditionalDrops(net.minecraft.world.level.Level level, BlockPos pos,
            java.util.List<net.minecraft.world.item.ItemStack> drops) {
        var contents = new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
        super.addAdditionalDrops(level, pos, contents);
        contents.addAll(multiplicationUpgrade.takeDrops());
        for (var stack : contents) {
            int remaining = stack.getCount();
            while (remaining > 0) {
                int amount = Math.min(remaining, stack.getMaxStackSize());
                drops.add(stack.copyWithCount(amount));
                remaining -= amount;
            }
        }
    }
}
