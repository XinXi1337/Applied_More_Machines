package com.appliedmoremachines.occultism;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record MysticMaterialBookmarks(List<ItemStack> stacks) implements CustomPacketPayload {
    public static final Type<MysticMaterialBookmarks> TYPE = new Type<>(ResourceLocation.parse("ae2mm:mystic_material_bookmarks"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MysticMaterialBookmarks> CODEC = StreamCodec.composite(
            ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(512)), MysticMaterialBookmarks::stacks, MysticMaterialBookmarks::new);
    private static Consumer<List<ItemStack>> client = ignored -> {};

    public MysticMaterialBookmarks { stacks = List.copyOf(stacks); }

    @Override public Type<MysticMaterialBookmarks> type() { return TYPE; }
    public static void bindClient(Consumer<List<ItemStack>> action) { client = action; }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) -> client.accept(packet.stacks()));
    }
}
