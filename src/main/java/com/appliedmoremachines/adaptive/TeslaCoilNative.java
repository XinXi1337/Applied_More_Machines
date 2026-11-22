package com.appliedmoremachines.adaptive;

import appeng.api.stacks.AEKey;
import appeng.api.config.PowerUnit;
import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/** Reflection-only bridge to AE2 Lightning Tech's optional Tesla Coil API. */
public final class TeslaCoilNative {
    private static final String MODE = "com.moakiee.ae2lt.machine.teslacoil.TeslaCoilMode";
    private static final ResourceLocation DUST = ResourceLocation.parse("ae2lt:overload_crystal_dust");
    private static final ResourceLocation MATRIX = ResourceLocation.parse("ae2lt:lightning_collapse_matrix");

    private TeslaCoilNative() {}

    public static boolean available() {
        if (ModList.get() == null || !ModList.get().isLoaded("ae2lt")) return false;
        try { Class.forName(MODE); return true; }
        catch (ClassNotFoundException ignored) { return false; }
    }

    public static boolean isDust(ItemStack stack) {
        return !stack.isEmpty() && DUST.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    public static boolean isMatrix(ItemStack stack) {
        return !stack.isEmpty() && MATRIX.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    public static int processTicks() { return 5; }

    public static int requiredDust() { return number(call(mode(false), "requiredDust")).intValue(); }

    public static long requiredHighVoltage() { return number(call(mode(true), "requiredHighVoltage")).longValue(); }

    public static long totalEnergy(boolean extreme) { return number(call(mode(extreme), "totalEnergy")).longValue(); }

    public static double totalEnergyAE(boolean extreme) {
        return PowerUnit.FE.convertTo(PowerUnit.AE, totalEnergy(extreme));
    }

    public static AEKey outputKey(boolean extreme) { return (AEKey) call(mode(extreme), "outputKey"); }

    private static Object mode(boolean extreme) {
        return NativeRecipes.staticCall(MODE, "fromName", extreme ? "extreme_high_voltage" : "high_voltage");
    }

    private static Object call(Object target, String name) { return NativeRecipes.call(Objects.requireNonNull(target), name); }

    private static Number number(Object value) {
        if (value instanceof Number number) return number;
        throw new IllegalStateException("AE2LT Tesla Coil returned a non-numeric value");
    }
}
