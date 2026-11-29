package com.appliedmoremachines.structure;

/** Both controller anchors record the same completed check time. */
public final class StructureCheckClock {
    private static final int INTERVAL = 160;
    private long checkedAt = Long.MIN_VALUE;

    public boolean due(long now) {
        return checkedAt == Long.MIN_VALUE || now < checkedAt || now - checkedAt >= INTERVAL;
    }

    public void checked(long now) { checkedAt = now; }

    public void reset() { checkedAt = Long.MIN_VALUE; }
}
