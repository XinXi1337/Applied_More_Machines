package com.appliedmoremachines.power;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import com.appliedmoremachines.factory.FactoryRecipes;
import com.appliedmoremachines.integration.FactoryChemicalKeys;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;

public enum EnergyHubGenerators {
    HEAT(List.of(model("mekanismgenerators:heat_generator", 75, 48, Mode.HEAT, Fuel.LAVA))),
    LARGE_HEAT(List.of(model("mekmm:large_heat_generator", 1_200_000, 11_250, Mode.HEAT, Fuel.LAVA))),
    WIND(wind()),
    LARGE_WIND(List.of(model("mekmm:large_wind_generator", 0, 3_750_000, Mode.WIND))),
    SOLAR(List.of(model("mekanismgenerators:solar_generator", 0, 65, Mode.SUN))),
    ADVANCED_SOLAR(List.of(model("mekanismgenerators:advanced_solar_generator", 0, 390, Mode.SUN))),
    GAS(List.of(model("mekanismgenerators:gas_burning_generator", 72_192, 0, Mode.ALWAYS, Fuel.ETHENE))),
    LARGE_GAS(List.of(model("mekmm:large_gas_burning_generator", 9_240_576, 0, Mode.ALWAYS, Fuel.ETHENE))),
    // Keep the legacy slot index and saved driver name reserved.
    SOLAR_HEAT(List.of()),
    FURNATOR(powah("furnator", Fuel.COAL, false)),
    MAGMATOR(powah("magmator", Fuel.LAVA, false)),
    THERMO(powah("thermo_generator", Fuel.WATER, true)),
    STIRLING(List.of(model("enderio:stirling_generator", 40, 0, Mode.ALWAYS, Fuel.COAL))),
    INFINITY(List.of(model("enderio_evolution:basic_infinity_generator", 20, 0, Mode.ALWAYS, Fuel.INFINITY),
            model("enderio_evolution:crystalline_infinity_generator", 200, 0, Mode.ALWAYS, Fuel.INFINITY),
            model("enderio_evolution:stellar_infinity_generator", 1500, 0, Mode.ALWAYS, Fuel.INFINITY))),
    SINGULARITY(appgen(true)),
    FLUX(appgen(false)),
    DYSON_EJECTOR(List.of(model("dysoncubeproject:em_railejector_controller", 0, 0, Mode.SUN, Fuel.SAIL_PACKAGE, Fuel.BEAM_PACKAGE))),
    DYSON_RECEIVER(List.of(model("dysoncubeproject:ray_receiver_controller", 0, 0, Mode.SUN))),
    TURBINE(List.of(model("mekanismgenerators:turbine_valve", 53_490_000, 0, Mode.ALWAYS, Fuel.STEAM)),
            List.of(part("mekanismgenerators:turbine_casing", 192), part("mekanismgenerators:turbine_valve", 2),
                    part("mekanismgenerators:turbine_vent", 345), part("mekanismgenerators:rotational_complex", 1),
                    part("mekanismgenerators:turbine_rotor", 14), part("mekanismgenerators:turbine_blade", 28),
                    part("mekanism:pressure_disperser", 224), part("mekanismgenerators:electromagnetic_coil", 7),
                    part("mekanismgenerators:saturating_condenser", 173), part("mekanism:structural_glass", 1063))),
    FUSION(List.of(model("mekanismgenerators:fusion_reactor_controller", 200_000_000, 0, Mode.ALWAYS, Fuel.FUSION_FUEL)),
            List.of(part("mekanismgenerators:fusion_reactor_controller", 1), part("mekanismgenerators:fusion_reactor_frame", 36),
                    part("mekanismgenerators:fusion_reactor_port", 2), part("mekanismgenerators:laser_focus_matrix", 1),
                    part("mekanismgenerators:reactor_glass", 26))),
    ARTIFICIAL_SUN(List.of(model("mekanismsun:artificial_sun_port", 81_920_000_000_000L, 0, Mode.ALWAYS, Fuel.HYDROGEN)),
            List.of(part("mekanismsun:artificial_sun_casing", 60), part("mekanismsun:artificial_sun_port", 1),
                    part("mekanism:structural_glass", 125)));

    public static final int LIMIT = 8;
    public static final List<EnergyHubGenerators> ALL = List.of(values());
    public int limit() { return limit(false); }
    public int limit(boolean stacked) {
        if (this == DYSON_EJECTOR) return EnergyHubDyson.EJECTORS;
        if (this == DYSON_RECEIVER) return EnergyHubDyson.RECEIVERS;
        return assembled() || !stacked ? 1 : LIMIT;
    }
    public static int installedStackCapacity(ItemStack stack) {
        return ALL.stream().filter(family -> !family.assembled() && family.match(stack) != null)
                .findFirst().map(family -> family.limit(true)).orElseGet(stack::getMaxStackSize);
    }
    public boolean dyson() { return this == DYSON_EJECTOR || this == DYSON_RECEIVER; }
    public int fuelCopies(int installedCount, int limit) {
        return assembled() || dyson() ? 1 : Math.min(limit, installedCount);
    }
    public static boolean completeDyson(net.minecraft.world.Container storage) {
        var launchers = storage.getItem(DYSON_EJECTOR.ordinal());
        var receivers = storage.getItem(DYSON_RECEIVER.ordinal());
        return DYSON_EJECTOR.match(launchers) != null && launchers.getCount() >= EnergyHubDyson.EJECTORS
                && DYSON_RECEIVER.match(receivers) != null && receivers.getCount() >= EnergyHubDyson.RECEIVERS;
    }
    public enum Mode { ALWAYS, SUN, WIND, HEAT, THERMO }
    public enum Fuel {
        LAVA(1000), WATER(1000), ETHENE(1000), COAL(1), INFINITY(1), SINGULARITY(1), SAIL_PACKAGE(4), BEAM_PACKAGE(1),
        STEAM(10_000_000), FUSION_FUEL(200_000), HYDROGEN(1_000_000);
        public final long amount;
        public long amountFor(int count) { return amount * count; }
        public boolean measuredInBuckets() {
            return switch (this) {
                case LAVA, WATER, ETHENE, STEAM, FUSION_FUEL, HYDROGEN -> true;
                default -> false;
            };
        }
        Fuel(long amount) { this.amount = amount; }
        public AEKey key() {
            return switch (this) {
                case LAVA -> AEFluidKey.of(Fluids.LAVA);
                case WATER -> AEFluidKey.of(Fluids.WATER);
                case COAL -> AEItemKey.of(Items.COAL);
                case INFINITY -> itemKey("enderio:grains_of_infinity");
                case SINGULARITY -> itemKey("ae2:singularity");
                case SAIL_PACKAGE -> itemKey("dysoncubeproject:solar_sail_package");
                case BEAM_PACKAGE -> itemKey("dysoncubeproject:beam_package");
                case ETHENE -> chemicalKey("mekanism:ethene");
                case STEAM -> chemicalKey("mekanism:steam");
                case FUSION_FUEL -> chemicalKey("mekanismgenerators:fusion_fuel");
                case HYDROGEN -> chemicalKey("mekanism:hydrogen");
            };
        }
    }

    public static AEKey heliumKey() { return chemicalKey("mekanismsun:helium"); }

    private static AEKey chemicalKey(String id) {
        return FactoryRecipes.chemicalsAvailable() ? Chemical.key(ResourceLocation.parse(id)) : null;
    }

    private static final class Chemical {
        static AEKey key(ResourceLocation id) {
            var registry = mekanism.api.MekanismAPI.CHEMICAL_REGISTRY;
            return registry.getOptional(id).map(chemical -> FactoryChemicalKeys.key(
                    new mekanism.api.chemical.ChemicalStack(registry.wrapAsHolder(chemical), 1))).orElse(null);
        }
    }

    public record Model(ResourceLocation id, long active, long passive, Mode mode, List<Fuel> fuels) {
        public Item item() { return BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR); }
        public boolean usesFuel() { return !fuels.isEmpty(); }
    }

    private final List<Model> models;
    private final List<Part> parts;
    public record Part(ResourceLocation id, long amount) {
        public Item item() { return BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR); }
    }
    private static Part part(String id, long amount) { return new Part(ResourceLocation.parse(id), amount); }
    EnergyHubGenerators(List<Model> models) { this(models, List.of()); }
    EnergyHubGenerators(List<Model> models, List<Part> parts) { this.models = models; this.parts = parts; }
    public boolean assembled() { return !parts.isEmpty(); }
    public List<Part> parts() { return parts; }
    public Map<AEItemKey, Long> assemblyBill() {
        var bill = new LinkedHashMap<AEItemKey, Long>();
        for (var part : parts) {
            var item = part.item();
            if (item == Items.AIR) return Map.of();
            bill.put(AEItemKey.of(item), part.amount());
        }
        return bill;
    }
    public List<Model> available() {
        if (assembled() && parts.stream().anyMatch(p -> p.item() == Items.AIR)) return List.of();
        return models.stream().filter(m -> m.item() != Items.AIR).toList();
    }
    public Model installedModel(ItemStack stack, int assemblies) {
        return assembled() ? (assemblies & 1 << ordinal()) != 0 ? available().stream().findFirst().orElse(null) : null : match(stack);
    }
    public Model match(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return models.stream().filter(m -> m.id().equals(id)).findFirst().orElse(null);
    }

    private static AEKey itemKey(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).map(AEItemKey::of).orElse(null);
    }

    private static Model model(String id, long active, long passive, Mode mode, Fuel... fuel) {
        return new Model(ResourceLocation.parse(id), active, passive, mode, List.of(fuel));
    }

    private static List<Model> wind() {
        var result = new ArrayList<Model>();
        result.add(model("mekanismgenerators:wind_generator", 0, 480, Mode.WIND));
        for (int multiplier : new int[]{2, 8, 32, 128, 512, 2048, 8192, 32768, 131072, 532480})
            result.add(model("compactmekanismmachines:compressed_wind_generator_x" + multiplier, 0, 480L * multiplier, Mode.WIND));
        return List.copyOf(result);
    }

    private static List<Model> powah(String name, Fuel fuel, boolean thermo) {
        var result = new ArrayList<Model>();
        var names = new String[]{"starter", "basic", "hardened", "blazing", "niotic", "spirited", "nitro"};
        long[] rates = thermo ? new long[]{20, 60, 100, 200, 400, 800, 2000} : new long[]{20, 80, 200, 800, 2000, 8000, 40000};
        for (int i = 0; i < names.length; i++)
            result.add(model("powah:" + name + "_" + names[i], thermo ? rates[i] * 28 / 10 : rates[i],
                    0, thermo ? Mode.THERMO : Mode.ALWAYS, fuel));
        return List.copyOf(result);
    }

    private static List<Model> appgen(boolean singularity) {
        var result = new ArrayList<Model>();
        long rate = singularity ? 100 : 20;
        for (String tier : List.of("1k", "4k", "16k", "64k", "256k", "1m", "4m", "16m", "64m", "256m")) {
            result.add(singularity ? model("appgen:singularity_generator_" + tier, rate, 0, Mode.ALWAYS, Fuel.SINGULARITY)
                    : model("appgen:flux_generator_" + tier, 0, rate, Mode.ALWAYS));
            rate *= 4;
        }
        return List.copyOf(result);
    }
}
