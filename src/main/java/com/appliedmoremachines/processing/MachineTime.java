package com.appliedmoremachines.processing;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.function.Supplier;

public final class MachineTime {
    public interface Target {
        State machineTime();
        default boolean acceptsMachineTime() { return true; }
        default BlockEntity machineTimeRecipient(BlockEntity self) { return self; }
    }

    public static final int MAX_RATE = 1024;
    private static final int MAX_PARALLEL = 256;
    private static final int SERVER_EXTRA_PER_TICK = 32_768;
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();
    private static final WeakHashMap<MinecraftServer, Budget> BUDGETS = new WeakHashMap<>();

    private MachineTime() { }

    public static boolean rejectsAcceleration(BlockEntity entity) {
        return entity instanceof Target target && !target.acceptsMachineTime();
    }

    public static <T> T scheduled(BlockEntity entity, T duplicate, Supplier<T> tick) {
        if (!(entity instanceof Target target) || !(entity.getLevel() instanceof ServerLevel world)) return tick.get();
        var previous = CURRENT.get();
        var state = target.machineTime();
        var server = world.getServer();
        int now = server.getTickCount();
        if (state.ran && state.lastRun == now) return duplicate;
        state.ran = true;
        state.lastRun = now;
        // Read the previous server tick so a source running before or after the machine gets the same result.
        int extra = target.acceptsMachineTime() ? state.extraBefore(now) : 0;
        var frame = new Frame(entity, state, now, 1 + (extra == 0 ? 0 : admit(server, now, extra)));
        CURRENT.set(frame);
        try {
            com.appliedmoremachines.production.MachineUpgradeRules.tick(entity);
            return tick.get();
        } finally {
            if (!frame.keptRemainder) state.clearRemainder();
            if (!frame.keptProgress) state.progressRecipe = null;
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }

    public static boolean enter(BlockEntity entity) {
        var frame = CURRENT.get();
        if (frame != null && frame.entity == entity && !frame.entered) {
            frame.entered = true;
            return true;
        }
        if (frame == null || frame.entity != entity) request(entity, 1);
        return false;
    }

    public static boolean request(BlockEntity entity, int extra) {
        if (!(entity instanceof Target target) || !(entity.getLevel() instanceof ServerLevel world)) return false;
        if (extra > 0 && target.acceptsMachineTime() && !entity.isRemoved() && world.getServer().isSameThread()) {
            var recipient = target.machineTimeRecipient(entity);
            if (recipient instanceof Target receiving && !recipient.isRemoved() && recipient.getLevel() == world) {
                receiving.machineTime().record(world.getServer().getTickCount(), extra);
            }
        }
        return true;
    }

    public static int advance(int progress, int duration) {
        return (int) Math.min(duration, (long) progress + rate());
    }

    public static int advance(Object recipe, int progress, int duration) {
        var frame = CURRENT.get();
        var rate = rate();
        if (frame == null || recipe == null || progress >= duration || rate <= 1 || rate >= duration) {
            return advance(progress, duration);
        }
        var state = frame.state;
        long next = (long) progress + rate;
        if (progress == 0 && state.progressTick == frame.tick - 1 && state.progressDuration == duration
                && Objects.equals(state.progressRecipe, recipe)) next += state.progressRemainder;
        frame.progressRecipe = recipe;
        frame.progressDuration = duration;
        frame.progressRemainder = (int) Math.max(0, next - duration);
        return (int) Math.min(duration, next);
    }

    public static int rate() {
        var frame = CURRENT.get();
        return frame == null || !frame.entered ? 1 : frame.rate;
    }

    /** Intake uses the last complete tick's requests, even outside a scheduled machine tick. */
    public static int requestedRate(BlockEntity entity) {
        if (!(entity instanceof Target target) || !(entity.getLevel() instanceof ServerLevel world)
                || entity.isRemoved() || world.getServer() == null || !target.acceptsMachineTime()) return 1;
        return 1 + target.machineTime().extraBefore(world.getServer().getTickCount());
    }

    public static int parallel(Object recipe, int base, int duration) {
        return parallel(recipe, base, duration, MAX_PARALLEL);
    }

    public static int parallel(Object recipe, int base, int duration, int maximum) {
        return parallelWithinCapacity(recipe, base, duration, Math.min(maximum, MAX_PARALLEL));
    }

    /** Counted batches can supply their own capacity without the per-item batch guard. */
    public static int parallelWithinCapacity(Object recipe, int base, int duration, int maximum) {
        var frame = CURRENT.get();
        int rate = rate();
        if (frame == null || rate <= duration || base <= 0 || duration <= 0) return base;
        var state = frame.state;
        long numerator = (long) base * rate;
        if (state.remainderTick == frame.tick - 1 && state.base == base && state.duration == duration
                && Objects.equals(state.recipe, recipe)) numerator += state.remainder;
        int limit = Math.max(base, maximum);
        frame.planned = (int) Math.min(limit, numerator / duration);
        frame.remainder = numerator / duration <= limit ? (int) (numerator % duration) : 0;
        frame.recipe = recipe;
        frame.base = base;
        frame.duration = duration;
        return frame.planned;
    }

    private static int admit(MinecraftServer server, int tick, int extra) {
        synchronized (BUDGETS) {
            var budget = BUDGETS.computeIfAbsent(server, ignored -> new Budget());
            if (budget.tick != tick) {
                budget.tick = tick;
                budget.remaining = SERVER_EXTRA_PER_TICK;
            }
            int accepted = Math.min(extra, budget.remaining);
            budget.remaining -= accepted;
            return accepted;
        }
    }

    private static final class Budget {
        int tick, remaining = SERVER_EXTRA_PER_TICK;
    }

    public static void completed(int copies) {
        var frame = CURRENT.get();
        if (frame == null) return;
        var state = frame.state;
        if (frame.progressRecipe != null && frame.progressRemainder > 0) {
            frame.keptProgress = true;
            state.progressRecipe = frame.progressRecipe;
            state.progressDuration = frame.progressDuration;
            state.progressRemainder = frame.progressRemainder;
            state.progressTick = frame.tick;
        }
        if (frame.planned == 0 || copies != frame.planned) return;
        frame.keptRemainder = frame.remainder > 0;
        state.recipe = frame.recipe;
        state.base = frame.base;
        state.duration = frame.duration;
        state.remainder = frame.remainder;
        state.remainderTick = frame.tick;
    }

    public static final class State {
        private int requestTick, requested, previousTick, previousRequested, lastRun;
        private boolean ran;
        private Object recipe, progressRecipe;
        private int base, duration, remainder, remainderTick;
        private int progressDuration, progressRemainder, progressTick;

        void record(int tick, int extra) {
            if (requested != 0 && requestTick != tick) {
                previousTick = requestTick;
                previousRequested = requested;
                requested = 0;
            }
            requestTick = tick;
            requested += Math.min(MAX_RATE - 1 - requested, extra);
        }

        int extraBefore(int tick) {
            if (requested != 0 && requestTick == tick - 1) return requested;
            return previousTick == tick - 1 ? previousRequested : 0;
        }

        private void clearRemainder() {
            recipe = null;
            remainder = 0;
        }
    }

    private static final class Frame {
        final BlockEntity entity;
        final State state;
        final int tick, rate;
        boolean entered, keptRemainder, keptProgress;
        Object recipe, progressRecipe;
        int planned, remainder, base, duration;
        int progressDuration, progressRemainder;

        Frame(BlockEntity entity, State state, int tick, int rate) {
            this.entity = entity;
            this.state = state;
            this.tick = tick;
            this.rate = rate;
        }
    }
}
