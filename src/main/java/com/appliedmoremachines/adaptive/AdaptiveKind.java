package com.appliedmoremachines.adaptive;

import appeng.api.config.PowerUnit;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Slot coordinates refer to the user's installed 256px atlases. */
public enum AdaptiveKind {
    NONE("", "ae_adaptive_compact_factory_gui", 0, 0, 0, 0, 0),
    CUTTER("extendedae:circuit_cutter", "circuit_cutter", 1, 8000, 0, 76, 108),
    ETCHER("ae2cs:circuit_etcher", "circuit_etcher", 3, 80000, 0, 76, 108),
    ASSEMBLER("extendedae:crystal_assembler", "crystal_assembler", 9, 8000, 16000, 104, 136),
    OVERLOAD("ae2lt:overload_processing_factory", "overload_processing_factory", 9, 0, 1024000, 94, 126),
    REACTION("advanced_ae:reaction_chamber", "reaction_chamber", 9, 500000, 16000, 94, 126),
    FAKE("ae2mm:ae_perfect_fake", "reaction_chamber", 9, 512000, 16000, 94, 126),
    FLAWED_FAKE("ae2mm:ae_flawed_fake", "reaction_chamber", 9, 256000, 16000, 94, 126),
    REAL("ae2mm:ae_real", "reaction_chamber", 9, 1000000, 16000, 94, 126),
    TESLA("ae2lt:tesla_coil", "tesla_coil", 1, 0, 0, 0, 0),
    SIMULATION("ae2lt:lightning_simulation_room", "lightning_simulation_room", 3, 0, 0, 76, 115),
    CATALYZER("ae2lt:crystal_catalyzer", "crystal_catalyzer", 1, 0, CrystalCatalyzerRecipes.FLUID_CAPACITY, 84, 111),
    FUSION("ae2mm:ae_crafting_core", "ae_adaptive_compact_factory_gui", 0, com.appliedmoremachines.fusion.CoreEnergyStorage.CAPACITY, 0, 0, 0),
    SELF("ae2mm:ae_adaptive_compact_factory", "ae_adaptive_compact_factory_gui", 0, 0, 0, 0, 0);
    public final String id, texture;
    public final int inputs, fluidCapacity, progressX, outputX;
    private final double energy;
    AdaptiveKind(String id, String texture, int inputs, double energy, int fluidCapacity, int progressX, int outputX) {
        this.id=id; this.texture=texture; this.inputs=inputs; this.energy=energy;
        this.fluidCapacity=fluidCapacity; this.progressX=progressX; this.outputX=outputX;
    }
    public FakeTier fakeTier() {
        return switch(this) { case FLAWED_FAKE -> FakeTier.FLAWED; case FAKE -> FakeTier.PERFECT; case REAL -> FakeTier.REAL; default -> null; };
    }
    public boolean isFake() { return fakeTier() != null; }
    public boolean isTesla() { return this == TESLA; }
    public boolean isCatalyzer() { return this == CATALYZER; }
    public boolean isFusion() { return this == FUSION; }
    public boolean isSelf() { return this == SELF; }
    public AdaptiveKind layout() { return isFake() ? REACTION : this; }
    private static final java.util.Map<ResourceLocation, AdaptiveKind> BY_ID = java.util.Arrays.stream(values())
            .filter(kind -> kind != NONE).collect(java.util.stream.Collectors.toUnmodifiableMap(kind -> ResourceLocation.parse(kind.id), kind -> kind));
    public static AdaptiveKind of(ItemStack stack) {
        return stack.isEmpty() ? NONE : BY_ID.getOrDefault(BuiltInRegistries.ITEM.getKey(stack.getItem()), NONE);
    }
    public double energyCapacity() {
        if (isCatalyzer()) return PowerUnit.FE.convertTo(PowerUnit.AE, CrystalCatalyzerRecipes.ENERGY_CAPACITY_FE);
        if (this == SIMULATION) return PowerUnit.FE.convertTo(PowerUnit.AE, SimulationRoomNative.CAPACITY_FE);
        return this == OVERLOAD ? PowerUnit.FE.convertTo(PowerUnit.AE, ((Number) NativeRecipes.staticCall(
                "com.moakiee.ae2lt.config.AE2LTCommonConfig", "overloadFactoryEnergyCapacity")).doubleValue()) : energy;
    }
    public double baseEnergyCapacity() {
        return this == TESLA ? PowerUnit.FE.convertTo(PowerUnit.AE, 16_000_000L) : energyCapacity();
    }
    public int itemLimit(ItemStack stack) { return this == SIMULATION ? SimulationRoomNative.SLOT_LIMIT : this == OVERLOAD ? 16384 : isFake() ? 512 : this == TESLA ? 1024 : Math.min(64, stack.getMaxStackSize()); }
    public boolean outputFluid() { return this == OVERLOAD || this == REACTION || isFake(); }
    public int tankX(int tank) { return tank == 1 ? 148 : this == ASSEMBLER ? 24 : 14; }
    public int inputX(int slot) { return this == SIMULATION ? 44 : this == TESLA ? 80 : inputs < 9 ? 51 : (this == ASSEMBLER ? 43 : 33) + 18 * (slot % 3); }
    public int inputY(int slot) { return this == TESLA ? 42 : this == CUTTER ? 49 : 31 + 18 * (inputs < 9 ? slot : slot / 3); }
}
