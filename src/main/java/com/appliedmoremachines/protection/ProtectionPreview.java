package com.appliedmoremachines.protection;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/** One current target, sequenced server replies, bounded refreshes. Used only by the local client. */
public final class ProtectionPreview {
    public record Target(ResourceLocation dimension, BlockPos pos) {}
    private boolean enabled, waiting;
    private int sequence;
    private Target target;
    private Boolean denied;
    private long queriedAt = Long.MIN_VALUE, answeredAt = Long.MIN_VALUE;
    public boolean enabled() { return enabled; }
    public void enabled(boolean value) {
        if (enabled != value) { enabled = value; clearTarget(); }
    }
    public void clearTarget() {
        target = null; denied = null; waiting = false; sequence++;
        queriedAt = answeredAt = Long.MIN_VALUE;
    }
    public void reset() { enabled = false; clearTarget(); }
    public ProtectionNetwork.Query observe(Target next, long tick) {
        if (!java.util.Objects.equals(target, next)) { clearTarget(); target = next; }
        if (!enabled || target == null) return null;
        if (queriedAt != Long.MIN_VALUE && tick - queriedAt < (waiting ? 20 : 5)) return null;
        waiting = true; queriedAt = tick;
        return new ProtectionNetwork.Query(++sequence, target.dimension, target.pos);
    }
    public boolean accept(ProtectionNetwork.Reply reply, long tick) {
        if (!waiting || reply.sequence() != sequence || target == null
                || !target.dimension.equals(reply.dimension()) || !target.pos.equals(reply.pos())) return false;
        waiting = false; denied = reply.denied(); answeredAt = tick;
        if (!reply.enabled()) enabled(false);
        return true;
    }
    public boolean blocks(Target current, long tick) {
        if (!enabled || !java.util.Objects.equals(target, current)) return enabled;
        // Unknown targets wait for a server verdict rather than drawing speculative cracks.
        return denied == null || denied || tick - answeredAt > 20;
    }
    public boolean needsVerdict(long tick) { return denied == null || (!denied && tick - answeredAt > 20); }
}
