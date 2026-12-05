package com.appliedmoremachines.quests;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import java.util.HashMap;
import java.util.Map;
import java.util.function.ToLongFunction;

/** Reads only positive firings in the actual accepted plan. Never reads or changes CPU inventory. */
final class QuestOrderOutputs {
    private static final String AE2LT_LOOP = "com.moakiee.ae2lt.logic.tianshu.loop.Ae2ClosedLoopPatternDetails";
    private static final ClassValue<java.util.Optional<java.lang.reflect.Method>> EXPAND = new ClassValue<>() {
        @Override protected java.util.Optional<java.lang.reflect.Method> computeValue(Class<?> type) {
            if (!type.getName().equals(AE2LT_LOOP)) return java.util.Optional.empty();
            try { return java.util.Optional.of(type.getMethod("expandPatternFirings", long.class)); }
            catch (ReflectiveOperationException | LinkageError ignored) { return java.util.Optional.empty(); }
        }
    };

    private QuestOrderOutputs() {}

    static Map<AEItemKey, Long> read(ICraftingPlan plan, ToLongFunction<AEItemKey> limit) {
        var counts = new HashMap<AEItemKey, Long>();
        for (var entry : plan.patternTimes().entrySet()) {
            if (entry.getValue() == null || entry.getValue() <= 0) continue;
            collect(counts, entry.getKey(), entry.getValue(), limit);
        }
        contribute(counts, plan.finalOutput(), 1, limit, false);
        return counts;
    }

    private static void collect(Map<AEItemKey, Long> counts, IPatternDetails pattern, long times,
            ToLongFunction<AEItemKey> limit) {
        var expander = EXPAND.get(pattern.getClass()).orElse(null);
        if (expander != null) {
            try {
                if (expander.invoke(pattern, times) instanceof Map<?, ?> children && !children.isEmpty()) {
                    for (var child : children.entrySet()) if (child.getKey() instanceof IPatternDetails member
                            && child.getValue() instanceof Long firings && firings > 0)
                        for (var result : member.getOutputs()) contribute(counts, result, firings, limit, true);
                    return;
                }
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // An unknown addon version only contributes the outputs exposed by the public plan.
            }
        }
        for (var result : pattern.getOutputs()) contribute(counts, result, times, limit, true);
    }

    private static void contribute(Map<AEItemKey, Long> counts, GenericStack stack, long times,
            ToLongFunction<AEItemKey> limit, boolean add) {
        if (stack == null || !(stack.what() instanceof AEItemKey item) || stack.amount() <= 0) return;
        long cap = limit.applyAsLong(item);
        if (cap <= 0) return;
        long quantity = stack.amount() > cap / times ? cap : stack.amount() * times;
        counts.merge(item, quantity, (old, next) -> add ? old + Math.min(cap - old, next) : Math.max(old, next));
    }
}
