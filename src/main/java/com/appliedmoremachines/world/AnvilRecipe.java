package com.appliedmoremachines.world;

import com.appliedmoremachines.processing.RecipeMaterials;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.List;
import java.util.function.Supplier;

public record AnvilRecipe(List<Ingredient> ingredients, List<Ingredient> catalysts, ItemStack result) implements Recipe<RecipeInput> {
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, "ae2mm");
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "ae2mm");
    private static final Supplier<RecipeType<AnvilRecipe>> TYPE = TYPES.register("anvil", () -> new RecipeType<AnvilRecipe>() {});
    private static final Supplier<RecipeSerializer<AnvilRecipe>> SERIALIZER = SERIALIZERS.register("anvil", Serializer::new);
    public static void register(IEventBus bus) { TYPES.register(bus); SERIALIZERS.register(bus); }
    public boolean matches(RecipeInput in, Level level) { return WorldRecipes.matchAnvil(this, in); }
    public ItemStack assemble(RecipeInput in, HolderLookup.Provider lookup) { return result.copy(); }
    public ItemStack getResultItem(HolderLookup.Provider lookup) { return result; }
    public boolean canCraftInDimensions(int w, int h) { return false; }
    public boolean isSpecial() { return true; }
    public RecipeType<?> getType() { return TYPE.get(); }
    public RecipeSerializer<?> getSerializer() { return SERIALIZER.get(); }
    static final class Serializer implements RecipeSerializer<AnvilRecipe> {
        static final MapCodec<AnvilRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                RecipeMaterials.listOrSingle(Ingredient.CODEC_NONEMPTY, 9).fieldOf("input").forGetter(AnvilRecipe::ingredients),
                Ingredient.CODEC_NONEMPTY.listOf(0, 9).optionalFieldOf("keep", List.of()).forGetter(AnvilRecipe::catalysts),
                ItemStack.CODEC.fieldOf("output").forGetter(AnvilRecipe::result)).apply(i, AnvilRecipe::new));
        public MapCodec<AnvilRecipe> codec() { return CODEC; }
        public StreamCodec<RegistryFriendlyByteBuf, AnvilRecipe> streamCodec() { return ByteBufCodecs.fromCodecWithRegistries(CODEC.codec()); }
    }
}
