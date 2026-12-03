package com.appliedmoremachines.laser;

import com.appliedmoremachines.production.*;
import com.appliedmoremachines.processing.MachineTime;

import com.appliedmoremachines.latex.LatexUpgrades;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/** One paid atomic round, independent fluid rate clocks, no consumed catalysts or overflow loss. */
public final class FluidLaserProcessor {
    public static final int CAPACITY = 64000, COST = 4000;
    public interface Host extends Container {
        FluidStack tankContents(int tank);
        boolean powered();
        default boolean powered(double fee) { return powered(); }
        void commit(FluidStack[] outputs);
        default void commit(FluidStack[] outputs, double fee) { commit(outputs); }
        void dirty();
    }
    private int ticks, duration;
    private final int[] elapsed = new int[3];
    private CompoundTag signature;
    private List<FluidLaserRecipes.Entry> catalog;
    private final ItemStack[] inputs = new ItemStack[FluidLaserSlots.SIZE];
    private final FluidLaserRecipes.Entry[] candidates = new FluidLaserRecipes.Entry[3];
    private final FluidStack[] results = empty();
    private final int[] amounts = new int[3], intervals = new int[3];
    private int minimumTicks;
    private boolean multiplied, any;
    private FluidStack[] planned = empty();
    private static FluidStack[] empty() { return new FluidStack[]{FluidStack.EMPTY,FluidStack.EMPTY,FluidStack.EMPTY}; }
    public int ticks() { return ticks; }
    public int duration() { return duration; }
    public boolean hasWork() { return signature != null; }
    public static int amount(int drills, int parallel) { return (10 + 5 * Math.clamp(drills,1,36)) * Math.clamp(parallel,1,7); }
    public static int interval(int amount, int limit) { return limit == Integer.MAX_VALUE ? 0 : (int)(((long)amount * 20 + limit - 1) / limit); }

    public void tick(Host host, boolean active, List<FluidLaserRecipes.Entry> recipes, HolderLookup.Provider lookup) {
        if (!active && !hasWork()) return;
        boolean boost = MultiplicationUpgrade.active(host);
        if (refresh(host, recipes, boost) && signature != null && !signature.equals(signature(host,candidates,lookup,boost))) {
            resetWork(); host.dirty();
        }
        if (!active) return;
        // Any full tank halts the whole machine, even when its catalyst group is temporarily absent.
        if (!boost) for (int lane=0; lane<3; lane++) if (host.tankContents(lane).getAmount() >= CAPACITY) return;
        for (int lane=0; lane<3; lane++) if (candidates[lane] == null) elapsed[lane] = 0;
        double fee = 0;
        for (int lane = 0; lane < 3; lane++) if (!planned[lane].isEmpty() && candidates[lane] != null)
            fee = Math.max(fee, candidates[lane].energy());
        if (!host.powered(fee)) return;
        if (!any) { if (duration != 0) { resetWork(); host.dirty(); } return; }
        if (signature == null) {
            int next = Integer.MAX_VALUE;
            for (int lane=0; lane<3; lane++) if (candidates[lane] != null)
                next = Math.min(next, Math.max(minimumTicks,intervals[lane]-elapsed[lane]));
            planned = empty(); duration = next; ticks = 0; signature = signature(host,candidates,lookup,boost);
            for (int lane=0; lane<3; lane++) if (candidates[lane] != null && intervals[lane]-elapsed[lane] <= duration)
                planned[lane] = results[lane].copyWithAmount(amounts[lane]);
            host.dirty();
        }
        // Space for every ready group's full batch is required; never reduce parallel or discard excess.
        for (int lane=0; lane<3; lane++) if (candidates[lane] != null && !boost) {
            FluidStack present = host.tankContents(lane), result = results[lane];
            if (!present.isEmpty() && !FluidStack.isSameFluidSameComponents(present,result)
                    || present.getAmount() + amounts[lane] > CAPACITY) return;
        }
        if (ticks < duration) {
            int nextTick = MachineTime.advance(ticks, duration);
            for (int lane=0; lane<3; lane++) if (candidates[lane] != null)
                elapsed[lane] = Math.min(333,elapsed[lane]+nextTick-ticks);
            ticks = nextTick;
            host.dirty();
        }
        if (ticks < duration) return;
        host.commit(Arrays.stream(planned).map(FluidStack::copy).toArray(FluidStack[]::new), fee);
        for (int lane=0; lane<3; lane++) if (!planned[lane].isEmpty()) elapsed[lane] = 0;
        resetWork(); host.dirty();
    }
    private boolean refresh(Host host, List<FluidLaserRecipes.Entry> recipes, boolean boost) {
        boolean changed = catalog != recipes || multiplied != boost;
        for (int i = 0; i < inputs.length; i++) {
            var stack = host.getItem(i);
            if (inputs[i] == null || !ItemStack.matches(inputs[i], stack)) {
                inputs[i] = stack.copy();
                changed = true;
            }
        }
        if (!changed) return false;
        catalog = recipes;
        multiplied = boost;
        Arrays.fill(candidates, null);
        any = false;
        for (var recipe : recipes) {
            int lane = recipe.lane();
            if (candidates[lane] == null && FluidLaserSlots.ready(host, lane)
                    && (recipe.lens().isEmpty() || recipe.lens().test(inputs[FluidLaserSlots.LENS + lane]))) {
                candidates[lane] = recipe;
                any = true;
            }
        }
        if (any) {
            var upgrades = LatexUpgrades.stats(host,FluidLaserSlots.UPGRADE);
            minimumTicks = upgrades.ticks(true);
            int rate = FluidLaserSlots.rateLimit(FluidLaserSlots.healingTier(inputs[FluidLaserSlots.HEAL]));
            for (int lane=0; lane<3; lane++) if (candidates[lane] != null) {
                results[lane] = candidates[lane].fluid();
                int unit = results[lane].getAmount() + 5 * inputs[FluidLaserSlots.DRILL+lane].getCount();
                amounts[lane] = Math.toIntExact((boost ? MultiplicationUpgrade.boost(unit) : unit) * upgrades.parallel());
                intervals[lane] = interval(unit * upgrades.parallel(), rate);
            }
        }
        return true;
    }
    private static CompoundTag signature(Host host,FluidLaserRecipes.Entry[] candidates,HolderLookup.Provider lookup,boolean boost) {
        CompoundTag tag = new CompoundTag(); ListTag items = new ListTag(), outputs = new ListTag();
        for (int i=0;i<FluidLaserSlots.SIZE;i++) items.add(host.getItem(i).saveOptional(lookup));
        for (int lane=0;lane<3;lane++) {
            CompoundTag entry = new CompoundTag();
            if (candidates[lane] != null) {
                entry.putString("Id",candidates[lane].id().toString());
                entry.put("Fluid",candidates[lane].fluid().save(lookup));
                if (candidates[lane].energy() != COST) entry.putDouble("Energy", candidates[lane].energy());
            }
            outputs.add(entry);
        }
        tag.put("Items",items);tag.put("Outputs",outputs);tag.putBoolean("Multiplication", boost);return tag;
    }
    private void resetWork() { ticks=0;duration=0;signature=null;planned=empty(); }
    public CompoundTag save(HolderLookup.Provider lookup) {
        CompoundTag tag=new CompoundTag();tag.putIntArray("Elapsed",elapsed);
        if (signature != null) {
            tag.put("Signature",signature.copy());tag.putInt("Ticks",ticks);tag.putInt("Duration",duration);
            ListTag list=new ListTag();for (var fluid:planned) list.add(fluid.saveOptional(lookup));tag.put("Planned",list);
        }
        return tag;
    }
    public void load(CompoundTag tag,HolderLookup.Provider lookup) {
        resetWork();catalog=null;Arrays.fill(elapsed,0);int[] times=tag.getIntArray("Elapsed");
        if (times.length==3) for(int i=0;i<3;i++) elapsed[i]=Math.clamp(times[i],0,333);
        int time=tag.getInt("Duration");ListTag fluids=tag.getList("Planned",Tag.TAG_COMPOUND);
        if (time<1||time>333||fluids.size()!=3||!tag.contains("Signature",Tag.TAG_COMPOUND)) return;
        FluidStack[] restored=empty();boolean any=false;
        for(int i=0;i<3;i++) {
            restored[i]=FluidStack.parseOptional(lookup,fluids.getCompound(i));
            if(restored[i].getAmount()>1995) return;
            any|=!restored[i].isEmpty();
        }
        if(!any)return;
        signature=tag.getCompound("Signature").copy();planned=restored;duration=time;ticks=Math.clamp(tag.getInt("Ticks"),0,time);
    }
}
