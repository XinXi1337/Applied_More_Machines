package com.appliedmoremachines.factory;

import com.appliedmoremachines.production.*;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import com.appliedmoremachines.FactoryControllerBlockEntity;
import com.appliedmoremachines.FactoryPatternBlockEntity;
import com.appliedmoremachines.FactoryUpgradeCards;
import com.appliedmoremachines.processing.MachineTime;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** Bounded, durable CPU input ownership and one shared round per multiblock. */
public final class FactoryProcessor {
    public static final int IDLE = 0, WORKING = 1, OFFLINE = 2, NO_POWER = 3,
            CHEMICAL_MISSING = 4, RECIPE_CHANGED = 5, OUTPUT_FULL = 6, UNFORMED = 7;
    private final FactoryProcessingData data;
    private static final String NATIVE_COST = "NativeEnergyAE";
    private static final String NATIVE_PAID = "PaidNativeAE";
    private boolean processingStructureChecked;
    private int paidTiers;

    public int paidTiers() { return paidTiers; }

    public boolean consumeTierInstaller(FactoryMachineTiers.Tier tier, net.minecraft.world.item.ItemStack held) {
        if (tier.cost() == 0 || held.getCount() < tier.cost()
                || FactoryMachineTiers.installer(BuiltInRegistries.ITEM.getKey(held.getItem())) != tier) return false;
        held.shrink(tier.cost());
        paidTiers |= tier.paymentBit();
        data.setDirty();
        return true;
    }

    public void clearTierPayments() {
        if (paidTiers == 0) return;
        paidTiers = 0;
        data.setDirty();
    }
    /** A run of identical native operations, also stored as one counted Work entry. */
    private static final class Work {
        final CompoundTag tag;
        final UUID job;
        final String recipe;
        int copies;
        Work(CompoundTag tag, int copies) {
            this.tag = tag;
            this.job = tag.getUUID("Job");
            this.recipe = tag.getString("Recipe");
            this.copies = copies;
        }
    }
    private final List<Work> work = new ArrayList<>();
    private final com.appliedmoremachines.structure.OutputReturnNotice returnNotice = new com.appliedmoremachines.structure.OutputReturnNotice();
    private final Map<String, Integer> recipeCounts = new LinkedHashMap<>();
    private final Map<UUID, Integer> jobCounts = new LinkedHashMap<>();
    private int queued, active;
    private Map<AEItemKey, IPatternDetails> available = new LinkedHashMap<>();
    private Set<AEItemKey> illegalPatterns = Set.of();
    private Set<ResourceLocation> machines = Set.of();
    private List<AEItemKey> installed = List.of();
    private FactoryControllerBlockEntity advertisedHost;
    private final Set<FactoryControllerBlockEntity> pendingProviderUpdates = new LinkedHashSet<>();
    private long refreshed = Long.MIN_VALUE, generation = -1, lastTick = Long.MIN_VALUE;
    private Object loadedRecipes;
    private long lastAccepted = Long.MIN_VALUE;
    private Map<AEItemKey, FactoryRecipes.Match> matches = new LinkedHashMap<>();
    private int bulkRecipeKinds;
    private int elapsed, duration, roundParallel, roundKinds, state, illegal, chemicalPaused;
    private double credit;
    private double standardRoundCost = FactoryEnergy.ROUND_COST;
    private boolean timeExpandedRound;
    private boolean validationRequired = true;
    private List<GenericStack> displayCache;

    public FactoryProcessor(FactoryProcessingData data) { this.data = data; }
    public boolean hasWork() { return !work.isEmpty(); }
    public boolean containsJob(UUID job) { return jobCounts.containsKey(job); }
    public void cancellationChanged() { displayCache = null; }
    public int state() { return state; }
    public int illegal() { return illegal; }
    public int chemicalPaused() { return chemicalPaused; }
    public int queued() { return queued; }
    public int activeCount() { return active; }
    public int progress() { return duration > 0 ? Math.clamp(elapsed * 1000 / duration, 0, 1000) : 0; }

    public List<IPatternDetails> patterns(FactoryControllerBlockEntity owner) {
        refresh(owner);
        return host(owner) == owner && owner.isFormed() ? List.copyOf(available.values()) : List.of();
    }

    public boolean busy(FactoryControllerBlockEntity owner) {
        return !owner.isFormed() || host(owner) != owner || queued >= capacity(owner);
    }

    public boolean push(FactoryControllerBlockEntity owner, IPatternDetails pattern, KeyCounter[] delivered) {
        var link = FactoryJobContext.current();
        if (link == null || link.isCanceled()) return false;
        try {
            return pushBatch(owner, pattern, FactoryAmounts.of(delivered), 1, link.getCraftingID());
        } catch (RuntimeException ex) { return false; }
    }

    /** Logical CPU copies may wrap a legal encoded pattern, but never change its native ratio. */
    private record BatchRecipe(IPatternDetails pattern, FactoryRecipes.Match match, long units) {}

    private BatchRecipe batchRecipe(FactoryControllerBlockEntity owner, IPatternDetails details) {
        refresh(owner);
        if (details == null || busy(owner)) return null;
        IPatternDetails canonical = available.get(details.getDefinition());
        if (canonical == null) return null;
        var match = cachedMatch(owner, canonical, null);
        if (match == null) return null;
        var outputs = FactoryAmounts.of(details.getOutputs());
        if (!outputs.keySet().equals(match.outputs().keySet())) return null;
        long units = 0;
        for (var entry : match.outputs().entrySet()) {
            long amount = outputs.get(entry.getKey()), base = entry.getValue();
            if (amount % base != 0 || amount / base < 1) return null;
            if (units != 0 && units != amount / base) return null;
            units = amount / base;
        }
        return units > 0 ? new BatchRecipe(canonical, match, units) : null;
    }

    public long batchCapacity(FactoryControllerBlockEntity owner, IPatternDetails pattern) {
        try {
            var recipe = batchRecipe(owner, pattern);
            return recipe == null ? 0 : recipeCapacity(owner, recipe) / recipe.units();
        } catch (RuntimeException ex) { return 0; }
    }

    private int recipeCapacity(FactoryControllerBlockEntity owner, BatchRecipe recipe) {
        int recipeQueued = recipeCounts.getOrDefault(recipe.match().recipe(), 0);
        // Buffer two maximum accelerated rounds of this kind, bounded by total capacity.
        return Math.max(0, Math.min(capacity(owner) - queued,
                maximumRecipeQueue(owner, recipe.match().parallelMultiplier()) - recipeQueued));
    }

    public int freeCapacity(FactoryControllerBlockEntity owner) {
        // The legacy ECO query has no pattern argument. Pattern-aware APIs advertise bulk capacity.
        return busy(owner) ? 0 : Math.min(maximumRecipeQueue(owner, 1), capacity(owner) - queued);
    }

    /** Total inputs are already extracted by the CPU. Accept all copies atomically or none. */
    public boolean pushBatch(FactoryControllerBlockEntity owner, IPatternDetails pattern,
            Map<AEKey, Long> inputs, long copies, UUID job) {
        if (job == null || data.canceled(job) || copies < 1) return false;
        BatchRecipe recipe;
        long count;
        try {
            var formation = owner.formation();
            if (!validStructure(owner) || !java.util.Objects.equals(formation, owner.formation())) return false;
            recipe = batchRecipe(owner, pattern);
            if (recipe == null) return false;
            count = Math.multiplyExact(copies, recipe.units());
            if (count > recipeCapacity(owner, recipe)
                    || !inputs.equals(FactoryAmounts.multiply(recipe.match().inputs(), count))) return false;
        } catch (RuntimeException ex) { return false; }
        var registries = owner.getLevel().registryAccess();
        CompoundTag task = new CompoundTag();
        task.putUUID("Job", job);
        task.put("Pattern", recipe.pattern().getDefinition().toTagGeneric(registries));
        task.put("Inputs", FactoryAmounts.save(recipe.match().inputs(), registries));
        task.put("Outputs", FactoryAmounts.save(recipe.match().outputs(), registries));
        task.put("Remainders", FactoryAmounts.save(recipe.match().remainders(), registries));
        task.put("Display", GenericStack.writeTag(registries, recipe.pattern().getPrimaryOutput()));
        task.putString("Recipe", recipe.match().recipe());
        append(work, task, (int) count);
        queued += (int) count;
        recipeCounts.merge(recipe.match().recipe(), (int) count, Integer::sum);
        jobCounts.merge(job, (int) count, Integer::sum);
        displayCache = null;
        lastAccepted = owner.getLevel().getGameTime();
        data.setDirty();
        // Ownership transfers only on true. The AE CPU already removed these inputs.
        return true;
    }

    public void tick(FactoryControllerBlockEntity owner) {
        if (!(owner.getLevel() instanceof ServerLevel level)) return;
        FactoryControllerBlockEntity host = host(owner);
        if (host != null && host != owner) return;
        if (lastTick == level.getGameTime()) return;
        lastTick = level.getGameTime();
        try {
            processTick(owner, host, level);
        } finally {
            returnNotice.observe(level, owner.getMainNode(), blocked -> {
                for (Work row : work) if (row.tag.getBoolean("Complete"))
                    com.appliedmoremachines.structure.OutputReturnNotice.collect(blocked, row.tag.getList("Outputs", Tag.TAG_COMPOUND));
            });
        }
    }

    private void processTick(FactoryControllerBlockEntity owner, FactoryControllerBlockEntity host, ServerLevel level) {
        refresh(owner);
        publishProviderUpdates();
        IGrid grid = host == null ? null : host.getMainNode().getGrid();
        IActionSource source = IActionSource.ofMachine(host == null ? owner : host);
        var registries = level.registryAccess();
        boolean canceledActive = work.stream().anyMatch(task -> task.tag.getBoolean("Active") && canceled(task));
        if (canceledActive) {
            boolean survivingActive = work.stream().anyMatch(task -> task.tag.getBoolean("Active") && !canceled(task));
            resetProgress();
            clearActive();
            if (!survivingActive) credit = 0;
            validationRequired = true;
            displayCache = null;
            data.setDirty();
        }
        if (grid != null) flush(grid, source, registries);
        if (!hasWork()) {
            processingStructureChecked = false;
            state = IDLE;
            elapsed = 0; credit = 0;
            return;
        }
        if (!owner.isFormed() || !validStructure(owner)) { pause(UNFORMED); return; }
        if (grid == null) { pause(OFFLINE); return; }
        boolean creative = FactoryUpgradeCards.creative(owner);
        if (!creative && work.stream().anyMatch(task -> task.tag.getBoolean("Complete"))) { pause(OUTPUT_FULL); return; }

        int nextDuration = creative ? 1 : FactoryUpgradeCards.durationTicks(owner);
        int parallel = FactoryUpgradeCards.parallel(owner);
        int kinds = kindSlots(owner);
        if (duration != nextDuration || roundParallel != parallel || roundKinds != kinds) {
            resetProgress();
            clearActive();
            duration = nextDuration; roundParallel = parallel; roundKinds = kinds;
            validationRequired = true;
            displayCache = null;
            data.setDirty();
        }

        int completedTimeCapacity = 0;
        // Recheck retained inputs and recipes before starting/resuming a round or after reloads.
        if (creative || activeCount() == 0 || validationRequired) {
            List<String> candidates = new ArrayList<>();
            List<Integer> copies = new ArrayList<>();
            Map<String, Integer> multipliers = new LinkedHashMap<>();
            Map<ValidationKey, Validated> validated = new LinkedHashMap<>();
            boolean missing = false, invalid = false, invalidActive = false;
            boolean haveActive = activeCount() > 0;
            for (Work batch : work) {
                CompoundTag task = batch.tag;
                copies.add(batch.copies);
                if (canceled(batch) || task.getBoolean("Complete")) {
                    candidates.add(null); continue;
                }
                var key = new ValidationKey(task.getCompound("Pattern"), task.getList("Inputs", Tag.TAG_COMPOUND),
                        task.getList("Outputs", Tag.TAG_COMPOUND));
                var result = validated.computeIfAbsent(key, ignored -> validate(owner, task, registries));
                boolean rejected = result.recipe() == null;
                if (!rejected) {
                    task.put("Remainders", FactoryAmounts.save(result.remainders(), registries));
                    if (result.nativeEnergyAE() < 0) {
                        task.remove(NATIVE_COST);
                        task.remove(NATIVE_PAID);
                    } else task.putDouble(NATIVE_COST, result.nativeEnergyAE());
                }
                invalidActive |= task.getBoolean("Active") && rejected;
                missing |= result.missing();
                invalid |= rejected && !result.missing();
                candidates.add(result.recipe());
                if (!rejected) multipliers.put(result.recipe(), result.multiplier());
            }
            if (creative) {
                if (candidates.stream().noneMatch(java.util.Objects::nonNull)) {
                    pause(missing ? CHEMICAL_MISSING : invalid ? RECIPE_CHANGED : OUTPUT_FULL);
                    return;
                }
                if (!checkProcessingStart(owner)) { pause(UNFORMED); return; }
                boolean boosted = MultiplicationUpgrade.active(owner);
                for (int i = 0; i < candidates.size(); i++) {
                    if (candidates.get(i) != null) complete(work.get(i).tag, boosted, registries);
                }
                // Leave remaining work eligible for revalidation on card removal or a recipe reload.
                validationRequired = true;
                state = WORKING;
                finishRound(grid, source, registries);
                if (work.stream().anyMatch(task -> task.tag.getBoolean("Complete"))) state = OUTPUT_FULL;
                return;
            }
            if (haveActive && invalidActive) {
                resetProgress();
                clearActive();
                haveActive = false;
                displayCache = null;
                data.setDirty();
            }
            if (!haveActive) {
                int timeParallel = MachineTime.parallelWithinCapacity(owner.formation(), parallel, duration, Integer.MAX_VALUE);
                var power = FactoryEnergy.source(grid, source);
                var selected = FactoryRoundPlanner.selectAffordable(candidates, copies, parallel, timeParallel, kinds, multipliers,
                        trial -> {
                            double fee = scaledStandardFee(trial, candidates, multipliers, normalAllowance(trial, candidates, parallel, kinds));
                            return fee <= FactoryEnergy.ROUND_COST || FactoryEnergy.canPay(power, credit, fee);
                        });
                if (selected.isEmpty()) { pause(missing ? CHEMICAL_MISSING : invalid ? RECIPE_CHANGED : OUTPUT_FULL); return; }
                int allowance = normalAllowance(selected, candidates, parallel, kinds);
                double fee = scaledStandardFee(selected, candidates, multipliers, allowance);
                // Native AE2's rolling operation budget can separate deliveries by four
                // ticks. Wait past that window before deciding a partial group is a tail.
                Map<String, Integer> counts = new LinkedHashMap<>();
                selected.forEach((index, count) -> counts.merge(candidates.get(index), count, Integer::sum));
                if (lastAccepted != Long.MIN_VALUE && level.getGameTime() - lastAccepted < 5
                        && counts.entrySet().stream().noneMatch(entry -> entry.getValue()
                                >= FactoryRoundPlanner.recipeLimit(allowance, multipliers.getOrDefault(entry.getKey(), 1)))) {
                    state = IDLE; return;
                }
                if (!checkProcessingStart(owner)) { pause(UNFORMED); return; }
                standardRoundCost = fee;
                timeExpandedRound = counts.entrySet().stream().anyMatch(entry -> entry.getValue()
                        > FactoryRoundPlanner.recipeLimit(allowance, multipliers.getOrDefault(entry.getKey(), 1)));
                int timeAllowance = FactoryRoundPlanner.recipeParallel(timeParallel, kinds, counts.size());
                if (MachineTime.rate() > duration && counts.entrySet().stream().allMatch(entry -> entry.getValue()
                        == FactoryRoundPlanner.recipeLimit(timeAllowance, multipliers.getOrDefault(entry.getKey(), 1)))) {
                    completedTimeCapacity = timeParallel;
                }
                List<Work> next = new ArrayList<>();
                for (int index = 0; index < work.size(); index++) {
                    Work batch = work.get(index);
                    int count = selected.getOrDefault(index, 0);
                    selectForRound(next, batch, count);
                    active += count;
                }
                work.clear(); work.addAll(next);
                displayCache = null;
                data.setDirty();
            }
            validationRequired = false;
        }
        if (!checkProcessingStart(owner)) { pause(UNFORMED); return; }
        if (!payRound(FactoryEnergy.source(grid, source))) { pause(NO_POWER); return; }
        state = WORKING;
        elapsed = MachineTime.advance(owner.formation(), elapsed, duration);
        data.setDirty();
        if (elapsed < duration) return;
        boolean boosted = MultiplicationUpgrade.active(owner);
        for (Work batch : work) {
            if (batch.tag.getBoolean("Active")) complete(batch.tag, boosted, registries);
        }
        MachineTime.completed(completedTimeCapacity);
        finishRound(grid, source, registries);
    }

    private static void complete(CompoundTag task, boolean multiplied, HolderLookup.Provider registries) {
        if (multiplied) {
            var outputs = FactoryAmounts.load(task.getList("Outputs", Tag.TAG_COMPOUND), registries);
            if (outputs == null) throw new IllegalStateException("Validated output became unavailable");
            Map<AEKey, Long> boosted = new LinkedHashMap<>();
            var remainders = FactoryAmounts.load(task.getList("Remainders", Tag.TAG_COMPOUND), registries);
            outputs.forEach((key, amount) -> {
                long returned = remainders == null ? 0 : Math.clamp(remainders.getOrDefault(key, 0L), 0, amount);
                boosted.put(key, Math.addExact(returned, MultiplicationUpgrade.boost(amount - returned)));
            });
            task.put("Outputs", FactoryAmounts.save(boosted, registries));
        }
        task.putBoolean("Active", false);
        task.putBoolean("Complete", true);
        task.put("Inputs", new ListTag());
        task.remove(NATIVE_COST);
        task.remove(NATIVE_PAID);
    }

    private void finishRound(IGrid grid, IActionSource source, HolderLookup.Provider registries) {
        active = 0;
        elapsed = 0; credit = 0;
        standardRoundCost = FactoryEnergy.ROUND_COST;
        timeExpandedRound = false;
        displayCache = null;
        data.setDirty();
        flush(grid, source, registries);
        if (!hasWork()) {
            processingStructureChecked = false;
            state = IDLE;
        }
    }

    private static int normalAllowance(Map<Integer, Integer> selected, List<String> recipes, int parallel, int kinds) {
        int selectedKinds = (int) selected.keySet().stream().map(recipes::get).distinct().count();
        return FactoryRoundPlanner.recipeParallel(parallel, kinds, selectedKinds);
    }

    private double scaledStandardFee(Map<Integer, Integer> selected, List<String> recipes,
            Map<String, Integer> multipliers, int allowance) {
        Map<String, Integer> standardCounts = new LinkedHashMap<>();
        selected.forEach((index, count) -> {
            if (!work.get(index).tag.contains(NATIVE_COST)) standardCounts.merge(recipes.get(index), count, Integer::sum);
        });
        double factor = 1;
        for (var entry : standardCounts.entrySet()) {
            factor = Math.max(factor, (double) entry.getValue()
                    / FactoryRoundPlanner.recipeLimit(allowance, multipliers.getOrDefault(entry.getKey(), 1)));
        }
        return FactoryEnergy.ROUND_COST * factor;
    }

    private static void selectForRound(List<Work> next, Work work, int count) {
        if (count == 0) {
            append(next, work.tag, work.copies);
            return;
        }
        var selected = work.tag.copy();
        selected.putBoolean("Active", true);
        if (count < work.copies) {
            // Assign credit to the selected copies first and keep the balance with the queued copies.
            double paid = nativePaid(work.tag);
            if (paid > 0) {
                double selectedPaid = Math.min(paid, work.tag.getDouble(NATIVE_COST) * count);
                writeNativePaid(selected, selectedPaid);
                writeNativePaid(work.tag, paid - selectedPaid);
            }
        }
        append(next, selected, count);
        append(next, work.tag, work.copies - count);
    }

    private boolean payRound(FactoryEnergy.Source source) {
        boolean standardFee = false;
        for (Work batch : work) {
            var task = batch.tag;
            if (!task.getBoolean("Active")) continue;
            if (!task.contains(NATIVE_COST)) {
                standardFee = true;
                continue;
            }
            double cost = task.getDouble(NATIVE_COST) * batch.copies;
            double previous = nativePaid(task);
            double paid = FactoryEnergy.payNative(source, previous, cost);
            if (paid != previous) {
                writeNativePaid(task, paid);
                data.setDirty();
            }
            if (paid < cost) return false;
        }
        if (!standardFee) return true;
        double paid = FactoryEnergy.pay(source, credit, standardRoundCost);
        if (paid != credit) { credit = paid; data.setDirty(); }
        return credit + 0.000001 >= standardRoundCost;
    }

    private static double nativePaid(CompoundTag tag) {
        double paid = tag.getDouble(NATIVE_PAID);
        return Double.isFinite(paid) && paid > 0 ? paid : 0;
    }

    private static void writeNativePaid(CompoundTag tag, double paid) {
        if (paid > 0) tag.putDouble(NATIVE_PAID, paid);
        else tag.remove(NATIVE_PAID);
    }

    private record Transfer(Work work, String field, Map<AEKey, Long> amounts) {}
    private record Allocation(AEKey key, long amount, int full, long partial) {}

    private void flush(IGrid grid, IActionSource source, HolderLookup.Provider registries) {
        List<Transfer> transfers = new ArrayList<>();
        Map<AEKey, Long> totals = new LinkedHashMap<>();
        for (Work batch : work) {
            boolean complete = batch.tag.getBoolean("Complete");
            if (!complete && !canceled(batch)) continue;
            String field = complete ? "Outputs" : "Inputs";
            var amounts = FactoryAmounts.load(batch.tag.getList(field, Tag.TAG_COMPOUND), registries);
            if (amounts == null) continue;
            transfers.add(new Transfer(batch, field, amounts));
            amounts.forEach((key, amount) -> totals.merge(key, saturatedProduct(amount, batch.copies),
                    FactoryProcessor::saturatedSum));
        }
        // AE notifies crafting CPUs on each storage insertion. Thousands of 1mB outputs
        // must become one insertion per key, then only the accepted amount leaves our ledger.
        var inventory = grid.getStorageService().getInventory();
        totals.replaceAll((key, amount) -> Math.clamp(inventory.insert(key, amount, Actionable.MODULATE, source), 0, amount));
        Map<Work, List<Work>> replacements = new IdentityHashMap<>();
        for (Transfer transfer : transfers) {
            if (transfer.amounts().isEmpty() || transfer.amounts().keySet().stream().anyMatch(key -> totals.get(key) > 0)) {
                replacements.put(transfer.work(), retain(transfer, totals, registries));
            }
        }
        if (!replacements.isEmpty()) {
            // Compact once instead of shifting an ArrayList for every completed operation.
            // Storage callbacks may have appended work; preserve those new deliveries too.
            List<Work> next = new ArrayList<>();
            for (Work batch : work) {
                for (Work retained : replacements.getOrDefault(batch, List.of(batch))) {
                    append(next, retained.tag, retained.copies);
                }
            }
            work.clear(); work.addAll(next);
            reindex(); displayCache = null; data.setDirty();
        }
        data.pruneCancellations();
    }

    /** Split only at a partial insertion boundary, preserving each operation's remaining keys. */
    private static List<Work> retain(Transfer transfer, Map<AEKey, Long> accepted, HolderLookup.Provider registries) {
        Work batch = transfer.work();
        List<Allocation> allocations = new ArrayList<>();
        Set<Integer> boundaries = new TreeSet<>();
        boundaries.add(0); boundaries.add(batch.copies);
        transfer.amounts().forEach((key, amount) -> {
            long take = Math.min(accepted.get(key), saturatedProduct(amount, batch.copies));
            accepted.put(key, accepted.get(key) - take);
            int full = (int) (take / amount);
            long partial = take % amount;
            allocations.add(new Allocation(key, amount, full, partial));
            boundaries.add(full);
            if (partial > 0) boundaries.add(full + 1);
        });
        List<Work> result = new ArrayList<>();
        int start = 0;
        for (int end : boundaries) {
            if (end == start) continue;
            Map<AEKey, Long> remaining = new LinkedHashMap<>();
            for (Allocation allocation : allocations) {
                long amount = start < allocation.full() ? 0 : allocation.amount()
                        - (start == allocation.full() ? allocation.partial() : 0);
                if (amount > 0) remaining.put(allocation.key(), amount);
            }
            if (!remaining.isEmpty()) {
                CompoundTag task = batch.tag.copy();
                task.put(transfer.field(), FactoryAmounts.save(remaining, registries));
                append(result, task, end - start);
            }
            start = end;
        }
        return result;
    }

    private static long saturatedProduct(long amount, int copies) {
        return amount > Long.MAX_VALUE / copies ? Long.MAX_VALUE : amount * copies;
    }
    private static long saturatedSum(long left, long right) {
        return left > Long.MAX_VALUE - right ? Long.MAX_VALUE : left + right;
    }

    private static void append(List<Work> target, CompoundTag tag, int copies) {
        if (copies <= 0) return;
        if (!target.isEmpty() && !tag.contains(NATIVE_PAID) && target.getLast().tag.equals(tag)) target.getLast().copies += copies;
        else target.add(new Work(tag, copies));
    }

    private void reindex() {
        queued = 0; active = 0;
        recipeCounts.clear(); jobCounts.clear();
        for (Work batch : work) {
            queued += batch.copies;
            if (batch.tag.getBoolean("Active")) active += batch.copies;
            recipeCounts.merge(batch.recipe, batch.copies, Integer::sum);
            jobCounts.merge(batch.job, batch.copies, Integer::sum);
        }
    }

    private void clearActive() {
        work.forEach(task -> task.tag.putBoolean("Active", false));
        active = 0;
        standardRoundCost = FactoryEnergy.ROUND_COST;
        timeExpandedRound = false;
    }

    private record ValidationKey(CompoundTag pattern, ListTag inputs, ListTag outputs) {}
    private record Validated(String recipe, boolean missing, int multiplier, Map<AEKey, Long> remainders, double nativeEnergyAE) {}
    private Validated validate(FactoryControllerBlockEntity owner, CompoundTag task, HolderLookup.Provider registries) {
        var inputs = FactoryAmounts.load(task.getList("Inputs", Tag.TAG_COMPOUND), registries);
        if (inputs == null || chemicalUnavailable(task)) return new Validated(null, true, 1, Map.of(), FactoryRecipes.STANDARD_ROUND_FEE);
        var key = AEKey.fromTagGeneric(registries, task.getCompound("Pattern"));
        IPatternDetails details = key instanceof AEItemKey item ? decode(item, owner) : null;
        var match = details == null ? null : cachedMatch(owner, details, inputs);
        return match == null ? new Validated(null, false, 1, Map.of(), FactoryRecipes.STANDARD_ROUND_FEE)
                : new Validated(match.recipe(), false, match.parallelMultiplier(), match.remainders(), match.nativeEnergyAE());
    }

    private boolean canceled(Work task) { return data.canceled(task.job); }
    private void pause(int reason) {
        if (reason == UNFORMED) processingStructureChecked = false;
        if (state != reason || elapsed != 0) validationRequired = true;
        state = reason;
        resetProgress();
    }
    private void resetProgress() { if (elapsed != 0) { elapsed = 0; data.setDirty(); } }
    private int capacity(FactoryControllerBlockEntity owner) {
        return FactoryRoundPlanner.totalQueue(intakeParallel(owner), kindSlots(owner), bulkRecipeKinds);
    }

    private int maximumRecipeQueue(FactoryControllerBlockEntity owner, int multiplier) {
        return FactoryRoundPlanner.recipeQueue(intakeParallel(owner), kindSlots(owner), multiplier);
    }

    private static int intakeParallel(FactoryControllerBlockEntity owner) {
        int base = FactoryUpgradeCards.parallel(owner), rate = MachineTime.requestedRate(owner);
        return rate <= 1 ? base : FactoryRoundPlanner.acceleratedParallel(base, rate, FactoryUpgradeCards.durationTicks(owner));
    }

    private int kindSlots(FactoryControllerBlockEntity owner) {
        return 1 + FactoryUpgradeCards.count(owner, FactoryUpgradeCards.Kind.MEKANISM_STACK);
    }

    private static IPatternDetails decode(AEItemKey key, FactoryControllerBlockEntity owner) {
        try { return PatternDetailsHelper.decodePattern(key, owner.getLevel()); }
        catch (RuntimeException ex) { return null; }
    }

    private boolean chemicalUnavailable(CompoundTag task) {
        return !FactoryRecipes.chemicalsAvailable() && task.toString().contains("appmek:");
    }

    public void refresh(FactoryControllerBlockEntity owner) {
        if (!(owner.getLevel() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        FactoryControllerBlockEntity nextHost = host(owner);
        var nextRecipes = level.getRecipeManager().getRecipes();
        boolean formed = owner.isFormed();
        var structure = FactoryStructure.definition();
        if (refreshed != Long.MIN_VALUE && now - refreshed < 20 && generation == FactoryRecipes.generation() && loadedRecipes == nextRecipes
                && advertisedHost == nextHost && (formed || available.isEmpty())) return;
        int nextUpgrades = formed ? structure.installedUpgrades(FactoryStructures.view(level), owner.formation()) : 0;
        refreshed = now;
        long nextGeneration = FactoryRecipes.generation();
        List<AEItemKey> nextInstalled = new ArrayList<>();
        List<FactoryPatternBlockEntity> assemblies = new ArrayList<>();
        Set<ResourceLocation> nextMachines = new LinkedHashSet<>();
        if (formed) {
            for (var upgrade : FactoryStructure.Upgrade.values()) if ((nextUpgrades & upgrade.bit()) != 0) nextMachines.add(upgrade.machine);
            for (var cell : structure.machineCells()) {
                var pos = owner.formation().position(cell.offset());
                if (!level.hasChunkAt(pos)) continue;
                nextMachines.add(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()));
            }
            for (var offset : FactoryStructure.definition().patternOffsets()) {
                var pos = owner.formation().position(offset);
                if (!level.hasChunkAt(pos)) continue;
                if (level.getBlockEntity(pos) instanceof FactoryPatternBlockEntity assembly) {
                    assemblies.add(assembly);
                    for (int slot = 0; slot < assembly.getContainerSize(); slot++) {
                        if (!assembly.getItem(slot).isEmpty()) nextInstalled.add(AEItemKey.of(assembly.getItem(slot)));
                    }
                }
            }
        }
        if (!installed.equals(nextInstalled) || !machines.equals(nextMachines) || generation != nextGeneration || loadedRecipes != nextRecipes) {
            installed = List.copyOf(nextInstalled); machines = Set.copyOf(nextMachines);
            matches.clear();
            validationRequired = true;
            generation = nextGeneration;
            loadedRecipes = nextRecipes;
            Map<AEItemKey, IPatternDetails> nextAvailable = new LinkedHashMap<>();
            Set<AEItemKey> nextIllegal = new LinkedHashSet<>();
            illegal = 0; chemicalPaused = 0;
            for (AEItemKey key : installed) {
                IPatternDetails details = decode(key, owner);
                if (!FactoryRecipes.chemicalsAvailable()
                        && key.toTagGeneric(level.registryAccess()).toString().contains("appmek:")) {
                    chemicalPaused++; continue;
                }
                if (details != null && cachedMatch(owner, details, null) != null) {
                    nextAvailable.put(key, details);
                } else {
                    illegal++;
                    nextIllegal.add(key);
                }
            }
            available = nextAvailable;
            illegalPatterns = Set.copyOf(nextIllegal);
            bulkRecipeKinds = (int) nextAvailable.keySet().stream().map(matches::get)
                    .filter(match -> match.parallelMultiplier() == FactoryRecipes.BULK_MULTIPLIER)
                    .map(FactoryRecipes.Match::recipe).distinct().count();
            queueProviderUpdates(owner);
        }
        for (var assembly : assemblies) assembly.updateIllegalPatterns(illegalPatterns);
        if (advertisedHost != nextHost) {
            if (advertisedHost != null) pendingProviderUpdates.add(advertisedHost);
            advertisedHost = nextHost;
            queueProviderUpdates(owner);
        }
    }

    private void queueProviderUpdates(FactoryControllerBlockEntity owner) {
        pendingProviderUpdates.addAll(FactoryUpgradeCards.controllers(owner));
    }

    private void publishProviderUpdates() {
        // AE refreshes providers synchronously and calls patterns() again. Publish only
        // from our server tick, after refresh committed its host and recipe snapshot.
        var updates = List.copyOf(pendingProviderUpdates);
        pendingProviderUpdates.clear();
        // Changes discovered by a callback stay queued until the next tick.
        for (var controller : updates) ICraftingProvider.requestUpdate(controller.getMainNode());
    }

    public static boolean validStructure(FactoryControllerBlockEntity owner) {
        FactoryStructures.refreshIfDue(owner);
        return owner.isFormed();
    }

    private boolean checkProcessingStart(FactoryControllerBlockEntity owner) {
        if (processingStructureChecked) return true;
        var formation = owner.formation();
        FactoryStructures.refresh(owner);
        return processingStructureChecked = owner.isFormed() && java.util.Objects.equals(formation, owner.formation());
    }

    /** Prefer the same deterministic controller even when its sibling is on a separate grid. */
    public static FactoryControllerBlockEntity host(FactoryControllerBlockEntity owner) {
        if (owner.getLevel() == null) return null;
        FactoryFormation identity = owner.processingFormation();
        if (identity == null) return null;
        for (var offset : FactoryStructure.definition().controllerOffsets()) {
            var pos = identity.position(offset);
            if (!owner.getLevel().hasChunkAt(pos)) continue;
            if (owner.getLevel().getBlockEntity(pos) instanceof FactoryControllerBlockEntity controller
                    && controller.getMainNode().isActive() && controller.getMainNode().isOnline()) {
                IGrid grid = controller.getMainNode().getGrid();
                if (grid != null) for (var node : grid.getNodes()) {
                    if (!(node.getOwner() instanceof FactoryControllerBlockEntity)) return controller;
                }
            }
        }
        return null;
    }

    public List<GenericStack> display(HolderLookup.Provider registries) {
        if (displayCache != null) return displayCache;
        Map<AEKey, Long> outputs = new LinkedHashMap<>();
        boolean active = activeCount() > 0;
        for (Work batch : work) {
            CompoundTag task = batch.tag;
            if (canceled(batch) || active && !task.getBoolean("Active")) continue;
            GenericStack stack;
            try { stack = GenericStack.readTag(registries, task.getCompound("Display")); }
            catch (RuntimeException ex) { continue; }
            if (stack == null) continue;
            if (outputs.size() >= 9 && !outputs.containsKey(stack.what())) continue;
            outputs.merge(stack.what(), Math.multiplyExact(stack.amount(), batch.copies), Math::addExact);
        }
        displayCache = outputs.entrySet().stream().map(entry -> new GenericStack(entry.getKey(), entry.getValue())).toList();
        return displayCache;
    }

    private FactoryRecipes.Match cachedMatch(FactoryControllerBlockEntity owner, IPatternDetails details,
            Map<AEKey, Long> inputs) {
        if (!(details instanceof appeng.crafting.pattern.AEProcessingPattern)) return null;
        AEItemKey definition = details.getDefinition();
        if (!matches.containsKey(definition)) matches.put(definition,
                FactoryRecipes.match(owner.getLevel(), machines, details, null));
        var result = matches.get(definition);
        return result != null && (inputs == null || result.inputs().equals(inputs)) ? result : null;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag tasks = new ListTag();
        for (Work batch : work) {
            CompoundTag task = batch.tag.copy();
            if (batch.copies > 1) task.putInt("Copies", batch.copies);
            tasks.add(task);
        }
        tag.put("Work", tasks);
        tag.putDouble("PaidAE", credit);
        if (timeExpandedRound) tag.putDouble("ExpandedRoundCost", standardRoundCost);
        tag.putInt("Duration", duration);
        tag.putInt("Parallel", roundParallel);
        tag.putInt("Kinds", roundKinds);
        if (paidTiers != 0) tag.putInt("PaidInstallerTiers", paidTiers);
        // Progress is deliberately restarted after load. Payment and material ownership persist.
        return tag;
    }

    public void load(CompoundTag tag) {
        processingStructureChecked = false;
        paidTiers = tag.getInt("PaidInstallerTiers") & FactoryMachineTiers.PAID_MASK;
        work.clear();
        displayCache = null;
        validationRequired = true;
        double expandedCost = tag.getDouble("ExpandedRoundCost");
        timeExpandedRound = Double.isFinite(expandedCost) && expandedCost >= FactoryEnergy.ROUND_COST
                && expandedCost <= MachineTime.MAX_RATE * FactoryEnergy.ROUND_COST;
        standardRoundCost = timeExpandedRound ? expandedCost : FactoryEnergy.ROUND_COST;
        for (Tag value : tag.getList("Work", Tag.TAG_COMPOUND)) {
            CompoundTag task = ((CompoundTag) value).copy();
            int copies = task.contains("Copies", Tag.TAG_INT) ? task.getInt("Copies") : 1;
            task.remove("Copies");
            if (!timeExpandedRound || task.getBoolean("Complete")) task.putBoolean("Active", false);
            append(work, task, copies);
        }
        reindex();
        double saved = tag.getDouble("PaidAE");
        credit = Double.isFinite(saved) ? Math.clamp(saved, 0, standardRoundCost) : 0;
        duration = Math.max(1, tag.getInt("Duration"));
        roundParallel = Math.max(1, tag.getInt("Parallel"));
        roundKinds = Math.max(1, tag.getInt("Kinds"));
        elapsed = 0;
    }
}
