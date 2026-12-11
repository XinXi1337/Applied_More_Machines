package com.appliedmoremachines.occultism;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import com.appliedmoremachines.MultiblockDisplayBlockEntity;
import com.appliedmoremachines.factory.FactoryAmounts;
import com.appliedmoremachines.factory.FactoryEnergy;
import com.appliedmoremachines.factory.FactoryJobContext;
import com.appliedmoremachines.structure.OutputReturnNotice;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;

/** The left controller owns accepted CPU inputs until they are refunded or converted. */
public final class MysticProcessor implements ICraftingProvider {
    private final MultiblockDisplayBlockEntity owner;
    private final List<CompoundTag> work = new ArrayList<>();
    private final OutputReturnNotice returnNotice = new OutputReturnNotice();
    private Map<AEItemKey, Selection> published = Map.of();
    private List<IPatternDetails> publishedPatterns = List.of();
    private long inspectedAt = Long.MIN_VALUE;
    private boolean announce;
    private List<ItemStack> missing = List.of();
    private ResourceLocation visual;
    private long visualStart, visualEnd;
    private int progress, duration;

    private record Selection(IPatternDetails pattern, OccultismRecipes.Match match, PentacleRequirements.Check check) {}
    public MysticProcessor(MultiblockDisplayBlockEntity owner) { this.owner = owner; }

    public List<ItemStack> missing() { return missing; }
    public ResourceLocation visual() { return visual; }
    public long visualStart() { return visualStart; }
    public long visualEnd() { return visualEnd; }
    public int progress() { return duration == 0 ? 0 : Math.min(1000, progress * 1000 / duration); }
    public int activeDuration() { return duration; }
    public boolean hasWork() { return !work.isEmpty(); }
    public void invalidate() { inspectedAt = Long.MIN_VALUE; }

    @Override public List<IPatternDetails> getAvailablePatterns() { return owner.formed() ? publishedPatterns : List.of(); }
    @Override public boolean isBusy() { return !owner.formed() || work.size() >= Math.max(2, owner.mysticParallel() * 2); }

    @Override public boolean pushPattern(IPatternDetails details, KeyCounter[] input) {
        var link = FactoryJobContext.current();
        if (link == null || link.isCanceled() || !(owner.getLevel() instanceof ServerLevel level) || isBusy()) return false;
        var offered = published.get(details.getDefinition());
        if (offered == null || !owner.getMainNode().isActive()) return false;
        try {
            var match = OccultismRecipes.match(OccultismRecipes.catalog(level), offered.pattern());
            if (match == null || !FactoryAmounts.of(input).equals(match.inputs())
                    || !FactoryAmounts.of(details.getOutputs()).equals(match.outputs())) return false;
            var check = PentacleRequirements.select(match.recipe(), owner.mysticSupplies());
            if (!check.ready()) return false;
            var orders = MysticOrders.get(level.getServer());
            if (orders.canceled(link.getCraftingID())) return false;
            var registries = level.registryAccess();
            var tag = new CompoundTag();
            tag.putUUID("Job", link.getCraftingID());
            tag.putString("Recipe", match.recipe().id().toString());
            tag.putLong("Cost", match.recipe().energy());
            tag.put("Inputs", FactoryAmounts.save(match.inputs(), registries));
            var result = new LinkedHashMap<>(match.outputs());
            match.returns().forEach((key, amount) -> result.merge(key, amount, Long::sum));
            tag.put("Outputs", FactoryAmounts.save(result, registries));
            work.add(tag);
            orders.accept(link.getCraftingID());
            owner.setChanged();
            return true;
        } catch (RuntimeException ex) { return false; }
    }

    public void inspect(ServerLevel level, long now) {
        if (inspectedAt != Long.MIN_VALUE && now >= inspectedAt && now - inspectedAt < 10) return;
        inspectedAt = now;
        var next = new LinkedHashMap<AEItemKey, Selection>();
        var previous = published;
        var shortage = new LinkedHashMap<net.minecraft.world.item.Item, Integer>();
        var catalog = OccultismRecipes.catalog(level);
        var examined = new LinkedHashMap<AEItemKey, Selection>();
        var checks = new LinkedHashMap<ResourceLocation, PentacleRequirements.Check>();
        for (var assembly : owner.mysticAssemblies()) {
            long illegal = 0;
            if (owner.formed()) for (int i = 0; i < 36; i++) {
                var item = assembly.getTerminalPatternInventory().getStackInSlot(i);
                if (item.isEmpty()) continue;
                var key = AEItemKey.of(item);
                try {
                    Selection selection;
                    if (examined.containsKey(key)) selection = examined.get(key);
                    else {
                        var pattern = previous.containsKey(key) ? previous.get(key).pattern() : PatternDetailsHelper.decodePattern(key, level);
                        var match = pattern == null ? null : OccultismRecipes.match(catalog, pattern);
                        selection = match == null ? null : new Selection(pattern, match, checks.computeIfAbsent(match.recipe().id(),
                                id -> PentacleRequirements.select(match.recipe(), owner.mysticSupplies())));
                        examined.put(key, selection);
                    }
                    if (selection == null || !selection.check().ready()) illegal |= 1L << i;
                    if (selection == null) continue;
                    if (selection.check().ready()) next.putIfAbsent(key, selection);
                    mergeMax(shortage, selection.check().missing());
                } catch (RuntimeException ex) { illegal |= 1L << i; }
            }
            assembly.setMysticIllegalSlots(illegal);
        }
        published = next;
        if (!previous.keySet().equals(next.keySet())) {
            publishedPatterns = next.values().stream().map(Selection::pattern).toList();
            announce = true;
        }
        var b = stacks(shortage);
        if (!ItemStack.listMatches(missing, b)) {
            missing = b;
            owner.syncMysticDisplay();
        }
    }

    private static void mergeMax(Map<net.minecraft.world.item.Item, Integer> out, List<ItemStack> stacks) {
        stacks.forEach(stack -> out.merge(stack.getItem(), stack.getCount(), Math::max));
    }

    private static List<ItemStack> stacks(Map<net.minecraft.world.item.Item, Integer> amounts) {
        return amounts.entrySet().stream().map(entry -> new ItemStack(entry.getKey(), entry.getValue())).toList();
    }

    public void tick(ServerLevel level) {
        // Jobs finished this tick first attempt delivery on the next tick.
        List<CompoundTag> finished = work.stream().filter(MysticProcessor::completedRecipe).toList();
        try {
            processTick(level);
        } finally {
            returnNotice.observe(level, owner.getMainNode(), blocked -> {
                for (var row : finished) OutputReturnNotice.collect(blocked, row.getList("Outputs", Tag.TAG_COMPOUND));
            });
        }
    }

    private static boolean completedRecipe(CompoundTag job) {
        int duration = job.getInt("Duration");
        return job.getBoolean("Done") && duration > 0 && job.getInt("Progress") >= duration;
    }

    private void processTick(ServerLevel level) {
        long now = level.getGameTime();
        inspect(level, now);
        if (announce) {
            announce = false;
            ICraftingProvider.requestUpdate(owner.getMainNode());
        }
        var grid = owner.getMainNode().isActive() ? owner.getMainNode().getGrid() : null;
        if (visualEnd != 0 && now >= visualEnd + 20) stopVisual();
        if (work.isEmpty()) { duration = 0; progress = 0; finishVisual(now); return; }
        var regs = level.registryAccess();
        var orders = MysticOrders.get(level.getServer());
        boolean dirty = false;
        var action = IActionSource.ofMachine(owner);
        for (var job : List.copyOf(work)) {
            if (!job.getBoolean("Done") && orders.canceled(job.getUUID("Job"))) {
                job.put("Outputs", job.getList("Inputs", Tag.TAG_COMPOUND).copy());
                job.remove("Inputs");
                job.putBoolean("Done", true);
                dirty = true;
            }
            if (grid == null || !job.getBoolean("Done")) continue;
            var outputs = FactoryAmounts.load(job.getList("Outputs", Tag.TAG_COMPOUND), regs);
            if (outputs == null) continue;
            var inventory = grid.getStorageService().getInventory();
            for (var entry : outputs.entrySet()) {
                long inserted = Math.clamp(inventory.insert(entry.getKey(), entry.getValue(), Actionable.MODULATE, action), 0, entry.getValue());
                if (inserted > 0) { entry.setValue(entry.getValue() - inserted); dirty = true; }
            }
            outputs.values().removeIf(value -> value == 0);
            if (outputs.isEmpty()) {
                job.remove("Outputs");
                work.remove(job); orders.finish(job.getUUID("Job")); dirty = true;
            } else if (dirty) job.put("Outputs", FactoryAmounts.save(outputs, regs));
        }
        if (dirty) owner.setChanged();
        if (!owner.formed()) { stopVisual(); return; }
        if (grid == null) return;
        var catalog = OccultismRecipes.catalog(level);
        var running = new ArrayList<CompoundTag>();
        var cache = new LinkedHashMap<String, OccultismRecipes.Entry>();
        String activeRecipe = null;
        boolean continuing = false;
        for (var job : work) {
            if (job.getBoolean("Done") || job.getInt("Duration") == 0) continue;
            activeRecipe = job.getString("Recipe"); continuing = true; break;
        }
        OccultismRecipes.Entry chosen = null;
        PentacleRequirements.Check supplies = null;
        for (var job : work) {
            if (job.getBoolean("Done")) continue;
            var id = job.getString("Recipe");
            if (activeRecipe != null && !activeRecipe.equals(id)) continue;
            var recipe = cache.computeIfAbsent(id, catalog::byId);
            if (recipe == null) continue;
            if (chosen == null) {
                var check = PentacleRequirements.select(recipe, owner.mysticSupplies());
                if (!check.ready()) continue;
                chosen = recipe; supplies = check; activeRecipe = id;
            }
            if (job.getInt("Duration") > 0 || !continuing && running.size() < owner.mysticParallel()) running.add(job);
        }
        if (running.isEmpty() || chosen == null) {
            if (!continuing) { duration = 0; progress = 0; finishVisual(now); }
            return;
        }
        if (!continuing && !owner.confirmMysticWork()) { finishVisual(now); return; }
        if (!java.util.Objects.equals(visual, supplies.selected()) || visualEnd != 0) {
            visual = supplies.selected(); visualStart = now; visualEnd = 0; owner.syncMysticDisplay();
        }
        var energy = FactoryEnergy.source(grid, action);
        boolean unfinished = false;
        for (var job : running) {
            if (job.getInt("Duration") == 0) {
                job.putInt("Duration", chosen.fire() ? 1 : owner.mysticDuration());
                if (job.getLong("Cost") <= 0) job.putLong("Cost", chosen.energy());
            }
            duration = job.getInt("Duration");
            progress = job.getInt("Progress");
            double target = (double)job.getLong("Cost") * (progress + 1) / duration;
            double paid = FactoryEnergy.payNative(energy, job.getDouble("Paid"), target);
            if (paid != job.getDouble("Paid")) { job.putDouble("Paid", paid); dirty = true; }
            if (paid + .000001 >= target) { job.putInt("Progress", ++progress); dirty = true; }
            if (progress >= duration) {
                job.putBoolean("Done", true);
                job.remove("Inputs");
            } else unfinished = true;
        }
        if (dirty) owner.setChanged();
        if (!unfinished) finishVisual(now);
    }

    private void finishVisual(long now) {
        if (visual != null && visualEnd == 0) { visualEnd = now; owner.syncMysticDisplay(); }
    }

    public void stopVisual() {
        if (visual == null) return;
        visual = null; visualEnd = 0; owner.syncMysticDisplay();
    }

    public ListTag save() {
        var tag = new ListTag(); work.forEach(job -> tag.add(job.copy())); return tag;
    }

    public void load(ListTag tag) {
        work.clear();
        for (var value : tag) if (value instanceof CompoundTag job && job.hasUUID("Job")) work.add(job.copy());
    }

    public void drainOnBreak(ServerLevel level) {
        var pos = owner.getBlockPos();
        var orders = MysticOrders.get(level.getServer());
        for (var job : work) {
            var contents = FactoryAmounts.load(job.getList(job.getBoolean("Done") ? "Outputs" : "Inputs", Tag.TAG_COMPOUND), level.registryAccess());
            if (contents == null) continue;
            contents.forEach((key, count) -> {
                if (!(key instanceof AEItemKey item)) return;
                for (long left = count; left > 0;) {
                    int drop = (int)Math.min(left, item.getReadOnlyStack().getMaxStackSize());
                    Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), item.toStack(drop));
                    left -= drop;
                }
            });
            orders.finish(job.getUUID("Job"));
        }
        work.clear();
    }
}
