package com.appliedmoremachines.sieve;

import appeng.api.stacks.AEItemKey;
import com.appliedmoremachines.processing.MachineTime;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.storage.loot.LootContext;

public final class SieveWork {
    public static final int BASE_TICKS = 160, MIN_TICKS = 20, BASE_PARALLEL = 64;
    private static final int MAX_PARALLEL = 576;
    public static int duration(int speed, int overclock, int efficiency) {
        return (int) Math.max(MIN_TICKS, BASE_TICKS - 10L * speed - 20L * overclock - 16L * efficiency);
    }
    public static int parallel(int speed, int overclock, int meshBonus) {
        return BASE_PARALLEL + 32 * speed + 64 * overclock + meshBonus;
    }
    public static int visibleProgress(int progress, int duration, int realTicks) {
        return Math.min(progress, duration * realTicks / MIN_TICKS);
    }
    static double fee(double unit, int copies, int base) { return unit * Math.max(1.0, (double) copies / base); }
    public static Map<AEItemKey, Long> roll(List<SieveRecipes.Drop> drops, int copies, int fortune,
            LootContext context, RandomSource random) {
        return roll(drops, copies, fortune, context, random, false);
    }
    static Map<AEItemKey, Long> roll(List<SieveRecipes.Drop> drops, int copies, int fortune,
            LootContext context, RandomSource random, boolean limitMoss) {
        var results = new LinkedHashMap<AEItemKey, Long>();
        // Ex Deorum's moss option applies after each native-sized emitted stack.
        for (int i = 0; i < copies; i++) for (var drop : drops) {
            long count = drop.roll(context, random, fortune);
            if (count <= 0) continue;
            var key = AEItemKey.of(drop.result());
            if (!limitMoss) results.merge(key, count, Long::sum);
            else while (count > 0) {
                int emitted = (int) Math.min(count, drop.result().getMaxStackSize());
                results.merge(key, (long) emitted, Long::sum);
                count -= emitted;
                if (random.nextInt(5) != 0) break;
            }
        }
        return results;
    }

    public interface Host {
        ItemStack input(int slot);
        boolean powered(double fee);
        void complete(ItemStack input, int copies, double fee, Map<AEItemKey, Long> output);
        void dirty();
    }
    private ItemStack input = ItemStack.EMPTY, mesh = ItemStack.EMPTY;
    private int copies, base, duration, progress, realTicks;
    private List<SieveRecipes.Drop> drops;
    private SieveRecipes.Catalog lastCatalog;
    private boolean reloadCheck;
    private double paidAtCompletion;
    private List<String> recipeIds = List.of();
    private record RecipeClock(AEItemKey input, AEItemKey mesh) {}

    public int progress() { return visibleProgress(progress, duration, realTicks); }
    public int duration() { return duration; }

    public boolean tick(Host host, int slots, SieveRecipes.Catalog catalog, ItemStack equipped, int ordinaryParallel,
            int ticks, int fortune, double roundFee, java.util.function.Supplier<LootContext> context, RandomSource random) {
        if (equipped.isEmpty()) { reset(host); return false; }
        if (copies > 0 && (!ItemStack.isSameItemSameComponents(mesh, equipped) || available(host, slots, input) < copies)) reset(host);
        if (copies > 0 && lastCatalog != catalog) {
            var current = catalog.drops(input, equipped);
            if (drops == null && reloadCheck && current.stream().map(d -> d.id().toString()).toList().equals(recipeIds)) {
                drops = current;
                reloadCheck = false;
            }
            if (current.isEmpty() || !current.equals(drops)) reset(host);
            else lastCatalog = catalog;
        }
        if (copies == 0) {
            if (!host.powered(roundFee)) return false;
            int roundTicks = Math.max(MIN_TICKS, ticks);
            var tested = new HashSet<AEItemKey>();
            for (int slot = 0; slot < slots; slot++) {
                var stack = host.input(slot);
                if (stack.isEmpty() || !tested.add(AEItemKey.of(stack))) continue;
                var candidates = catalog.drops(stack, equipped);
                if (candidates.isEmpty()) continue;
                var key = new RecipeClock(AEItemKey.of(stack), AEItemKey.of(equipped));
                int count = Math.min(available(host, slots, stack), MachineTime.parallel(key, ordinaryParallel, roundTicks));
                while (count > ordinaryParallel && !host.powered(fee(roundFee, count, ordinaryParallel))) count--;
                if (count <= 0) continue;
                input = stack.copyWithCount(1);
                mesh = equipped.copyWithCount(1);
                copies = count;
                base = ordinaryParallel;
                duration = roundTicks;
                paidAtCompletion = fee(roundFee, count, base);
                drops = candidates;
                lastCatalog = catalog;
                recipeIds = candidates.stream().map(d -> d.id().toString()).toList();
                host.dirty();
                break;
            }
        }
        if (copies == 0 || !host.powered(paidAtCompletion)) return false;
        var key = new RecipeClock(AEItemKey.of(input), AEItemKey.of(mesh));
        progress = MachineTime.advance(key, progress, duration);
        if (realTicks < MIN_TICKS) realTicks++;
        if (progress < duration || realTicks < MIN_TICKS) { host.dirty(); return false; }
        var output = roll(drops, copies, fortune, context.get(), random, SieveRecipes.limitMoss(input));
        host.complete(input, copies, paidAtCompletion, output);
        MachineTime.completed(copies);
        reset(host);
        return true;
    }

    private static int available(Host host, int slots, ItemStack input) {
        int count = 0;
        for (int i = 0; i < slots; i++) if (ItemStack.isSameItemSameComponents(input, host.input(i))) count += host.input(i).getCount();
        return count;
    }
    private void reset(Host host) {
        if (copies == 0) return;
        input = mesh = ItemStack.EMPTY;
        copies = base = progress = duration = realTicks = 0;
        drops = null;
        lastCatalog = null;
        recipeIds = List.of();
        reloadCheck = false;
        host.dirty();
    }
    public CompoundTag save(net.minecraft.core.HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        if (copies == 0) return tag;
        tag.put("Input", input.save(lookup)); tag.put("Mesh", mesh.save(lookup));
        tag.putInt("Count", copies); tag.putInt("Base", base); tag.putInt("Ticks", duration); tag.putInt("Progress", progress);
        tag.putDouble("Fee", paidAtCompletion);
        tag.putInt("RealTicks", realTicks);
        var ids = new net.minecraft.nbt.ListTag();
        for (var id : recipeIds) ids.add(net.minecraft.nbt.StringTag.valueOf(id));
        tag.put("Recipes", ids);
        return tag;
    }
    public void load(CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup) {
        input = ItemStack.parseOptional(lookup, tag.getCompound("Input"));
        mesh = ItemStack.parseOptional(lookup, tag.getCompound("Mesh"));
        copies = tag.getInt("Count"); base = tag.getInt("Base"); duration = tag.getInt("Ticks");
        paidAtCompletion = tag.getDouble("Fee");
        drops = null;
        lastCatalog = null;
        if (input.isEmpty() || !SieveRecipes.isMesh(mesh) || copies <= 0 || copies > MAX_PARALLEL || base < BASE_PARALLEL
                || base > MAX_PARALLEL || duration < 1 || duration > BASE_TICKS || !Double.isFinite(paidAtCompletion) || paidAtCompletion <= 0) {
            copies = progress = duration = realTicks = 0;
            return;
        }
        duration = Math.max(MIN_TICKS, duration);
        progress = Math.clamp(tag.getInt("Progress"), 0, duration);
        realTicks = Math.clamp(tag.getInt("RealTicks"), 0, MIN_TICKS);
        var ids = new ArrayList<String>();
        for (var id : tag.getList("Recipes", net.minecraft.nbt.Tag.TAG_STRING)) ids.add(id.getAsString());
        recipeIds = List.copyOf(ids);
        reloadCheck = true;
    }
}