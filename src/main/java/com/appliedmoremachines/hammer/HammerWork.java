package com.appliedmoremachines.hammer;

import appeng.api.stacks.AEItemKey;
import com.appliedmoremachines.processing.MachineTime;
import com.appliedmoremachines.sieve.SieveWork;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;

public final class HammerWork {
    private ItemStack input = ItemStack.EMPTY, tool = ItemStack.EMPTY;
    private ResourceLocation recipe;
    private HammerRecipes.Entry entry;
    private HammerRecipes.Catalog catalogSeen;
    private int copies, duration, progress, realTicks;
    private double fee;

    public int progress() { return SieveWork.visibleProgress(progress, duration, realTicks); }
    public int duration() { return duration; }
    private record Clock(ResourceLocation recipe, AEItemKey material, AEItemKey tool) {}

    public boolean tick(SieveWork.Host host, int slots, HammerRecipes.Catalog catalog, ItemStack equipped, int ticks,
            double roundFee, Supplier<LootContext> context) {
        var stats = HammerRecipes.tool(equipped);
        if (stats == null) { reset(host); return false; }
        if (copies > 0 && (!ItemStack.isSameItemSameComponents(tool, equipped) || available(host, slots, input) < copies)) reset(host);
        if (copies > 0 && catalogSeen != catalog) {
            var current = catalog.find(input, stats);
            if (current == null || !recipe.equals(current.id()) || entry != null && !entry.equals(current)) reset(host);
            else { entry = current; catalogSeen = catalog; }
        }
        if (copies == 0) {
            if (!host.powered(roundFee)) return false;
            int roundTicks = Math.max(SieveWork.MIN_TICKS, ticks);
            for (int i = 0; i < slots; i++) {
                var stack = host.input(i);
                var match = catalog.find(stack, stats);
                if (match == null) continue;
                int base = stats.parallel();
                var clock = new Clock(match.id(), AEItemKey.of(stack), AEItemKey.of(equipped));
                int count = Math.min(available(host, slots, stack), MachineTime.parallel(clock, base, roundTicks));
                while (count > base && !host.powered(roundFee * count / base)) count--;
                input = stack.copyWithCount(1);
                tool = equipped.copyWithCount(1);
                recipe = match.id();
                entry = match;
                catalogSeen = catalog;
                copies = count;
                duration = roundTicks;
                fee = roundFee * Math.max(1D, (double) count / base);
                break;
            }
        }
        if (copies == 0 || !host.powered(fee)) return false;
        progress = MachineTime.advance(new Clock(recipe, AEItemKey.of(input), AEItemKey.of(tool)), progress, duration);
        if (realTicks < SieveWork.MIN_TICKS) realTicks++;
        if (progress < duration || realTicks < SieveWork.MIN_TICKS) { host.dirty(); return false; }
        long total = 0;
        if (entry.amount() instanceof ConstantValue constant) total = (long) Math.max(0, constant.getInt(null)) * copies;
        else {
            var loot = context.get();
            for (int i = 0; i < copies; i++) total += Math.max(0, entry.amount().getInt(loot));
        }
        host.complete(input, copies, fee, total == 0 ? Map.of() : Map.of(AEItemKey.of(entry.output()), total));
        MachineTime.completed(copies);
        reset(host);
        return true;
    }
    private static int available(SieveWork.Host host, int slots, ItemStack input) {
        int count = 0;
        for (int i = 0; i < slots; i++) if (ItemStack.isSameItemSameComponents(input, host.input(i))) count += host.input(i).getCount();
        return count;
    }
    private void reset(SieveWork.Host host) {
        if (copies == 0) return;
        input = tool = ItemStack.EMPTY;
        recipe = null;
        entry = null;
        catalogSeen = null;
        copies = duration = progress = realTicks = 0;
        fee = 0;
        host.dirty();
    }
    public CompoundTag save(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        if (copies == 0) return tag;
        tag.put("Input", input.save(lookup)); tag.put("Tool", tool.save(lookup)); tag.putString("Recipe", recipe.toString());
        tag.putInt("Copies", copies); tag.putInt("Ticks", duration); tag.putInt("Progress", progress); tag.putDouble("Fee", fee);
        tag.putInt("RealTicks", realTicks);
        return tag;
    }
    public void load(CompoundTag tag, HolderLookup.Provider lookup) {
        input = ItemStack.parseOptional(lookup, tag.getCompound("Input"));
        tool = ItemStack.parseOptional(lookup, tag.getCompound("Tool"));
        recipe = ResourceLocation.tryParse(tag.getString("Recipe"));
        copies = tag.getInt("Copies"); duration = tag.getInt("Ticks"); fee = tag.getDouble("Fee");
        entry = null;
        catalogSeen = null;
        if (input.isEmpty() || HammerRecipes.tool(tool) == null || recipe == null || copies <= 0 || copies > 576
                || duration < 1 || duration > SieveWork.BASE_TICKS || !Double.isFinite(fee) || fee <= 0) {
            copies = duration = progress = realTicks = 0;
            return;
        }
        duration = Math.max(SieveWork.MIN_TICKS, duration);
        progress = Math.clamp(tag.getInt("Progress"), 0, duration);
        realTicks = Math.clamp(tag.getInt("RealTicks"), 0, SieveWork.MIN_TICKS);
    }
}