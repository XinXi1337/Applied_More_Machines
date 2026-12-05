package com.appliedmoremachines.processing;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import com.appliedmoremachines.adaptive.FakeTier;
import com.appliedmoremachines.factory.FactoryAmounts;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Machine-local recipe additions and exclusions by primary product. */
public record MachineProcessingRecipe(String machine, List<GenericStack> inputs, List<GenericStack> outputs,
        double energy, Optional<ResourceLocation> disabledProduct) implements Recipe<RecipeInput> {
    public static final String FACTORY = "factory", REACTOR = "reactor", WORLD = "world", FAKE = "fake", BEE_NEST = "bee_nest";
    private static final Map<String, ResourceLocation> MACHINES = Map.of(
            FACTORY, id("ae_factory_controller"), REACTOR, id("ae_reactors_controller"), WORLD, id("ae_world_interaction_machine"),
            FakeTier.FLAWED.id, id(FakeTier.FLAWED.id), FakeTier.PERFECT.id, id(FakeTier.PERFECT.id), FakeTier.REAL.id, id(FakeTier.REAL.id));
    public static final int MAX_ITEM_CAPACITY = Integer.MAX_VALUE / 64 * 64;
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, "ae2mm");
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "ae2mm");
    public static final DeferredHolder<RecipeType<?>, RecipeType<MachineProcessingRecipe>> TYPE =
            TYPES.register("processing", () -> RecipeType.simple(id("processing")));
    private static final Supplier<RecipeSerializer<MachineProcessingRecipe>> ADD =
            SERIALIZERS.register("processing", () -> new Serializer(Codecs.ADD));
    private static final Supplier<RecipeSerializer<MachineProcessingRecipe>> DISABLE =
            SERIALIZERS.register("disable", () -> new Serializer(Codecs.DISABLE));
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("ae2mm", path); }
    public static void register(IEventBus bus) { TYPES.register(bus); SERIALIZERS.register(bus); }
    public MachineProcessingRecipe { inputs = List.copyOf(inputs); outputs = List.copyOf(outputs); }
    public static ItemStack item(GenericStack stack) { return ((AEItemKey) stack.what()).toStack((int) stack.amount()); }
    public static Ingredient ingredient(GenericStack stack) {
        return net.neoforged.neoforge.common.crafting.DataComponentIngredient.of(true, item(stack).copyWithCount(1));
    }
    public List<Ingredient> itemInputs() {
        return inputs.stream().filter(s -> s.what() instanceof AEItemKey).map(MachineProcessingRecipe::ingredient).toList();
    }
    // Kept as neutral accessors so other machine catalogs do not need unrelated changes.
    public String operation() { return ""; }
    @Override public boolean matches(RecipeInput input, Level level) { return false; }
    @Override public boolean canCraftInDimensions(int width, int height) { return false; }
    @Override public boolean isSpecial() { return true; }
    @Override public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) { return ItemStack.EMPTY; }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) {
        return outputs.stream().filter(s -> s.what() instanceof AEItemKey).findFirst().map(MachineProcessingRecipe::item).orElse(ItemStack.EMPTY);
    }
    @Override public RecipeSerializer<?> getSerializer() { return (disabledProduct.isPresent() ? DISABLE : ADD).get(); }
    @Override public RecipeType<?> getType() { return TYPE.get(); }

    private DataResult<MachineProcessingRecipe> validate() {
        if (disabledProduct.isPresent()) return DataResult.success(this);
        if (!Double.isFinite(energy) || energy > Integer.MAX_VALUE || energy < 0 && energy != -1)
            return DataResult.error(() -> "Energy must be non-negative when specified");
        var stacks = java.util.stream.Stream.concat(inputs.stream(), outputs.stream()).toList();
        if (stacks.stream().anyMatch(s -> s.amount() <= 0 || s.amount() > Integer.MAX_VALUE
                || s.what() instanceof AEItemKey && s.what().getId().equals(ResourceLocation.parse("ae2:missing_content"))
                || !FACTORY.equals(machine) && !(s.what() instanceof AEItemKey || s.what() instanceof AEFluidKey)))
            return DataResult.error(() -> "Invalid quantity or unsupported material type");
        if (WORLD.equals(machine) && (outputs.size() > 3 || energy > 8_000_000 || energy >= 0 && energy != (int) energy
                || stacks.stream().anyMatch(s -> !(s.what() instanceof AEItemKey) || s.amount() > MAX_ITEM_CAPACITY)))
            return DataResult.error(() -> "The world interaction machine accepts items only, up to three products and integer AE");
        if (!List.of(FACTORY, REACTOR, WORLD).contains(machine)
                && (outputs.size() > 2 || inputs.stream().filter(s -> s.what() instanceof AEFluidKey).count() > 1
                || outputs.stream().filter(s -> s.what() instanceof AEFluidKey).count() > 1
                || outputs.stream().filter(s -> s.what() instanceof AEItemKey).count() > 1
                || stacks.stream().anyMatch(s -> s.amount() > (s.what() instanceof AEFluidKey ? 16_000 : MAX_ITEM_CAPACITY / 128))))
            return DataResult.error(() -> "Counterfeiting accepts one item product and at most one fluid on each side");
        try { FactoryAmounts.of(inputs); FactoryAmounts.of(outputs); }
        catch (ArithmeticException | IllegalArgumentException e) { return DataResult.error(() -> "Invalid material totals"); }
        return DataResult.success(this);
    }

    private static final class Codecs {
        private static final Codec<String> MACHINE = ResourceLocation.CODEC.comapFlatMap(target -> MACHINES.entrySet().stream()
                .filter(entry -> entry.getValue().equals(target)).map(Map.Entry::getKey).findFirst().map(DataResult::success)
                .orElseGet(() -> DataResult.error(() -> "This AE2MM machine does not support custom processing: " + target)), MACHINES::get);
        private static final Codec<List<GenericStack>> STACKS = RecipeMaterials.listOrSingle(RecipeMaterials.STACK, 9);
        private static final MapCodec<MachineProcessingRecipe> ADD = RecordCodecBuilder.<MachineProcessingRecipe>mapCodec(i -> i.group(
                MACHINE.fieldOf("machine").forGetter(MachineProcessingRecipe::machine),
                STACKS.fieldOf("input").forGetter(MachineProcessingRecipe::inputs),
                STACKS.fieldOf("output").forGetter(MachineProcessingRecipe::outputs),
                Codec.DOUBLE.optionalFieldOf("energy", -1.0).forGetter(MachineProcessingRecipe::energy)
        ).apply(i, (machine, inputs, outputs, energy) -> new MachineProcessingRecipe(machine, inputs, outputs, energy, Optional.empty())))
                .validate(MachineProcessingRecipe::validate);
        private static final MapCodec<MachineProcessingRecipe> DISABLE = RecordCodecBuilder.mapCodec(i -> i.group(
                MACHINE.fieldOf("machine").forGetter(MachineProcessingRecipe::machine),
                ResourceLocation.CODEC.fieldOf("output").forGetter(r -> r.disabledProduct().orElseThrow())
        ).apply(i, (machine, target) -> new MachineProcessingRecipe(machine, List.of(), List.of(), -1, Optional.of(target))));
    }

    private record Serializer(MapCodec<MachineProcessingRecipe> codec) implements RecipeSerializer<MachineProcessingRecipe> {
        @Override public StreamCodec<RegistryFriendlyByteBuf, MachineProcessingRecipe> streamCodec() {
            return ByteBufCodecs.fromCodecWithRegistries(codec.codec());
        }
    }
}
