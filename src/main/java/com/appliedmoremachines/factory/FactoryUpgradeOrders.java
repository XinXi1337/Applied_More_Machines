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
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import java.util.function.BooleanSupplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A single batch of material requests, using one native crafting job at a time. */
public final class FactoryUpgradeOrders implements ICraftingRequester {
    private final BlockEntity owner;
    private final Supplier<IGrid> gridSource;
    private final Supplier<IGridNode> nodeSource;
    private final BooleanSupplier canSubmit;
    private final boolean strictPreflight;
    private final Delivery delivery;
    private final Map<AEKey, Long> pending = new LinkedHashMap<>();
    private ICraftingLink link;
    private final Map<java.util.UUID, ICraftingLink> confirmedLinks = new LinkedHashMap<>();
    private Future<ICraftingPlan> calculation;
    private final Map<AEKey, Future<ICraftingPlan>> preflight = new LinkedHashMap<>();
    private boolean checkedBatch;
    private IGrid planningGrid;
    private IActionSource submitSource;
    private Attempt attempt;
    private boolean failed;
    private long retryAt;
    private Map<AEKey, Long> missingAmounts = Map.of();

    @FunctionalInterface public interface Delivery {
        long insert(AEKey key, long count, Actionable mode);
    }

    public FactoryUpgradeOrders(FactoryControllerBlockEntity owner) {
        this(owner, owner::upgradeGrid, () -> owner.getMainNode().getNode(), owner::isUpgradeController, false, null);
    }

    public FactoryUpgradeOrders(BlockEntity owner, Supplier<IGrid> gridSource, Supplier<IGridNode> nodeSource,
            BooleanSupplier canSubmit, boolean strictPreflight, Delivery delivery) {
        this.owner = owner;
        this.gridSource = gridSource;
        this.nodeSource = nodeSource;
        this.canSubmit = canSubmit;
        this.strictPreflight = strictPreflight;
        this.delivery = delivery;
    }

    public boolean busy() { return link != null || !pending.isEmpty() || !confirmedLinks.isEmpty(); }
    public void trackConfirmed(ICraftingLink confirmed) {
        if (confirmed != null && !confirmed.isDone() && !confirmed.isCanceled()) {
            confirmedLinks.put(confirmed.getCraftingID(), confirmed);
            owner.setChanged();
        }
    }
    public boolean failed() { return failed; }
    public Map<AEKey, Long> takeMissingAmounts() {
        var result = missingAmounts;
        missingAmounts = Map.of();
        return result;
    }

    public static final class Attempt {
        private List<AEKey> missingIngredients = List.of();
        private Map<AEKey, Long> missingAmounts = Map.of();
        private boolean submitted;
        private boolean done;
        private final boolean checkSharedStock;

        public Attempt() { this(false); }
        public Attempt(boolean checkSharedStock) { this.checkSharedStock = checkSharedStock; }

        public List<AEKey> missingIngredients() { return missingIngredients; }
        public Map<AEKey, Long> missingAmounts() { return missingAmounts; }
        public boolean submitted() { return submitted; }
        public boolean done() { return done; }
    }

    public static List<AEKey> missingPatterns(ICraftingService service, Collection<? extends AEKey> items) {
        return items.stream().filter(key -> !service.isCraftable(key)).map(AEKey.class::cast).toList();
    }

    public boolean start(IGrid grid, Map<AEItemKey, Long> shortages, IActionSource source) {
        return start(grid, shortages, source, null);
    }

    public boolean start(IGrid grid, Map<AEItemKey, Long> shortages, IActionSource source, Attempt attempt) {
        return startResources(grid, shortages, source, attempt);
    }

    public boolean startResources(IGrid grid, Map<? extends AEKey, Long> shortages, IActionSource source, Attempt attempt) {
        if (busy() || shortages.isEmpty() || grid != gridSource.get()) return false;
        if (!shortages.keySet().stream().allMatch(grid.getCraftingService()::isCraftable)) return false;
        pending.putAll(shortages);
        submitSource = source;
        this.attempt = attempt;
        checkedBatch = false;
        missingAmounts = Map.of();
        failed = false;
        retryAt = 0;
        owner.setChanged();
        return true;
    }

    public void tick() {
        if (confirmedLinks.values().removeIf(order -> order.isDone() || order.isCanceled())) owner.setChanged();
        if (link != null) {
            if (link.isCanceled()) { stop(false); return; }
            if (!link.isDone()) return;
            link = null;
            if (pending.isEmpty()) attempt = null;
            owner.setChanged();
        }
        if (pending.isEmpty() || !canSubmit.getAsBoolean()) return;
        var grid = gridSource.get();
        if (grid == null || owner.getLevel().getGameTime() < retryAt) return;
        if (planningGrid != grid) resetCalculation();
        var item = pending.entrySet().iterator().next();
        var service = grid.getCraftingService();
        var source = submitSource == null ? IActionSource.ofMachine(this) : submitSource;
        try {
            if (strictPreflight && !checkedBatch && !prepareBatch(grid, service, source)) return;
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
                var missing = new LinkedHashMap<AEKey, Long>();
                collectMissing(plan, missing);
                failWithMissing(missing);
                return;
            }
            if (strictPreflight && !missingPatterns(service, pending.keySet()).isEmpty()) { stop(true); return; }
            var submission = service.submitJob(plan, this, null, false, source);
            if (submission.successful() && submission.link() != null) {
                if (attempt != null) attempt.submitted = true;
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

    private boolean prepareBatch(IGrid grid, ICraftingService service, IActionSource source) throws ExecutionException, InterruptedException {
        if (preflight.isEmpty()) {
            if (!missingPatterns(service, pending.keySet()).isEmpty()) { stop(true); return false; }
            planningGrid = grid;
            pending.forEach((key, count) -> preflight.put(key, service.beginCraftingCalculation(owner.getLevel(), () -> source,
                    key, count, CalculationStrategy.REPORT_MISSING_ITEMS)));
            return false;
        }
        if (preflight.values().stream().anyMatch(future -> !future.isDone())) return false;
        var missing = new LinkedHashMap<AEKey, Long>();
        boolean simulation = false;
        for (var future : preflight.values()) {
            var plan = future.get();
            if (plan.simulation()) { simulation = true; collectMissing(plan, missing); }
        }
        if (simulation) { failWithMissing(missing); return false; }
        if (attempt != null && attempt.checkSharedStock && preflight.size() > 1) {
            var used = new LinkedHashMap<AEKey, Long>();
            for (var future : preflight.values()) for (var item : future.get().usedItems()) {
                if (item.getLongValue() > 0)
                    used.merge(item.getKey(), item.getLongValue(), (a, b) -> a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b);
            }
            var storage = grid.getStorageService().getInventory();
            used.forEach((key, count) -> {
                long available = Math.clamp(storage.extract(key, count, Actionable.SIMULATE, source), 0, count);
                if (available < count) missing.put(key, count - available);
            });
            if (!missing.isEmpty()) { failWithMissing(missing); return false; }
        }
        calculation = preflight.values().iterator().next();
        preflight.clear();
        checkedBatch = true;
        return true;
    }

    private static void collectMissing(ICraftingPlan plan, Map<AEKey, Long> missing) {
        for (var entry : plan.missingItems()) if (entry.getLongValue() > 0) {
            missing.merge(entry.getKey(), entry.getLongValue(), (a, b) -> a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b);
        }
    }

    private void failWithMissing(Map<AEKey, Long> missing) {
        if (attempt != null) {
            attempt.missingIngredients = List.copyOf(missing.keySet());
            attempt.missingAmounts = Map.copyOf(missing);
        }
        missingAmounts = Collections.unmodifiableMap(missing);
        stop(true);
    }

    public void resetCalculation() {
        if (calculation != null) calculation.cancel(false);
        preflight.values().forEach(future -> future.cancel(false));
        preflight.clear();
        calculation = null;
        planningGrid = null;
    }

    public void cancel() {
        var active = link;
        var confirmed = List.copyOf(confirmedLinks.values());
        confirmedLinks.clear();
        missingAmounts = Map.of();
        stop(false);
        if (active != null && !active.isDone() && !active.isCanceled()) active.cancel();
        confirmed.forEach(order -> { if (!order.isDone() && !order.isCanceled()) order.cancel(); });
    }

    private void stop(boolean error) {
        resetCalculation();
        pending.clear();
        link = null;
        submitSource = null;
        if (attempt != null) attempt.done = true;
        attempt = null;
        failed = error;
        owner.setChanged();
    }

    @Override public IGridNode getActionableNode() { return nodeSource.get(); }
    @Override public ImmutableSet<ICraftingLink> getRequestedJobs() {
        var active = ImmutableSet.<ICraftingLink>builder();
        if (link != null && !link.isDone() && !link.isCanceled()) active.add(link);
        for (var order : confirmedLinks.values()) if (!order.isDone() && !order.isCanceled()) active.add(order);
        return active.build();
    }
    @Override public long insertCraftedItems(ICraftingLink caller, AEKey what, long amount, Actionable mode) {
        var node = getActionableNode();
        if ((link == null || !link.getCraftingID().equals(caller.getCraftingID()))
                && !confirmedLinks.containsKey(caller.getCraftingID()) || node == null || !node.isActive()) return 0;
        if (amount <= 0) return 0;
        long direct = delivery == null ? 0 : Math.clamp(delivery.insert(what, amount, mode), 0, amount);
        if (direct == amount) return direct;
        long remainder = amount - direct;
        return direct + Math.clamp(node.getGrid().getStorageService().getInventory().insert(what, remainder,
                mode, IActionSource.ofMachine(this)), 0, remainder);
    }
    @Override public void jobStateChange(ICraftingLink changed) { owner.setChanged(); }

    public void save(CompoundTag tag, HolderLookup.Provider lookup) {
        if (!confirmedLinks.isEmpty()) {
            var list = new net.minecraft.nbt.ListTag();
            for (var order : confirmedLinks.values()) if (!order.isDone() && !order.isCanceled()) {
                var data = new CompoundTag();
                order.writeToNBT(data);
                list.add(data);
            }
            if (!list.isEmpty()) tag.put("ConfirmedMaterialOrders", list);
        }
        if (!pending.isEmpty()) tag.put("UpgradeOrderPending", FactoryAmounts.save(pending, lookup));
        if (link != null) {
            var data = new CompoundTag();
            link.writeToNBT(data);
            tag.put("UpgradeOrderLink", data);
        }
    }

    public void load(CompoundTag tag, HolderLookup.Provider lookup) {
        load(tag, lookup, false);
    }

    public void load(CompoundTag tag, HolderLookup.Provider lookup, boolean allowResources) {
        resetCalculation();
        checkedBatch = false;
        missingAmounts = Map.of();
        pending.clear();
        confirmedLinks.clear();
        var confirmed = tag.getList("ConfirmedMaterialOrders", CompoundTag.TAG_COMPOUND);
        for (int i = 0; i < confirmed.size(); i++) {
            var data = confirmed.getCompound(i);
            if (data.hasUUID("craftId") && data.getBoolean("req")) {
                var order = new CraftingLink(data, this);
                if (!order.isDone() && !order.isCanceled()) confirmedLinks.put(order.getCraftingID(), order);
            }
        }
        var amounts = FactoryAmounts.load(tag.getList("UpgradeOrderPending", CompoundTag.TAG_COMPOUND), lookup);
        if (amounts != null) amounts.forEach((key, amount) -> { if (allowResources || key instanceof AEItemKey) pending.put(key, amount); });
        var saved = tag.getCompound("UpgradeOrderLink");
        link = saved.hasUUID("craftId") && saved.getBoolean("req") ? new CraftingLink(saved, this) : null;
    }
}
