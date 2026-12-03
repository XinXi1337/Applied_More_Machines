package com.appliedmoremachines.processing;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import com.appliedmoremachines.factory.FactoryAmounts;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Pack-scoped additions and exclusions. The owning machine, not the crafting grid, executes these. */
public record MachineProcessingRecipe(String machine, Optional<ResourceLocation> replaces,
        List<GenericStack> inputs, List<GenericStack> outputs, Optional<ResourceLocation> requires,
        double energy, int ticks, String operation, boolean energyOnly) implements Recipe<RecipeInput> {
    public static final String FACTORY = "factory", REACTOR = "reactor", WORLD = "world", FAKE = "fake";
    public static final String CORE = "core", ALTAR = "altar", ENERGIZING = "energizing", DISSOLUTION = "dissolution",
            FLUID_LASER = "fluid_laser", LATEX = "latex", BREWING = "brewing", RECONSTRUCTOR = "reconstructor", EMPOWERER = "empowerer";
    public static final String BEE_NEST = "bee_nest";
    private static final java.util.Set<String> NATIVE_OPERATIONS = java.util.Set.of("fishing", "grower", "enchanting",
            "adaptive/tesla", "adaptive/catalyzer", "adaptive/overload", "adaptive/simulation");
    private static final java.util.Set<String> ADAPTIVE_RECIPES = java.util.Set.of("adaptive/cutter", "adaptive/etcher", "adaptive/assembler", "adaptive/reaction");
    private static final java.util.Set<String> INSCRIBERS = java.util.Set.of("inscriber_x8", "inscriber_x64");
    private static final ResourceLocation MISSING_CONTENT = ResourceLocation.parse("ae2:missing_content");
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, "ae2mm");
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "ae2mm");
    public static final DeferredHolder<RecipeType<?>, RecipeType<MachineProcessingRecipe>> TYPE =
            TYPES.register("machine_processing", () -> new RecipeType<MachineProcessingRecipe>() {});
    private static final Supplier<RecipeSerializer<MachineProcessingRecipe>> SERIALIZER =
            SERIALIZERS.register("machine_processing", Serializer::new);

    public static void register(IEventBus bus) { TYPES.register(bus); SERIALIZERS.register(bus); }

    public MachineProcessingRecipe {
        inputs = List.copyOf(inputs);
        outputs = List.copyOf(outputs);
    }

    public boolean exclusionOnly() { return inputs.isEmpty() && outputs.isEmpty(); }
    MachineProcessingRecipe withEnergy(double fee) {
        return new MachineProcessingRecipe(machine, replaces, inputs, outputs, requires, fee, ticks, operation, energyOnly);
    }
    public static ItemStack item(GenericStack stack) { return ((AEItemKey) stack.what()).toStack((int) stack.amount()); }
    public static Ingredient ingredient(GenericStack stack) {
        return net.neoforged.neoforge.common.crafting.DataComponentIngredient.of(true, item(stack).copyWithCount(1));
    }
    public List<Ingredient> itemInputs() {
        return inputs.stream().filter(s -> s.what() instanceof AEItemKey).map(MachineProcessingRecipe::ingredient).toList();
    }
    @Override public boolean matches(RecipeInput input, Level level) { return false; }
    @Override public boolean canCraftInDimensions(int width, int height) { return false; }
    @Override public boolean isSpecial() { return true; }
    @Override public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) { return ItemStack.EMPTY; }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) {
        return outputs.stream().filter(s -> s.what() instanceof AEItemKey).findFirst()
                .map(s -> ((AEItemKey) s.what()).toStack((int) s.amount())).orElse(ItemStack.EMPTY);
    }
    @Override public RecipeSerializer<?> getSerializer() { return SERIALIZER.get(); }
    @Override public RecipeType<?> getType() { return TYPE.get(); }

    private DataResult<MachineProcessingRecipe> validate() {
        if (!List.of(FACTORY, REACTOR, WORLD, FAKE, CORE, ALTAR, ENERGIZING, DISSOLUTION, FLUID_LASER,
                LATEX, BREWING, RECONSTRUCTOR, EMPOWERER, BEE_NEST, "salvaging").contains(machine) && !NATIVE_OPERATIONS.contains(machine)
                && !ADAPTIVE_RECIPES.contains(machine) && !INSCRIBERS.contains(machine)) return DataResult.error(() -> "Unknown ae2mm machine: " + machine);
        if (!Double.isFinite(energy) || energy > Integer.MAX_VALUE || energy < -1 || energy < 0 && energy != -1)
            return DataResult.error(() -> "Invalid energy, use -1 for the default or a non-negative value");
        if (BEE_NEST.equals(machine) && energy > 256_000)
            return DataResult.error(() -> "Bee Nest recipe energy exceeds its 256,000 AE buffer");
        if (energyOnly) {
            if (!exclusionOnly() || replaces.isEmpty() || energy < 0 || ticks != 0 || requires.isPresent() || !operation.isEmpty()
                    || WORLD.equals(machine) && (energy > 8_000_000 || energy != (int) energy))
                return DataResult.error(() -> "energy_only requires a target and a valid fee, without changed ingredients or timing");
            return DataResult.success(this);
        }
        if (exclusionOnly()) return replaces.isPresent() && energy == -1 && ticks == 0 && requires.isEmpty() && operation.isEmpty()
                ? DataResult.success(this) : DataResult.error(() -> "An exclusion needs replaces only. Set energy_only to change the fee");
        if (NATIVE_OPERATIONS.contains(machine)) return DataResult.error(() -> "This operation allows only exclusion and energy_only rules");
        if (inputs.isEmpty() || outputs.isEmpty()) return DataResult.error(() -> "Both inputs and outputs are required");
        if (!FACTORY.equals(machine) && requires.isPresent()) return DataResult.error(() -> "requires is factory-only");
        if (FACTORY.equals(machine) && replaces.isPresent()) {
            String target = replaces.get().toString();
            String requiredPort = switch (target) {
                case "ae2mm:factory/fission_water", "ae2mm:factory/fission_sodium" -> "mekanismgenerators:fission_reactor_port";
                case "ae2mm:factory/sps" -> "mekanism:sps_port";
                default -> "";
            };
            if (!requiredPort.isEmpty() && requires.filter(ResourceLocation.parse(requiredPort)::equals).isEmpty())
                return DataResult.error(() -> "Replacing fission or SPS requires the corresponding port");
        }
        var stacks = java.util.stream.Stream.concat(inputs.stream(), outputs.stream());
        if (stacks.anyMatch(s -> s.amount() <= 0 || s.amount() > Integer.MAX_VALUE
                || s.what() instanceof AEItemKey item && item.getId().equals(MISSING_CONTENT)
                || !FACTORY.equals(machine) && !(s.what() instanceof AEItemKey || s.what() instanceof AEFluidKey)))
            return DataResult.error(() -> "Invalid quantity or unsupported material type");
        if (!WORLD.equals(machine) && ticks != 0)
            return DataResult.error(() -> "Unsupported timing or energy field for this machine");
        if (WORLD.equals(machine)) {
            if (!List.of("water", "lava", "anvil", "explosion").contains(operation)
                    || outputs.size() > 3 || energy > 8_000_000 || energy >= 0 && energy != (int) energy
                    || java.util.stream.Stream.concat(inputs.stream(), outputs.stream()).anyMatch(s -> !(s.what() instanceof AEItemKey)
                            || s.amount() > ((AEItemKey) s.what()).toStack().getMaxStackSize()))
                return DataResult.error(() -> "World processing requires water/lava/anvil/explosion, item stacks within slot limits and integer AE");
        } else if (FAKE.equals(machine)) {
            if (!List.of("flawed", "perfect", "real").contains(operation) || outputs.size() > 2
                    || inputs.stream().filter(s -> s.what() instanceof AEFluidKey).count() > 1
                    || outputs.stream().filter(s -> s.what() instanceof AEFluidKey).count() > 1
                    || outputs.stream().filter(s -> s.what() instanceof AEItemKey).count() > 1
                    || inputs.stream().anyMatch(s -> s.amount() > (s.what() instanceof AEFluidKey ? 16_000 : 4608))
                    || outputs.stream().anyMatch(s -> s.amount() > (s.what() instanceof AEFluidKey ? 16_000 : 512)))
                return DataResult.error(() -> "Counterfeiting requires a tier and at most one fluid per side and one item output");
        } else if (List.of(CORE, ALTAR, ENERGIZING, RECONSTRUCTOR, EMPOWERER, BREWING).contains(machine)) {
            int itemCount = switch (machine) {
                case RECONSTRUCTOR -> 1;
                case EMPOWERER -> 5;
                case BREWING -> inputs.size() <= 2 ? inputs.size() : -1;
                default -> inputs.size();
            };
            if (inputs.size() != itemCount || outputs.size() != 1
                    || java.util.stream.Stream.concat(inputs.stream(), outputs.stream()).anyMatch(s -> !(s.what() instanceof AEItemKey item)
                    || s.amount() > item.toStack().getMaxStackSize())
                    || !CORE.equals(machine) && inputs.stream().anyMatch(s -> s.amount() != 1)
                    || BREWING.equals(machine) && (outputs.getFirst().amount() != 1
                    || !(item(outputs.getFirst()).getItem() instanceof net.minecraft.world.item.PotionItem)
                    || !com.appliedmoremachines.brewing.BrewingRecipes.bottle(item(inputs.getFirst()))
                    || inputs.size() == 2 && com.appliedmoremachines.brewing.BrewingRecipes.bottle(item(inputs.get(1)))))
                return DataResult.error(() -> "Invalid item recipe for " + machine);
            if (!operation.isEmpty()) return DataResult.error(() -> "Unsupported operation for " + machine);
        } else if (BEE_NEST.equals(machine)) {
            if (!operation.isEmpty() || inputs.size() != 3 || outputs.size() != 1
                    || java.util.stream.Stream.concat(inputs.stream(), outputs.stream()).anyMatch(s -> !(s.what() instanceof AEItemKey item)
                    || s.amount() > item.toStack().getMaxStackSize()))
                return DataResult.error(() -> "Bee Nest processing requires three ordered item inputs and one item output");
        } else if (machine.equals("salvaging")) {
            if (!operation.isEmpty() || inputs.size() != 1 || inputs.getFirst().amount() != 1 || outputs.size() > 6
                    || java.util.stream.Stream.concat(inputs.stream(), outputs.stream()).anyMatch(s -> !(s.what() instanceof AEItemKey item)
                    || s.amount() > item.toStack().getMaxStackSize())) return DataResult.error(() -> "Invalid salvaging item recipe");
        } else if (INSCRIBERS.contains(machine)) {
            if (!List.of("inscribe", "press").contains(operation) || inputs.size() > 3 || outputs.size() != 1
                    || inputs.stream().anyMatch(s -> !(s.what() instanceof AEItemKey) || s.amount() != 1)
                    || !(outputs.getFirst().what() instanceof AEItemKey output)
                    || outputs.getFirst().amount() > output.toStack().getMaxStackSize())
                return DataResult.error(() -> "Inscribing needs a middle input, optional presses and a single item output");
        } else if (ADAPTIVE_RECIPES.contains(machine)) {
            long fluids = inputs.stream().filter(s -> s.what() instanceof AEFluidKey).count();
            long outputFluids = outputs.stream().filter(s -> s.what() instanceof AEFluidKey).count();
            int slots = switch (machine) { case "adaptive/cutter" -> 1; case "adaptive/etcher" -> 3; default -> 9; };
            if (!operation.isEmpty() || inputs.size() - fluids > slots || fluids > 1 || outputFluids > 1
                    || fluids > 0 && slots < 9 || outputFluids > 0 && !machine.equals("adaptive/reaction")
                    || outputs.size() - outputFluids > 1 || java.util.stream.Stream.concat(inputs.stream(), outputs.stream()).anyMatch(s ->
                    s.what() instanceof AEItemKey item ? s.amount() > item.toStack().getMaxStackSize() : s.amount() > 16_000))
                return DataResult.error(() -> "Invalid adaptive factory inputs or outputs for " + machine);
        } else if (List.of(DISSOLUTION, FLUID_LASER, LATEX).contains(machine)) {
            if (!validFluidRecipe()) return DataResult.error(() -> "Invalid item/fluid recipe for " + machine);
        } else if (!operation.isEmpty()) return DataResult.error(() -> "Unsupported operation for " + machine);
        try { FactoryAmounts.of(inputs); FactoryAmounts.of(outputs); }
        catch (ArithmeticException | IllegalArgumentException e) { return DataResult.error(() -> "Invalid material totals"); }
        return DataResult.success(this);
    }

    private boolean validFluidRecipe() {
        long itemIn = inputs.stream().filter(s -> s.what() instanceof AEItemKey).count();
        long fluidIn = inputs.size() - itemIn;
        long itemOut = outputs.stream().filter(s -> s.what() instanceof AEItemKey).count();
        long fluidOut = outputs.size() - itemOut;
        if (java.util.stream.Stream.concat(inputs.stream(), outputs.stream()).anyMatch(s -> s.what() instanceof AEItemKey item
                ? s.amount() > item.toStack().getMaxStackSize() : s.amount() > 64_000)) return false;
        return switch (machine) {
            case DISSOLUTION -> operation.isEmpty() && itemIn <= 8 && fluidIn <= 1 && itemOut <= 1 && fluidOut <= 1
                    && inputs.stream().filter(s -> s.what() instanceof AEItemKey).allMatch(s -> s.amount() == 1);
            case FLUID_LASER -> List.of("0", "1", "2").contains(operation) && itemIn == 1 && fluidIn == 0
                    && itemOut == 0 && fluidOut == 1 && inputs.getFirst().amount() == 1
                    && com.appliedmoremachines.laser.FluidLaserSlots.matches(
                            com.appliedmoremachines.laser.FluidLaserSlots.LENS + Integer.parseInt(operation),
                            inputs.getFirst().what().getId())
                    && outputs.getFirst().amount() <= 63_820;
            case LATEX -> operation.isEmpty() && itemIn == 1 && fluidIn == 0 && itemOut == 0 && fluidOut == 1
                    && inputs.getFirst().amount() == 1 && outputs.getFirst().what().equals(appeng.api.stacks.AEFluidKey.of(
                            net.minecraft.core.registries.BuiltInRegistries.FLUID.get(ResourceLocation.parse("industrialforegoing:latex"))))
                    || operation.equals("rubber") && itemIn == 0 && fluidIn == 2 && itemOut == 1 && fluidOut == 0
                    && inputs.stream().allMatch(s -> s.amount() <= 16_000)
                    && inputs.stream().anyMatch(s -> s.what().equals(AEFluidKey.of(net.minecraft.world.level.material.Fluids.WATER)))
                    && inputs.stream().anyMatch(s -> s.what().equals(AEFluidKey.of(net.minecraft.core.registries.BuiltInRegistries.FLUID
                            .get(ResourceLocation.parse("industrialforegoing:latex")))));
            default -> false;
        };
    }

    private static final class Serializer implements RecipeSerializer<MachineProcessingRecipe> {
        private static final Codec<List<GenericStack>> STACKS = GenericStack.CODEC.listOf(0, 9);
        private static final MapCodec<MachineProcessingRecipe> CODEC = RecordCodecBuilder.<MachineProcessingRecipe>mapCodec(i -> i.group(
                Codec.STRING.fieldOf("machine").forGetter(MachineProcessingRecipe::machine),
                ResourceLocation.CODEC.optionalFieldOf("replaces").forGetter(MachineProcessingRecipe::replaces),
                STACKS.optionalFieldOf("inputs", List.of()).forGetter(MachineProcessingRecipe::inputs),
                STACKS.optionalFieldOf("outputs", List.of()).forGetter(MachineProcessingRecipe::outputs),
                ResourceLocation.CODEC.optionalFieldOf("requires").forGetter(MachineProcessingRecipe::requires),
                Codec.DOUBLE.optionalFieldOf("energy", -1.0).forGetter(MachineProcessingRecipe::energy),
                Codec.intRange(0, 4800).optionalFieldOf("ticks", 0).forGetter(MachineProcessingRecipe::ticks),
                Codec.STRING.optionalFieldOf("operation", "").forGetter(MachineProcessingRecipe::operation),
                Codec.BOOL.optionalFieldOf("energy_only", false).forGetter(MachineProcessingRecipe::energyOnly)
        ).apply(i, MachineProcessingRecipe::new)).validate(MachineProcessingRecipe::validate);
        @Override public MapCodec<MachineProcessingRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, MachineProcessingRecipe> streamCodec() {
            return ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());
        }
    }
}
