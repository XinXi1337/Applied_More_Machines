package com.appliedmoremachines.factory;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.CraftingSubmitErrorCode;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.crafting.CraftingLink;
import com.appliedmoremachines.FactoryControllerBlockEntity;
import com.google.common.collect.ImmutableSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** A single batch of material requests, using one native crafting job at a time. */
public final class FactoryUpgradeOrders implements ICraftingRequester {
    private final FactoryControllerBlockEntity owner;
    private final Map<AEItemKey, Long> pending = new LinkedHashMap<>();
    private ICraftingLink link;
    private Future<ICraftingPlan> calculation;
    private IGrid planningGrid;
    private IActionSource submitSource;
    private Attempt attempt;
    private boolean failed;
    private long retryAt;

    public FactoryUpgradeOrders(FactoryControllerBlockEntity owner) { this.owner = owner; }

    public boolean busy() { return link != null || !pending.isEmpty(); }
    public boolean failed() { return failed; }

    public static final class Attempt {
        private List<AEKey> missingIngredients = List.of();

        public List<AEKey> missingIngredients() { return missingIngredients; }
    }

    public static List<AEKey> missingPatterns(ICraftingService service, Collection<AEItemKey> items) {
        return items.stream().filter(key -> !service.isCraftable(key)).map(AEKey.class::cast).toList();
    }

    public boolean start(IGrid grid, Map<AEItemKey, Long> shortages, IActionSource source) {
        return start(grid, shortages, source, null);
    }

    public boolean start(IGrid grid, Map<AEItemKey, Long> shortages, IActionSource source, Attempt attempt) {
        if (busy() || shortages.isEmpty() || grid != owner.upgradeGrid()) return false;
        if (!shortages.keySet().stream().allMatch(grid.getCraftingService()::isCraftable)) return false;
        pending.putAll(shortages);
        submitSource = source;
        this.attempt = attempt;
        failed = false;
        retryAt = 0;
        owner.setChanged();
        return true;
    }

    public void tick() {
        if (link != null) {
            if (link.isCanceled()) { stop(false); return; }
            if (!link.isDone()) return;
            link = null;
            if (pending.isEmpty()) attempt = null;
            owner.setChanged();
        }
        if (pending.isEmpty() || !owner.isUpgradeController()) return;
        var grid = owner.upgradeGrid();
        if (grid == null || owner.getLevel().getGameTime() < retryAt) return;
        if (planningGrid != grid) resetCalculation();
        var item = pending.entrySet().iterator().next();
        var service = grid.getCraftingService();
        var source = submitSource == null ? IActionSource.ofMachine(this) : submitSource;
        try {
            if (calculation == null) {
                if (!service.isCraftable(item.getKey())) { stop(true); return; }
                planningGrid = grid;
                calculation = service.beginCraftingCalculation(owner.getLevel(), () -> source,
                        item.getKey(), item.getValue(), CalculationStrategy.REPORT_MISSING_ITEMS);
                return;
            }
            if (!calculation.isDone()) return;
            var plan = calculation.get();
            resetCalculation();
            if (plan.simulation()) {
                if (attempt != null) {
                    var missing = new ArrayList<AEKey>();
                    for (var entry : plan.missingItems()) if (entry.getLongValue() > 0) missing.add(entry.getKey());
                    attempt.missingIngredients = List.copyOf(missing);
                }
                stop(true);
                return;
            }
            var submission = service.submitJob(plan, this, null, false, source);
            if (submission.successful() && submission.link() != null) {
                link = submission.link();
                pending.remove(item.getKey());
                owner.setChanged();
            } else if (submission.errorCode() == CraftingSubmitErrorCode.NO_CPU_FOUND
                    || submission.errorCode() == CraftingSubmitErrorCode.NO_SUITABLE_CPU_FOUND
                    || submission.errorCode() == CraftingSubmitErrorCode.CPU_BUSY
                    || submission.errorCode() == CraftingSubmitErrorCode.CPU_OFFLINE) {
                retryAt = owner.getLevel().getGameTime() + 40;
            } else stop(true);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            stop(true);
        } catch (ExecutionException | RuntimeException exception) {
            stop(true);
        }
    }

    public void resetCalculation() {
        if (calculation != null) calculation.cancel(false);
        calculation = null;
        planningGrid = null;
    }

    public void cancel() {
        var active = link;
        stop(false);
        if (active != null && !active.isDone() && !active.isCanceled()) active.cancel();
    }

    private void stop(boolean error) {
        resetCalculation();
        pending.clear();
        link = null;
        submitSource = null;
        attempt = null;
        failed = error;
        owner.setChanged();
    }

    @Override public IGridNode getActionableNode() { return owner.getMainNode().getNode(); }
    @Override public ImmutableSet<ICraftingLink> getRequestedJobs() {
        return link == null || link.isDone() || link.isCanceled() ? ImmutableSet.of() : ImmutableSet.of(link);
    }
    @Override public long insertCraftedItems(ICraftingLink caller, AEKey what, long amount, Actionable mode) {
        var node = getActionableNode();
        if (link == null || !link.getCraftingID().equals(caller.getCraftingID()) || node == null || !node.isActive()) return 0;
        return node.getGrid().getStorageService().getInventory().insert(what, amount, mode, IActionSource.ofMachine(this));
    }
    @Override public void jobStateChange(ICraftingLink changed) { owner.setChanged(); }

    public void save(CompoundTag tag, HolderLookup.Provider lookup) {
        if (!pending.isEmpty()) tag.put("UpgradeOrderPending", FactoryAmounts.save(pending, lookup));
        if (link != null) {
            var data = new CompoundTag();
            link.writeToNBT(data);
            tag.put("UpgradeOrderLink", data);
        }
    }

    public void load(CompoundTag tag, HolderLookup.Provider lookup) {
        pending.clear();
        var amounts = FactoryAmounts.load(tag.getList("UpgradeOrderPending", CompoundTag.TAG_COMPOUND), lookup);
        if (amounts != null) amounts.forEach((key, amount) -> { if (key instanceof AEItemKey item) pending.put(item, amount); });
        var saved = tag.getCompound("UpgradeOrderLink");
        link = saved.hasUUID("craftId") && saved.getBoolean("req") ? new CraftingLink(saved, this) : null;
    }
}
