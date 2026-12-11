package com.appliedmoremachines;

public final class ColliderCycle {
    public static final int LOAD = 20, READY = 25, FIRST = 35, SECOND = 40, THIRD = 42, IMPACT = 5, COOLDOWN = 20;
    private ColliderCycle() {}
    public static int duration(int laps, int rate) {
        return THIRD + (int)Math.ceil(Math.max(0L,laps-4L)*20.0/rate) + IMPACT;
    }
    public static float opacity(float elapsed,int duration,float cooldown) {
        if (cooldown > 0) return 1-.84F*Math.clamp(cooldown/COOLDOWN,0F,1F);
        return duration > 0 ? 1-.84F*Math.clamp(elapsed/(duration*.5F),0F,1F) : 1;
    }
    public static double lapPosition(double elapsed) {
        if (elapsed < FIRST) return Math.clamp((elapsed-READY)/10,0,1);
        if (elapsed < SECOND) return 1 + (elapsed-FIRST)/5;
        return 2 + Math.clamp((elapsed-SECOND)/2,0,1);
    }
}
