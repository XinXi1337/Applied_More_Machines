package com.appliedmoremachines.protection;

import appeng.api.config.*;
import appeng.api.networking.energy.IAEPowerStorage;

/** An 8,000 FE buffer with AE accounting using the current AE2 conversion. */
public final class ProtectionEnergy implements IAEPowerStorage {
    public static final int CAPACITY_FE = 8_000;
    public static final double COST_PER_TICK = 64.0 / 20;
    private final Runnable changed;
    private double stored;
    public ProtectionEnergy(Runnable changed) { this.changed = changed; }
    public void load(double value) { stored = Double.isFinite(value) ? Math.clamp(value, 0, getAEMaxPower()) : 0; }
    public boolean pay() {
        if (stored + 1e-9 < COST_PER_TICK) return false;
        stored = Math.max(0, stored - COST_PER_TICK); changed.run(); return true;
    }
    @Override public double injectAEPower(double amount, Actionable mode) {
        if (!Double.isFinite(amount) || amount <= 0) return amount;
        double accepted = Math.min(amount, Math.max(0, getAEMaxPower() - stored));
        if (mode == Actionable.MODULATE && accepted > 0) { stored += accepted; changed.run(); }
        return amount - accepted;
    }
    @Override public double extractAEPower(double amount, Actionable mode, PowerMultiplier multiplier) {
        if (!Double.isFinite(amount) || amount <= 0) return 0;
        double actual = Math.min(multiplier.multiply(amount), stored);
        if (mode == Actionable.MODULATE && actual > 0) { stored -= actual; changed.run(); }
        return multiplier.divide(actual);
    }
    @Override public double getAECurrentPower() { return stored; }
    @Override public double getAEMaxPower() { return PowerUnit.FE.convertTo(PowerUnit.AE, CAPACITY_FE); }
    @Override public boolean isAEPublicPowerStorage() { return false; }
    @Override public AccessRestriction getPowerFlow() { return AccessRestriction.READ_WRITE; }
}
