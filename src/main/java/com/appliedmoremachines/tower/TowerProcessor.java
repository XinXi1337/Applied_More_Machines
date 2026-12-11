package com.appliedmoremachines.tower;

import appeng.api.config.Actionable;
import appeng.api.crafting.*;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.*;
import com.appliedmoremachines.MultiblockDisplayBlockEntity;
import com.appliedmoremachines.FactoryPatternMenu;
import com.appliedmoremachines.factory.*;
import com.appliedmoremachines.processing.MachineTime;
import com.appliedmoremachines.structure.OutputReturnNotice;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;

public final class TowerProcessor {
    private final TowerOrders data;
    private final List<CompoundTag> jobs=new ArrayList<>();
    private final OutputReturnNotice returnNotice = new OutputReturnNotice();
    private record Published(IPatternDetails details, TowerRecipes.Match match) {}
    private Map<AEItemKey, Published> byDefinition=Map.of();
    private List<IPatternDetails> published=List.of();
    private List<TowerRecipes.Entry> catalog;
    private boolean dirty=true, announce, settling, validatedRound;
    private static final int KINDS=1;
    private int bulkKinds, elapsed, duration, active, queued;
    private long lastAccepted=Long.MIN_VALUE, firstAccepted=Long.MIN_VALUE;
    private TaskView taskView;
    public record TaskView(String recipe, int copies, List<GenericStack> outputs) {
        public static final TaskView EMPTY = new TaskView("", 0, List.of());
    }
    private double credit, fee=FactoryEnergy.ROUND_COST;

    TowerProcessor(TowerOrders data) { this.data=data; }
    boolean contains(UUID job) { return jobs.stream().anyMatch(row -> job.equals(row.getUUID("Job"))); }
    boolean hasWork() { return !jobs.isEmpty(); }
    public int progress() { return duration == 0 ? 0 : Math.clamp(elapsed*1000/duration,0,1000); }
    public int duration() { return duration; }
    public TaskView activeRecipe(HolderLookup.Provider registries) {
        if (duration <= 0 || active <= 0) return TaskView.EMPTY;
        if (taskView == null) {
            String recipe = "";
            Map<AEKey, Long> outputs = new LinkedHashMap<>();
            for (var row : jobs) if (row.getBoolean("Active") && !data.canceled(row.getUUID("Job"))) {
                if (recipe.isEmpty()) recipe = row.getString("Recipe");
                var amounts = FactoryAmounts.load(row.getList("Outputs", Tag.TAG_COMPOUND), registries);
                if (amounts != null) amounts.forEach((key, value) -> outputs.merge(key, value,
                        (a, b) -> b > Long.MAX_VALUE - a ? Long.MAX_VALUE : a + b));
            }
            taskView = recipe.isEmpty() ? TaskView.EMPTY : new TaskView(recipe, active,
                    outputs.entrySet().stream().limit(TowerTaskDisplay.OUTPUT_LIMIT)
                            .map(entry -> new GenericStack(entry.getKey(), entry.getValue())).toList());
        }
        return taskView;
    }

    public void invalidate() { dirty=true; }

    public static ICraftingProvider provider(MultiblockDisplayBlockEntity owner) {
        return new ProcessingCraftingProvider() {
            private TowerProcessor engine() { return owner.towerProcessor(); }
            @Override public List<IPatternDetails> getAvailablePatterns() {
                if (owner.role() != MultiblockDisplayBlockEntity.Role.IMMERSIVE_TOWER_CONTROLLER) return owner.mystic().getAvailablePatterns();
                var tower=engine();
                return tower == null || !owner.formed() ? List.of() : tower.published;
            }
            @Override public boolean isBusy() {
                return owner.role() != MultiblockDisplayBlockEntity.Role.IMMERSIVE_TOWER_CONTROLLER ? owner.mystic().isBusy() : freeCapacity() <= 0;
            }
            @Override public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputs) {
                if (owner.role() != MultiblockDisplayBlockEntity.Role.IMMERSIVE_TOWER_CONTROLLER) return owner.mystic().pushPattern(pattern,inputs);
                var link=FactoryJobContext.current();
                if (link == null || link.isCanceled()) return false;
                try { return acceptBatch(pattern,FactoryAmounts.of(inputs),1,link.getCraftingID()); }
                catch (RuntimeException ex) { return false; }
            }
            @Override public long batchCapacity(IPatternDetails pattern) {
                var tower=engine();
                if (tower==null || !owner.formed() || !owner.getMainNode().isActive() || tower.settling) return 0;
                var match=tower.find(pattern);
                return match == null ? 0 : tower.capacity(owner,match);
            }
            @Override public int freeCapacity() {
                var tower=engine();
                return tower==null || !owner.formed() || !owner.getMainNode().isActive() || tower.settling ? 0
                        : Math.max(0,FactoryRoundPlanner.totalQueue(tower.parallel(owner),KINDS,tower.bulkKinds)-tower.queued);
            }
            @Override public boolean acceptBatch(IPatternDetails pattern, Map<AEKey, Long> inputs,long copies,UUID job) {
                var tower=engine();
                if (tower==null || job==null || tower.data.canceled(job) || copies<=0 || copies>batchCapacity(pattern)) return false;
                return tower.accept(owner,pattern,inputs,(int)copies,job);
            }
        };
    }

    private TowerRecipes.Match find(IPatternDetails details) {
        if (details==null) return null;
        var entry=byDefinition.get(details.getDefinition());
        return entry==null ? null : entry.match();
    }
    private static int multiplier(TowerRecipes.Match match) {
        return match.inputs().keySet().stream().allMatch(AEFluidKey.class::isInstance)
                && match.outputs().keySet().stream().allMatch(AEFluidKey.class::isInstance) ? FactoryRecipes.BULK_MULTIPLIER : 1;
    }
    private int parallel(MultiblockDisplayBlockEntity owner) {
        return FactoryRoundPlanner.acceleratedParallel(owner.towerParallel(),MachineTime.requestedRate(owner),owner.towerDuration());
    }
    private int capacity(MultiblockDisplayBlockEntity owner,TowerRecipes.Match match) {
        String id=match.entry().id().toString();
        int count=jobs.stream().filter(row->!row.getBoolean("Complete") && id.equals(row.getString("Recipe")))
                .mapToInt(row->row.getInt("Copies")).sum();
        return Math.max(0,Math.min(FactoryRoundPlanner.totalQueue(parallel(owner),KINDS,bulkKinds)-queued,
                FactoryRoundPlanner.recipeQueue(parallel(owner),KINDS,multiplier(match))-count));
    }
    private boolean accept(MultiblockDisplayBlockEntity owner, IPatternDetails details,Map<AEKey,Long> inputs,int copies,UUID job) {
        if (!(owner.getLevel() instanceof ServerLevel level)) return false;
        var match=find(details);
        try {
            if (match==null || !inputs.equals(FactoryAmounts.multiply(match.inputs(),copies))) return false;
            var registries=level.registryAccess();
            var next=new CompoundTag();
            next.putUUID("Job",job);
            next.putString("Recipe",match.entry().id().toString());
            next.put("Pattern",details.getDefinition().toTagGeneric(registries));
            next.put("Inputs",FactoryAmounts.save(inputs,registries));
            next.put("Outputs",FactoryAmounts.save(FactoryAmounts.multiply(match.outputs(),copies),registries));
            next.putInt("Copies",copies);
            append(next);
            queued+=copies;
            if (firstAccepted==Long.MIN_VALUE) firstAccepted=level.getGameTime();
            lastAccepted=level.getGameTime();
            data.setDirty();
            return true;
        } catch (ArithmeticException | IllegalArgumentException ex) { return false; }
    }
    private void append(CompoundTag next) {
        jobs.add(next);
    }

    private void publish(MultiblockDisplayBlockEntity owner,ServerLevel level) {
        var current=owner.formed() ? TowerRecipes.entries(level) : List.<TowerRecipes.Entry>of();
        if (!dirty && catalog==current) return;
        dirty=false;
        catalog=current;
        var entries=new LinkedHashMap<AEItemKey, Published>();
        var unique=new HashMap<String,Integer>();
        var illegal = new HashSet<AEItemKey>();
        for (var assembly : owner.immersiveTowerAssemblies()) {
            var inventory = assembly.getTerminalPatternInventory();
            long marked = 0;
            for (int slot = 0; slot < FactoryPatternMenu.PATTERN_SLOT_COUNT; slot++) {
                var item = inventory.getStackInSlot(slot);
                if (item.isEmpty()) continue;
                var key = AEItemKey.of(item);
                if (entries.containsKey(key)) continue;
                if (!illegal.contains(key)) {
                    var previous = byDefinition.get(key);
                    var details = decode(key, level);
                    var match = TowerRecipes.match(current, details);
                    if (match != null) {
                        entries.put(key, new Published(previous == null ? details : previous.details(), match));
                        unique.merge(match.entry().id().toString(), multiplier(match), Math::max);
                        continue;
                    }
                    illegal.add(key);
                }
                marked |= 1L << slot;
            }
            assembly.setMysticIllegalSlots(marked);
        }
        var list=entries.values().stream().map(Published::details).toList();
        if (!published.equals(list)) announce=true;
        published=list;
        byDefinition=entries;
        bulkKinds=unique.values().stream().anyMatch(multiplier->multiplier>1) ? 1 : 0;
    }
    private static IPatternDetails decode(AEItemKey key,ServerLevel level) {
        try { return PatternDetailsHelper.decodePattern(key,level); }
        catch (RuntimeException ex) { return null; }
    }

    public void tick(MultiblockDisplayBlockEntity owner,ServerLevel level) {
        try {
            processTick(owner, level);
        } finally {
            returnNotice.observe(level, owner.getMainNode(), blocked -> {
                for (var row : jobs) if (row.getBoolean("Complete"))
                    OutputReturnNotice.collect(blocked, row.getList("Outputs", Tag.TAG_COMPOUND));
            });
        }
    }

    private void processTick(MultiblockDisplayBlockEntity owner,ServerLevel level) {
        publish(owner,level);
        if (announce && owner.getMainNode().isReady()) {
            announce=false;
            ICraftingProvider.requestUpdate(owner.getMainNode());
        }
        var grid=owner.immersiveTowerGrid();
        if (grid==null) { validatedRound=false; return; }
        var source=IActionSource.ofMachine(owner);
        var registries=level.registryAccess();
        flush(grid,source,registries);
        if (!owner.formed() || queued==0) { validatedRound=false; return; }
        if (jobs.stream().anyMatch(row->row.getBoolean("Complete"))) return;
        if (duration==0) {
            long now=level.getGameTime();
            int room=FactoryRoundPlanner.maximumRoundSize(parallel(owner),KINDS,bulkKinds);
            if (queued<room && firstAccepted!=Long.MIN_VALUE && now-firstAccepted<8 && now-lastAccepted<4) return;
            if (!validatedRound && !owner.confirmImmersiveTowerWork()) return;
            var planned=plan(owner,level);
            if (planned==0) return;
            duration=owner.towerDuration();
            active=planned;
            taskView=null;
            firstAccepted=lastAccepted=Long.MIN_VALUE;
            validatedRound=true;
            data.setDirty();
        } else if (!validatedRound) {
            if (!owner.confirmImmersiveTowerWork()) return;
            validatedRound=true;
        }
        if (jobs.stream().noneMatch(row -> row.getBoolean("Active"))
                || jobs.stream().anyMatch(row -> row.getBoolean("Active") && valid(row,level)==null)) return;
        credit=FactoryEnergy.pay(FactoryEnergy.source(grid,source),credit,fee);
        data.setDirty();
        if (credit+0.000001<fee) return;
        elapsed=MachineTime.advance(owner.getBlockPos(),elapsed,duration);
        if (elapsed<duration) return;
        for (var row:jobs) if (row.getBoolean("Active")) {
            row.remove("Active");
            row.remove("Inputs");
            row.putBoolean("Complete",true);
        }
        MachineTime.completed(active);
        recalculate();
        resetRound();
        flush(grid,source,registries);
    }

    private int plan(MultiblockDisplayBlockEntity owner,ServerLevel level) {
        var matches=new ArrayList<TowerRecipes.Match>();
        var recipes=new ArrayList<String>();
        var copies=new ArrayList<Integer>();
        var multipliers=new HashMap<String,Integer>();
        for (var row:jobs) {
            var match=row.getBoolean("Complete") || data.canceled(row.getUUID("Job")) ? null : valid(row,level);
            matches.add(match);
            recipes.add(match==null ? null : match.entry().id().toString());
            if (match!=null) multipliers.put(match.entry().id().toString(),multiplier(match));
            copies.add(row.getInt("Copies"));
        }
        int base=owner.towerParallel(), speed=owner.towerDuration();
        int effective=MachineTime.parallel(owner.getBlockPos(),base,speed);
        var selected=FactoryRoundPlanner.select(recipes,copies,effective,KINDS,multipliers);
        var registries=level.registryAccess();
        int total=0;
        var next=new ArrayList<CompoundTag>();
        for (int i=0;i<jobs.size();i++) {
            var row=jobs.get(i);
            int count=selected.getOrDefault(i,0);
            if (count==0) { next.add(row); continue; }
            var match=matches.get(i);
            int left=row.getInt("Copies")-count;
            if (left>0) {
                var waiting=row.copy();
                setAmounts(waiting,match,left,registries);
                next.add(waiting);
            }
            setAmounts(row,match,count,registries);
            row.putBoolean("Active",true);
            next.add(row);
            total+=count;
        }
        jobs.clear(); jobs.addAll(next);
        int ordinary=FactoryRoundPlanner.select(recipes,copies,base,KINDS,multipliers).values().stream().mapToInt(Integer::intValue).sum();
        fee=FactoryEnergy.ROUND_COST*Math.max(1,(double)total/Math.max(1,ordinary));
        return total;
    }
    private static void setAmounts(CompoundTag row,TowerRecipes.Match match,int count,HolderLookup.Provider registries) {
        row.putInt("Copies",count);
        row.put("Inputs", FactoryAmounts.save(FactoryAmounts.multiply(match.inputs(),count),registries));
        row.put("Outputs", FactoryAmounts.save(FactoryAmounts.multiply(match.outputs(),count),registries));
    }
    private TowerRecipes.Match valid(CompoundTag row,ServerLevel level) {
        try { return validated(row,level); }
        catch (RuntimeException ex) { return null; }
    }
    private TowerRecipes.Match validated(CompoundTag row,ServerLevel level) {
        var key=AEKey.fromTagGeneric(level.registryAccess(),row.getCompound("Pattern"));
        if (!(key instanceof AEItemKey item)) return null;
        var current=byDefinition.get(item);
        if (current==null) return null;
        var match=current.match();
        var count=row.getInt("Copies");
        if (count<=0 || !FactoryAmounts.multiply(match.inputs(),count).equals(
                FactoryAmounts.load(row.getList("Inputs",Tag.TAG_COMPOUND),level.registryAccess()))) return null;
        return FactoryAmounts.multiply(match.outputs(),count).equals(
                FactoryAmounts.load(row.getList("Outputs",Tag.TAG_COMPOUND),level.registryAccess())) ? match : null;
    }

    private void flush(IGrid grid,IActionSource source,HolderLookup.Provider registries) {
        var storage=grid.getStorageService().getInventory();
        boolean changed=false, interrupted=false;
        settling=true;
        try {
            for (var it=jobs.iterator();it.hasNext();) {
                var row=it.next();
                boolean complete=row.getBoolean("Complete");
                if (!complete && !data.canceled(row.getUUID("Job"))) continue;
                String field=complete ? "Outputs" : "Inputs";
                var amounts=FactoryAmounts.load(row.getList(field,Tag.TAG_COMPOUND),registries);
                if (amounts==null) continue;
                if (row.getBoolean("Active")) { row.remove("Active"); interrupted=true; changed=true; }
                for (var iterator=amounts.entrySet().iterator();iterator.hasNext();) {
                    var part=iterator.next();
                    long accepted=Math.clamp(storage.insert(part.getKey(),part.getValue(),Actionable.MODULATE,source),0,part.getValue());
                    if (accepted==0) continue;
                    changed=true;
                    if (accepted==part.getValue().longValue()) iterator.remove();
                    else part.setValue(part.getValue()-accepted);
                    row.put(field,FactoryAmounts.save(amounts,registries));
                }
                if (amounts.isEmpty()) { it.remove(); changed=true; }
            }
        } finally {
            settling=false;
            if (interrupted) {
                taskView=null;
                active=jobs.stream().filter(row->row.getBoolean("Active")).mapToInt(row->row.getInt("Copies")).sum();
                if (active==0) resetRound();
            }
            if (changed) { recalculate(); data.setDirty(); data.prune(); }
        }
    }
    private void recalculate() { queued=jobs.stream().filter(row->!row.getBoolean("Complete")).mapToInt(row->row.getInt("Copies")).sum(); }
    private void resetRound() { elapsed=duration=active=0; credit=0; fee=FactoryEnergy.ROUND_COST; taskView=null; data.setDirty(); }
    CompoundTag save() {
        var tag=new CompoundTag();
        var entries=new ListTag(); jobs.forEach(row->entries.add(row.copy()));
        tag.put("Jobs",entries);
        tag.putInt("Duration",duration); tag.putInt("Elapsed",elapsed);
        tag.putDouble("Credit",credit); tag.putDouble("Fee",fee);
        return tag;
    }
    void load(CompoundTag tag) {
        taskView=null;
        jobs.clear();
        for (var row:tag.getList("Jobs",Tag.TAG_COMPOUND)) if (row instanceof CompoundTag job && job.hasUUID("Job") && job.getInt("Copies")>0)
            jobs.add(job.copy());
        recalculate();
        active=jobs.stream().filter(row->row.getBoolean("Active")).mapToInt(row->row.getInt("Copies")).sum();
        duration=active==0 ? 0 : Math.clamp(tag.getInt("Duration"),1,160);
        elapsed=Math.clamp(tag.getInt("Elapsed"),0,duration);
        fee=Math.max(FactoryEnergy.ROUND_COST,tag.getDouble("Fee"));
        credit=Math.clamp(tag.getDouble("Credit"),0,fee);
    }
}
