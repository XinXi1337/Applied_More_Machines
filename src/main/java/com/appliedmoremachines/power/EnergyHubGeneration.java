package com.appliedmoremachines.power;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import com.appliedmoremachines.factory.FactoryAmounts;
import com.appliedmoremachines.factory.FactoryUpgradeOrders;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

public final class EnergyHubGeneration {
    public static final int BASE_TICKS = 160;
    private static final String LANG = "gui.ae2mm.energy_hub.gen.";
    private final BlockEntity owner;
    private final List<Driver> round = new ArrayList<>();
    private final Map<AEKey, Long> refunds = new LinkedHashMap<>();
    private final long[] checkAt = new long[EnergyHubGenerators.ALL.size()];
    private final int[] status = new int[checkAt.length];
    private final Map<EnergyHubGenerators, List<Component>> notices = new java.util.EnumMap<>(EnergyHubGenerators.class);
    private FactoryUpgradeOrders.Attempt fuelAttempt;
    private EnergyHubGenerators ordering;
    private int enabled, pendingRed, length, elapsed, multiplier;
    private int completedCycle;
    private long accumulated, owed, current, roundHelium;

    public EnergyHubGeneration(BlockEntity owner) { this.owner = owner; }
    private record Driver(EnergyHubGenerators family, EnergyHubGenerators.Mode mode, long active, long passive) {}
    private static final net.minecraft.resources.ResourceLocation BLAZING_HEAT = net.minecraft.resources.ResourceLocation.parse("powah:blazing_crystal_block");
    private record Environment(boolean sun, boolean wind, int heat, int height) {}
    private record Stock(Map<AEKey, Long> required, Map<AEKey, Long> missing, boolean unsupported) {}

    public long current() { return current; }
    public int completedCycle() { return completedCycle; }
    public int runningCycle() { return length; }
    public int status(EnergyHubGenerators family) { return status[family.ordinal()]; }
    public boolean feeding(EnergyHubGenerators family) { return (enabled & (1 << family.ordinal())) != 0; }
    public List<Component> notices(EnergyHubGenerators family) { return notices.getOrDefault(family, List.of()); }

    public void clearFeeding(int index) {
        int bit = 1 << index;
        enabled &= ~bit;
        pendingRed &= ~bit;
        status[index] = 0;
        notices.remove(EnergyHubGenerators.ALL.get(index));
        if (ordering == EnergyHubGenerators.ALL.get(index)) { fuelAttempt = null; ordering = null; }
        owner.setChanged();
    }

    public long takeUnstoredCredit() {
        long credit = add(owed, length == 0 ? 0 : scale(accumulated, BASE_TICKS, multiplier, (long)length * 10));
        owed = 0;
        accumulated = 0;
        length = elapsed = 0;
        roundHelium = 0;
        round.clear();
        return credit;
    }

    private static Stock stock(EnergyHubGenerators.Model model, int count, IGrid grid, IActionSource source) {
        var required = new LinkedHashMap<AEKey, Long>();
        var missing = new LinkedHashMap<AEKey, Long>();
        for (var fuel : model.fuels()) {
            var key = fuel.key();
            if (key == null) return new Stock(required, missing, true);
            long need = fuel.amountFor(count);
            required.merge(key, need, Long::sum);
        }
        for (var entry : required.entrySet()) {
            long rate = entry.getValue();
            long own = grid == null ? 0 : Math.clamp(grid.getStorageService().getInventory()
                    .extract(entry.getKey(), rate, Actionable.SIMULATE, source), 0, rate);
            if (own < rate) missing.put(entry.getKey(), rate - own);
        }
        return new Stock(required, missing, false);
    }

    public List<Component> toggle(EnergyHubGenerators family, Container inventory, IGrid grid, FactoryUpgradeOrders orders) {
        return toggle(family, inventory, grid, orders, null);
    }

    public List<Component> toggle(EnergyHubGenerators family, Container inventory, IGrid grid, FactoryUpgradeOrders orders, EnergyHubData wallet) {
        return toggle(family, inventory, grid, orders, wallet, false, 0);
    }

    public List<Component> toggle(EnergyHubGenerators family, Container inventory, IGrid grid, FactoryUpgradeOrders orders,
            EnergyHubData wallet, boolean stacked, int assemblies) {
        int i = family.ordinal(), bit = 1 << i;
        if ((enabled & bit) != 0) {
            clearFeeding(i);
            return List.of();
        }
        var stack = inventory.getItem(i);
        var model = family.installedModel(stack, assemblies);
        if (model == null || !model.usesFuel()) {
            return List.of(Component.translatable(LANG + "needs_machine"));
        }
        if (family == EnergyHubGenerators.DYSON_EJECTOR) {
            if (!EnergyHubGenerators.completeDyson(inventory)) return List.of(Component.translatable(LANG + "dyson_requires"));
            if (wallet != null && wallet.dyson().full(EnergyHubDyson.limits())) return List.of(Component.translatable(LANG + "dyson_full"));
        }
        enabled |= bit;
        pendingRed &= ~bit;
        owner.setChanged();
        if (grid == null) {
            return remember(family, 2, List.of(Component.translatable(LANG + "requires_me"))).messages;
        }
        return prepare(family, model, family.fuelCopies(stack.getCount(), family.limit(stacked)),
                grid, orders, false).messages;
    }

    private long tickDyson(Container inventory, IGrid grid, FactoryUpgradeOrders orders, EnergyHubData wallet,
            boolean sunlight, int efficiency, long now) {
        var family = EnergyHubGenerators.DYSON_EJECTOR;
        int index = family.ordinal();
        if (!EnergyHubGenerators.completeDyson(inventory)) {
            if (feeding(family)) clearFeeding(index);
            return 0;
        }
        var dyson = wallet.dyson();
        var limits = EnergyHubDyson.limits();
        long output = sunlight ? dyson.output(limits) : 0;
        if (dyson.full(limits)) {
            if (feeding(family)) clearFeeding(index);
            return output;
        }
        if (!sunlight) return output;
        if (dyson.launching()) {
            dyson.advance(limits);
            wallet.setDirty();
        } else if (feeding(family) && now >= checkAt[index] && refunds.isEmpty()) {
            var model = family.match(inventory.getItem(index));
            if (grid == null) remember(family, 2, List.of(Component.translatable(LANG + "requires_me")));
            else {
                int batches = affordableBatches(model, dyson.batchesToFinish(limits), grid, IActionSource.ofMachine(orders));
                if (prepare(family, model, Math.max(1, batches), grid, orders, batches > 0).paid && batches > 0) {
                    dyson.begin(duration(efficiency), batches);
                    dyson.advance(limits);
                    wallet.setDirty();
                } else checkAt[index] = now + 20;
            }
        }
        if (dyson.full(limits) && feeding(family)) clearFeeding(index);
        return output;
    }

    static int affordableBatches(EnergyHubGenerators.Model model, int limit, IGrid grid, IActionSource source) {
        long result = limit;
        var storage = grid.getStorageService().getInventory();
        for (var fuel : model.fuels()) {
            var key = fuel.key();
            if (key == null) return 0;
            long amount = result * fuel.amount;
            result = Math.clamp(storage.extract(key, amount, Actionable.SIMULATE, source), 0, amount) / fuel.amount;
            if (result == 0) break;
        }
        return (int)result;
    }

    private record Prep(boolean paid, List<Component> messages) {}

    private Prep remember(EnergyHubGenerators family, int state, List<Component> lines) {
        status[family.ordinal()] = state;
        if (lines.isEmpty()) notices.remove(family);
        else notices.put(family, List.copyOf(lines));
        return new Prep(false, lines);
    }

    private Prep prepare(EnergyHubGenerators family, EnergyHubGenerators.Model model, int count, IGrid grid,
            FactoryUpgradeOrders orders, boolean pay) {
        int index = family.ordinal(), bit = 1 << index;
        var source = IActionSource.ofMachine(orders);
        var stock = stock(model, count, grid, source);
        if (stock.unsupported) {
            pendingRed |= bit;
            return remember(family, 2, List.of(Component.translatable(LANG + "fuel_unsupported")));
        }
        if (!stock.missing.isEmpty()) {
            var lines = new ArrayList<Component>();
            var service = grid.getCraftingService();
            boolean craftable = true;
            for (var item : stock.missing.entrySet()) {
                var key = item.getKey();
                if (!service.isCraftable(key)) {
                    craftable = false;
                    lines.add(Component.translatable(LANG + "fuel_pattern", key.getDisplayName()));
                } else lines.add(Component.translatable(LANG + "fuel_short", key.getDisplayName(), item.getValue()));
            }
            if ((pendingRed & bit) != 0 && !notices(family).isEmpty() && craftable) {
                lines.clear();
                lines.addAll(notices(family));
            }
            if (craftable && !orders.busy() && (fuelAttempt == null) && owner.getLevel().getGameTime() >= checkAt[index]) {
                var attempt = new FactoryUpgradeOrders.Attempt(true);
                if (orders.startResources(grid, stock.missing, source, attempt)) {
                    fuelAttempt = attempt;
                    ordering = family;
                }
            }
            if (!craftable) pendingRed |= bit;
            return remember(family, (pendingRed & bit) != 0 ? 2 : 3, lines);
        }
        pendingRed &= ~bit;
        status[index] = 1;
        notices.remove(family);
        if (!pay) return new Prep(true, List.of());
        var ledger = new LinkedHashMap<AEKey, Long>();
        var storage = grid.getStorageService().getInventory();
        for (var entry : stock.required.entrySet()) {
            long countTaken = Math.clamp(storage.extract(entry.getKey(), entry.getValue(), Actionable.MODULATE, source), 0, entry.getValue());
            if (countTaken > 0) ledger.put(entry.getKey(), countTaken);
            if (countTaken != entry.getValue()) {
                ledger.forEach((k, n) -> refunds.merge(k, n, EnergyHubGeneration::add));
                owner.setChanged();
                status[index] = 2;
                return new Prep(false, List.of());
            }
        }
        return new Prep(true, List.of());
    }

    public void tick(ServerLevel level, BlockPos anchor, Container inventory, IGrid grid, FactoryUpgradeOrders orders,
            EnergyHubData wallet, long capacity, int efficiency, int rateMultiplier) {
        tick(level, anchor, inventory, grid, orders, wallet, capacity, efficiency, rateMultiplier, false, 0);
    }

    public void tick(ServerLevel level, BlockPos anchor, Container inventory, IGrid grid, FactoryUpgradeOrders orders,
            EnergyHubData wallet, long capacity, int efficiency, int rateMultiplier, boolean stacked, int assemblies) {
        completedCycle = 0;
        long now = level.getGameTime();
        if (fuelAttempt != null && (fuelAttempt.done() || !orders.busy())) {
            int i = ordering.ordinal();
            if ((enabled & 1 << i) != 0 && !fuelAttempt.submitted()) {
                pendingRed |= 1 << i;
                checkAt[i] = now + 100;
                var lines = fuelAttempt.missingAmounts().entrySet().stream().limit(16).map(e -> (Component)Component.translatable(
                        LANG + "fuel_short", e.getKey().getDisplayName(), e.getValue())).toList();
                remember(ordering, 2, lines.isEmpty() ? List.of(Component.translatable(LANG + "fuel_failed")) : lines);
            }
            fuelAttempt = null;
            ordering = null;
        }
        if (grid != null && !refunds.isEmpty()) {
            var storage = grid.getStorageService().getInventory();
            var source = IActionSource.ofMachine(orders);
            boolean changed = false;
            for (var it = refunds.entrySet().iterator(); it.hasNext();) {
                var entry = it.next();
                long quantity = Math.clamp(storage.insert(entry.getKey(), entry.getValue(), Actionable.MODULATE, source), 0, entry.getValue());
                if (quantity == 0) continue;
                changed = true;
                if (quantity == entry.getValue()) it.remove(); else entry.setValue(entry.getValue() - quantity);
            }
            if (changed) owner.setChanged();
        }
        boolean canExport = grid != null && EnergyHubStorage.available();
        boolean recovered = wallet.recoverOverflow(capacity);
        if (owed > 0) {
            long accepted = wallet.storeGenerated(owed, capacity);
            if (accepted > 0) { owed -= accepted; owner.setChanged(); }
        }
        boolean dysonReady = EnergyHubGenerators.completeDyson(inventory);
        var sky = anchor.above(34);
        boolean sun = (length > 0 || dysonReady || hasAnyGenerator(inventory, assemblies))
                && level.dimensionType().hasSkyLight() && level.isDay() && level.canSeeSky(sky);
        long dysonRate = tickDyson(inventory, grid, orders, wallet, dysonReady && sun && !level.isRaining(), efficiency, now);
        if (length == 0) {
            current = 0;
            if (!refunds.isEmpty() || !canExport && (!recovered || owed > 0 || wallet.stored() >= capacity)) return;
            if (!hasAnyGenerator(inventory, assemblies)) return;
        }
        int heat = 0;
        for (var direction : Direction.values()) {
            var nearby = anchor.relative(direction);
            var block = level.getBlockState(nearby);
            if (isLava(block.getFluidState())) heat = Math.max(heat, 1000);
            if (block.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)) heat = Math.max(heat, 800);
            if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block.getBlock()).equals(BLAZING_HEAT)) heat = 2800;
        }
        var environment = new Environment(sun, !level.dimensionType().hasCeiling(), heat, sky.getY());
        if (length == 0) {
            for (var family : EnergyHubGenerators.ALL) {
                if (family.dyson()) continue;
                int i = family.ordinal();
                var stack = inventory.getItem(i);
                var model = family.installedModel(stack, assemblies);
                if (model == null) { status[i] = 0; notices.remove(family); continue; }
                int count = family.fuelCopies(stack.getCount(), family.limit(stacked));
                long active = 0;
                if ((enabled & (1 << i)) != 0 && model.usesFuel()) {
                    if (grid == null) remember(family, 2, List.of(Component.translatable(LANG + "requires_me")));
                    else if (model.active() > 0 && now >= checkAt[i] && condition(model.mode(), environment)) {
                        if (prepare(family, model, count, grid, orders, true).paid) active = model.active() * count;
                        else checkAt[i] = now + 20;
                    }
                }
                var driver = new Driver(family, model.mode(), active, model.passive() * count);
                if (active > 0 || driver.passive > 0) round.add(driver);
                if (family == EnergyHubGenerators.ARTIFICIAL_SUN && active > 0)
                    roundHelium = EnergyHubGenerators.Fuel.HYDROGEN.amountFor(count);
            }
            if (dysonRate == 0 && round.stream().noneMatch(driver -> driver.active > 0 || passive(driver, environment) > 0)) {
                round.clear();
                return;
            }
            length = duration(efficiency);
            multiplier = rateMultiplier;
        }
        long tick = dysonRate;
        for (var driver : round) {
            long active = condition(driver.mode, environment) ? driver.active : 0;
            if (driver.mode == EnergyHubGenerators.Mode.THERMO) active = active * environment.heat / 2800;
            long passive = passive(driver, environment);
            tick = add(tick, add(active, passive));
        }
        accumulated = add(accumulated, tick);
        current = scale(tick, BASE_TICKS, multiplier, (long)length * 10);
        if (++elapsed >= length) {
            completedCycle = length;
            long generated = scale(accumulated, BASE_TICKS, multiplier, (long)length * 10);
            long excess = generated - wallet.storeGenerated(generated, capacity);
            if (excess > 0) {
                if (canExport) EnergyHubStorage.insertIntoNetwork(grid.getStorageService().getInventory(), excess, IActionSource.ofMachine(orders));
                else owed = add(owed, excess);
            }
            length = elapsed = 0;
            accumulated = 0;
            round.clear();
            if (roundHelium > 0 && grid != null) {
                var key = EnergyHubGenerators.heliumKey();
                if (key != null) grid.getStorageService().getInventory().insert(key, roundHelium, Actionable.MODULATE,
                        IActionSource.ofMachine(orders));
            }
            roundHelium = 0;
        }
        owner.setChanged();
    }

    public static int duration(int efficiency) { return Math.max(1, Math.ceilDiv(BASE_TICKS * 10, Math.max(1, efficiency))); }

    private static boolean hasAnyGenerator(Container inventory, int assemblies) {
        for (var family : EnergyHubGenerators.ALL)
            if (family.installedModel(inventory.getItem(family.ordinal()), assemblies) != null) return true;
        return false;
    }

    private static boolean isLava(FluidState fluid) {
        return fluid.getType() == Fluids.LAVA || fluid.getType() == Fluids.FLOWING_LAVA || fluid.is(FluidTags.LAVA);
    }

    private static boolean condition(EnergyHubGenerators.Mode mode, Environment env) {
        return switch (mode) {
            case ALWAYS, HEAT -> true;
            case SUN -> env.sun;
            case WIND -> env.wind;
            case THERMO -> env.heat > 0;
        };
    }

    private static long passive(Driver driver, Environment env) {
        if (!condition(driver.mode, env)) return 0;
        if (driver.mode == EnergyHubGenerators.Mode.WIND) {
            double height = Math.clamp((env.height - 24d) / (255d - 24d), 0, 1);
            double minimum = driver.family == EnergyHubGenerators.LARGE_WIND ? .6 : .125;
            return (long)(driver.passive * (minimum + (1 - minimum) * height));
        }
        return driver.passive;
    }

    private static long add(long a, long b) { return Long.MAX_VALUE - a < b ? Long.MAX_VALUE : a + b; }
    public static long scale(long produced, int base, int multiplier, long divisor) {
        if (produced == 0) return 0;
        long factor = (long)base * multiplier;
        if (factor != 0 && produced <= Long.MAX_VALUE / factor) return produced * factor / divisor;
        return BigInteger.valueOf(produced).multiply(BigInteger.valueOf(factor))
                .divide(BigInteger.valueOf(divisor)).min(BigInteger.valueOf(Long.MAX_VALUE)).longValueExact();
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putInt("Enabled", enabled);
        tag.putInt("Length", length);
        tag.putInt("Elapsed", elapsed);
        tag.putInt("Multiplier", multiplier);
        tag.putLong("Accumulated", accumulated);
        tag.putLong("Owed", owed);
        tag.putLong("RoundHelium", roundHelium);
        if (!refunds.isEmpty()) tag.put("Refunds", FactoryAmounts.save(refunds, registries));
        var drivers = new ListTag();
        for (var driver : round) {
            var item = new CompoundTag();
            item.putString("Family", driver.family.name());
            item.putString("Mode", driver.mode.name());
            item.putLong("Active", driver.active);
            item.putLong("Passive", driver.passive);
            drivers.add(item);
        }
        tag.put("Drivers", drivers);
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        enabled = tag.getInt("Enabled") & ((1 << EnergyHubGenerators.ALL.size()) - 1) & ~(1 << EnergyHubGenerators.SOLAR_HEAT.ordinal());
        length = Math.clamp(tag.getInt("Length"), 0, BASE_TICKS);
        elapsed = Math.clamp(tag.getInt("Elapsed"), 0, length);
        multiplier = Math.max(10, tag.getInt("Multiplier"));
        accumulated = Math.max(0, tag.getLong("Accumulated"));
        owed = Math.max(0, tag.getLong("Owed"));
        round.clear();
        for (var entry : tag.getList("Drivers", Tag.TAG_COMPOUND)) {
            var item = (CompoundTag)entry;
            try {
                var family = EnergyHubGenerators.valueOf(item.getString("Family"));
                if (family != EnergyHubGenerators.SOLAR_HEAT) round.add(new Driver(family,
                        EnergyHubGenerators.Mode.valueOf(item.getString("Mode")),
                        Math.max(0, item.getLong("Active")), Math.max(0, item.getLong("Passive"))));
            }
            catch (IllegalArgumentException ignored) { }
        }
        roundHelium = length > 0 && round.stream().anyMatch(d -> d.family == EnergyHubGenerators.ARTIFICIAL_SUN && d.active > 0)
                ? tag.contains("RoundHelium", Tag.TAG_LONG)
                    ? Math.clamp(tag.getLong("RoundHelium"), 0, EnergyHubGenerators.Fuel.HYDROGEN.amount)
                    : 100_000 // Legacy round already paid the old hydrogen cost.
                : 0;
        refunds.clear();
        var saved = FactoryAmounts.load(tag.getList("Refunds", Tag.TAG_COMPOUND), registries);
        if (saved != null) refunds.putAll(saved);
    }
}
