package com.appliedmoremachines.processing;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class FixedBindingRecipe extends ShapelessRecipe {
    private static final ResourceLocation GUIDE = ResourceLocation.parse("ae2:guide");
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "ae2mm");
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER =
            SERIALIZERS.register("fixed_binding", Serializer::new);

    public static void register(IEventBus bus) { SERIALIZERS.register(bus); }

    private FixedBindingRecipe(ShapelessRecipe base) {
        super(base.getGroup(), base.category(), base.getResultItem(null), base.getIngredients());
    }

    @Override public RecipeSerializer<?> getSerializer() { return SERIALIZER.get(); }

    @Override public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        var remaining = super.getRemainingItems(input);
        for (int i = 0; i < input.size(); i++) {
            var stack = input.getItem(i);
            if (!stack.isEmpty() && GUIDE.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
                remaining.set(i, stack.copyWithCount(1));
            }
        }
        return remaining;
    }

    public static final class Serializer implements RecipeSerializer<FixedBindingRecipe> {
        private static final ShapelessRecipe.Serializer BASE = new ShapelessRecipe.Serializer();
        @Override public MapCodec<FixedBindingRecipe> codec() {
            return BASE.codec().xmap(FixedBindingRecipe::new, recipe -> recipe);
        }
        @Override public StreamCodec<RegistryFriendlyByteBuf, FixedBindingRecipe> streamCodec() {
            return BASE.streamCodec().map(FixedBindingRecipe::new, recipe -> recipe);
        }
    }
}
