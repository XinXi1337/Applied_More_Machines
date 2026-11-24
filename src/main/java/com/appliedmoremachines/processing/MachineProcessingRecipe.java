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
        double energy, int ticks, String operation) implements Recipe<RecipeInput> {
    public static final String FACTORY = "factory", REACTOR = "reactor", WORLD = "world", FAKE = "fake";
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
        if (!List.of(FACTORY, REACTOR, WORLD, FAKE).contains(machine)) return DataResult.error(() -> "Unknown ae2mm machine: " + machine);
        if (exclusionOnly()) return replaces.isPresent() ? DataResult.success(this) : DataResult.error(() -> "An exclusion needs replaces");
        if (inputs.isEmpty() || outputs.isEmpty()) return DataResult.error(() -> "Both inputs and outputs are required");
        if (!Double.isFinite(energy) || energy > Integer.MAX_VALUE || energy < -1 || energy < 0 && energy != -1)
            return DataResult.error(() -> "Invalid energy, use -1 for the default or a non-negative value");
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
        if (!WORLD.equals(machine) && ticks != 0 || REACTOR.equals(machine) && energy != -1)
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
        } else if (!operation.isEmpty()) return DataResult.error(() -> "operation is only used by world and fake processing");
        try { FactoryAmounts.of(inputs); FactoryAmounts.of(outputs); }
        catch (ArithmeticException | IllegalArgumentException e) { return DataResult.error(() -> "Invalid material totals"); }
        return DataResult.success(this);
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
                Codec.STRING.optionalFieldOf("operation", "").forGetter(MachineProcessingRecipe::operation)
        ).apply(i, MachineProcessingRecipe::new)).validate(MachineProcessingRecipe::validate);
        @Override public MapCodec<MachineProcessingRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, MachineProcessingRecipe> streamCodec() {
            return ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());
        }
    }
}
