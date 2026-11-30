package com.appliedmoremachines.integration;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.api.me.provider.ECOJobAwareCraftingProvider;
import cn.dancingsnow.neoecoae.api.me.provider.ECOParallelCraftingProvider;
import cn.dancingsnow.neoecoae.api.me.provider.ECOFastPathDispatchProvider;
import cn.dancingsnow.neoecoae.api.me.provider.ECOBatchDispatchContext;
import com.appliedmoremachines.factory.FactoryAmounts;
import com.appliedmoremachines.factory.ProcessingCraftingProvider;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Constructor;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import org.slf4j.Logger;

/** ECO supplies total extracted inputs and an explicit order ID, including its Omni CPU route. */
public final class FactoryEcoBatch extends FactoryBatchBridge
        implements ECOParallelCraftingProvider, ECOJobAwareCraftingProvider, ECOFastPathDispatchProvider {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Constructor<Preparation> PREPARATION = resolvePreparation();

    public FactoryEcoBatch(ProcessingCraftingProvider base) { super(base); }
    @Override public int eco$getAvailableParallelSlots() { return base.freeCapacity(); }
    @Override public boolean eco$pushPatternBatch(IPatternDetails pattern, KeyCounter[] total, long count, UUID job) {
        try { return base.acceptBatch(pattern, FactoryAmounts.of(total), count, job); }
        catch (RuntimeException ex) { return false; }
    }
    @Override public boolean pushPattern(IPatternDetails pattern, KeyCounter[] total, UUID job) {
        return eco$pushPatternBatch(pattern, total, 1, job);
    }

    @Override public Preparation eco$prepareFastPath(ECOBatchDispatchContext context) {
        if (PREPARATION == null || context.craftingJobId() == null || !context.containerItems().isEmpty()) return null;
        long capacity = base.batchCapacity(context.pattern());
        if (capacity <= 0) return null;
        var outputs = FactoryAmounts.of(context.pattern().getOutputs());
        if (!outputs.equals(FactoryAmounts.of(context.outputs()))) return null;
        var used = new AtomicBoolean();
        Predicate<Batch> dispatch = batch -> {
            if (!used.compareAndSet(false, true)) return false;
            try {
                if (!batch.remainingTotal().isEmpty() || !FactoryAmounts.of(batch.outputTotal())
                        .equals(FactoryAmounts.multiply(outputs, batch.craftCount()))) return false;
                return base.acceptBatch(context.pattern(), FactoryAmounts.of(batch.inputTotal()),
                        batch.craftCount(), context.craftingJobId());
            } catch (RuntimeException ex) { return false; }
        };
        try {
            return PREPARATION.newInstance(capacity, null, false, dispatch);
        } catch (ReflectiveOperationException ex) {
            LOGGER.warn("Could not prepare ECO fast-path dispatch", ex);
            return null;
        }
    }

    private static Constructor<Preparation> resolvePreparation() {
        try {
            // ECO 21.3 moved the calculator type. Use the runtime signature even though we pass null.
            var calculatorType = Preparation.class.getMethod("statefulCalculator").getReturnType();
            return Preparation.class.getConstructor(long.class, calculatorType, boolean.class, Predicate.class);
        } catch (ReflectiveOperationException | LinkageError ex) {
            LOGGER.warn("ECO fast-path preparation API unavailable", ex);
            return null;
        }
    }
}
