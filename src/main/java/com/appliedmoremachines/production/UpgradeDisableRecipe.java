package com.appliedmoremachines.production;

import com.appliedmoremachines.processing.RecipeMaterials;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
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
import net.neoforged.neoforge.registries.DeferredRegister;

public record UpgradeDisableRecipe(String machine, List<ResourceLocation> cards) implements Recipe<RecipeInput> {
    private static final ResourceLocation ID = ResourceLocation.parse("ae2mm:upgrade_disable");
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, "ae2mm");
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "ae2mm");
    public static final net.neoforged.neoforge.registries.DeferredHolder<RecipeType<?>, RecipeType<UpgradeDisableRecipe>> TYPE = TYPES.register("upgrade_disable", () -> RecipeType.<UpgradeDisableRecipe>simple(ID));
    private static final java.util.function.Supplier<RecipeSerializer<UpgradeDisableRecipe>> SERIALIZER = SERIALIZERS.register("upgrade_disable", Serializer::new);
    private static final MapCodec<UpgradeDisableRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("machine").forGetter(UpgradeDisableRecipe::machine),
            RecipeMaterials.listOrSingle(ResourceLocation.CODEC, 256).fieldOf("cards").forGetter(UpgradeDisableRecipe::cards)
    ).apply(i, UpgradeDisableRecipe::new));

    public static void register(IEventBus bus) { TYPES.register(bus); SERIALIZERS.register(bus); }
    @Override public RecipeSerializer<?> getSerializer() { return SERIALIZER.get(); }
    @Override public RecipeType<?> getType() { return TYPE.get(); }
    @Override public boolean matches(RecipeInput input, Level level) { return false; }
    @Override public boolean canCraftInDimensions(int width, int height) { return false; }
    @Override public boolean isSpecial() { return true; }
    @Override public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) { return ItemStack.EMPTY; }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) { return ItemStack.EMPTY; }

    private static final class Serializer implements RecipeSerializer<UpgradeDisableRecipe> {
        @Override public MapCodec<UpgradeDisableRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, UpgradeDisableRecipe> streamCodec() {
            return ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());
        }
    }
}
