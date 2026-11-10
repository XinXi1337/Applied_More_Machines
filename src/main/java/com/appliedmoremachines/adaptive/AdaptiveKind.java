package com.appliedmoremachines.adaptive;

import appeng.api.config.PowerUnit;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** Slot coordinates refer to the user's installed 256px atlases. */
public enum AdaptiveKind {
    NONE("", "ae_adaptive_compact_factory_gui", 0, 0, 0, 0, 0),
    CUTTER("extendedae:circuit_cutter", "circuit_cutter", 1, 8000, 0, 76, 108),
    ETCHER("ae2cs:circuit_etcher", "circuit_etcher", 3, 80000, 0, 76, 108),
    ASSEMBLER("extendedae:crystal_assembler", "crystal_assembler", 9, 8000, 16000, 104, 136),
    OVERLOAD("ae2lt:overload_processing_factory", "overload_processing_factory", 9, 0, 1024000, 94, 126),
    REACTION("advanced_ae:reaction_chamber", "reaction_chamber", 9, 500000, 16000, 94, 126);
    public final String id, texture;
    public final int inputs, fluidCapacity, progressX, outputX;
    private final double energy;
    AdaptiveKind(String id, String texture, int inputs, double energy, int fluidCapacity, int progressX, int outputX) {
        this.id=id; this.texture=texture; this.inputs=inputs; this.energy=energy;
        this.fluidCapacity=fluidCapacity; this.progressX=progressX; this.outputX=outputX;
    }
    public static AdaptiveKind of(ItemStack stack) {
        if (!stack.isEmpty()) for (var kind : values()) if (kind.id.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())) return kind;
        return NONE;
    }
    public double energyCapacity() {
        return this == OVERLOAD ? PowerUnit.FE.convertTo(PowerUnit.AE, ((Number) NativeRecipes.staticCall(
                "com.moakiee.ae2lt.config.AE2LTCommonConfig", "overloadFactoryEnergyCapacity")).doubleValue()) : energy;
    }
    public int itemLimit(ItemStack stack) { return this == OVERLOAD ? 16384 : Math.min(64, stack.getMaxStackSize()); }
    public boolean outputFluid() { return this == OVERLOAD || this == REACTION; }
    public int tankX(int tank) { return tank == 1 ? 148 : this == ASSEMBLER ? 24 : 14; }
    public int inputX(int slot) { return inputs < 9 ? 51 : (this == ASSEMBLER ? 43 : 33) + 18 * (slot % 3); }
    public int inputY(int slot) { return this == CUTTER ? 49 : 31 + 18 * (inputs < 9 ? slot : slot / 3); }
}
