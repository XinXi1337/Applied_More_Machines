package com.appliedmoremachines.processing;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import com.appliedmoremachines.integration.FactoryChemicalKeys;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.fml.ModList;

/** Uses normal item and fluid stacks, with a short string form for quantities outside stack limits. */
public final class RecipeMaterials {
    private record ItemValue(Item item, int count, DataComponentPatch components) {
        private static final Codec<ItemValue> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("id").forGetter(ItemValue::item),
                Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("count", 1).forGetter(ItemValue::count),
                DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(ItemValue::components)
        ).apply(i, ItemValue::new));
    }

    private static final java.util.regex.Pattern QUANTITY = java.util.regex.Pattern.compile("^(?:(\\d+)_)?(.+)$");
    public static final Codec<Optional<ResourceLocation>> OPTIONAL_ID = Codec.STRING.comapFlatMap(
            s -> s.isEmpty() ? DataResult.success(Optional.empty()) : ResourceLocation.read(s).map(Optional::of),
            id -> id.map(ResourceLocation::toString).orElse(""));
    public static final Codec<GenericStack> STACK = Codec.either(Codec.STRING, Codec.either(FluidStack.CODEC, ItemValue.CODEC))
            .comapFlatMap(value -> value.map(RecipeMaterials::parse, stack -> stack.map(
                    fluid -> valid(AEFluidKey.of(fluid), fluid.getAmount()), item -> valid(item.item() == Items.AIR ? null :
                            AEItemKey.of(new ItemStack(item.item().builtInRegistryHolder(), 1, item.components())), item.count()))),
                    RecipeMaterials::encode);

    private RecipeMaterials() {}

    public static <T> Codec<List<T>> listOrSingle(Codec<T> contents, int max) {
        return Codec.either(contents.listOf(1, max), contents).xmap(v -> v.map(list -> list, List::of), Either::left);
    }

    private static DataResult<GenericStack> parse(String value) {
        var matcher = QUANTITY.matcher(value.strip());
        if (!matcher.matches()) return DataResult.error(() -> "Expected an item ID or a quantity such as '4_minecraft:iron_ingot'");
        int count;
        try { count = matcher.group(1) == null ? 1 : Integer.parseInt(matcher.group(1)); }
        catch (NumberFormatException ex) { return DataResult.error(() -> "Recipe quantity is out of range: " + value); }
        String token = matcher.group(2);
        String kind = token.startsWith("fluid:") ? "fluid:" : token.startsWith("chemical:") ? "chemical:" : "";
        return ResourceLocation.read(token.substring(kind.length())).flatMap(id -> {
            AEKey key = switch (kind) {
                case "fluid:" -> BuiltInRegistries.FLUID.getOptional(id).filter(f -> f != Fluids.EMPTY).map(AEFluidKey::of).orElse(null);
                case "chemical:" -> ModList.get() != null && ModList.get().isLoaded("mekanism") && ModList.get().isLoaded("appmek")
                        ? FactoryChemicalKeys.key(id) : null;
                default -> BuiltInRegistries.ITEM.getOptional(id).filter(item -> item != Items.AIR).map(AEItemKey::of).orElse(null);
            };
            return key == null ? DataResult.error(() -> "Unknown recipe material: " + token) : valid(key, count);
        });
    }

    private static DataResult<GenericStack> valid(AEKey key, int count) {
        return key == null || count < 1 ? DataResult.error(() -> "Recipe materials must be nonempty and have a positive quantity")
                : DataResult.success(new GenericStack(key, count));
    }

    private static Either<String, Either<FluidStack, ItemValue>> encode(GenericStack stack) {
        if (stack.what() instanceof AEItemKey item)
            return Either.right(Either.right(new ItemValue(item.getItem(), (int) stack.amount(), item.toStack().getComponentsPatch())));
        if (stack.what() instanceof AEFluidKey fluid) return Either.right(Either.left(fluid.toStack((int) stack.amount())));
        return Either.left(stack.amount() + "_chemical:" + stack.what().getId());
    }
}
