package com.appliedmoremachines.integration;

import appeng.api.networking.crafting.ICraftingLink;
import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.Map;

public final class TwinStarOrderContext {
    private static final ThreadLocal<Map<Object, ICraftingLink>> LINKS = new ThreadLocal<>();
    private static final ClassValue<CpuAccess> CPU = new ClassValue<>() {
        @Override protected CpuAccess computeValue(Class<?> type) {
            try { return new CpuAccess(type.getMethod("getJob"), type.getMethod("getLink")); }
            catch (NoSuchMethodException ignored) { return new CpuAccess(null, null); }
        }
    };

    private TwinStarOrderContext() {}

    public static void run(Iterable<?> cpus, Runnable tick) {
        var previous = LINKS.get();
        var links = new IdentityHashMap<Object, ICraftingLink>();
        for (var cpu : cpus) {
            var access = CPU.get(cpu.getClass());
            if (access.job() == null || access.link() == null) continue;
            try {
                var job = access.job().invoke(cpu);
                if (job != null && access.link().invoke(cpu) instanceof ICraftingLink link) links.put(job, link);
            } catch (ReflectiveOperationException ignored) {
                // Unrecognized schedulers cannot grant an order identity.
            }
        }
        LINKS.set(links);
        try { tick.run(); }
        finally { if (previous == null) LINKS.remove(); else LINKS.set(previous); }
    }

    public static ICraftingLink link(Object job) {
        var links = LINKS.get();
        return links == null ? null : links.get(job);
    }

    private record CpuAccess(Method job, Method link) {}
}
