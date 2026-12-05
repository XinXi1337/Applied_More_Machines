package com.appliedmoremachines.structure;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.processing.RecipeMaterials;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public record StructureUnlockRecipe(int page, List<Cost> materials) implements Recipe<RecipeInput> {
    public record Cost(Item item, int count) {
        private static final Codec<Cost> CODEC = RecipeMaterials.STACK.comapFlatMap(stack ->
                stack.what() instanceof AEItemKey item ? DataResult.success(new Cost(item.getItem(), (int) stack.amount()))
                        : DataResult.error(() -> "Structure unlock only accepts items"),
                cost -> new GenericStack(AEItemKey.of(cost.item()), cost.count()));
    }

    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, AppliedMoreMachines.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, AppliedMoreMachines.MOD_ID);
    public static final java.util.function.Supplier<RecipeType<StructureUnlockRecipe>> TYPE = TYPES.register("unlock",
            () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, "unlock")));
    private static final java.util.function.Supplier<RecipeSerializer<StructureUnlockRecipe>> SERIALIZER =
            SERIALIZERS.register("unlock", Serializer::new);
    private static final Codec<Integer> PAGE = Codec.STRING.comapFlatMap(value -> switch (value) {
        case "001" -> DataResult.success(1);
        case "002" -> DataResult.success(2);
        case "003" -> DataResult.success(3);
        default -> DataResult.error(() -> "Use display page 001, 002 or 003");
    }, value -> "00" + value);
    private static final MapCodec<StructureUnlockRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            PAGE.fieldOf("page").forGetter(StructureUnlockRecipe::page),
            RecipeMaterials.listOrSingle(Cost.CODEC, 64).fieldOf("items").forGetter(StructureUnlockRecipe::materials)
    ).apply(i, StructureUnlockRecipe::new));

    public static void register(IEventBus bus) { TYPES.register(bus); SERIALIZERS.register(bus); }
    @Override public RecipeSerializer<?> getSerializer() { return SERIALIZER.get(); }
    @Override public RecipeType<?> getType() { return TYPE.get(); }
    @Override public boolean matches(RecipeInput input, Level level) { return false; }
    @Override public boolean canCraftInDimensions(int width, int height) { return false; }
    @Override public boolean isSpecial() { return true; }
    @Override public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) { return ItemStack.EMPTY; }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) { return ItemStack.EMPTY; }

    private static final class Serializer implements RecipeSerializer<StructureUnlockRecipe> {
        @Override public MapCodec<StructureUnlockRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, StructureUnlockRecipe> streamCodec() {
            return ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());
        }
    }
}
