package com.appliedmoremachines.sieve;

import com.appliedmoremachines.SieveMenu;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record SieveChoicesPacket(int containerId, List<ItemStack> choices, ItemStack selected) implements CustomPacketPayload {
    public static final int MAX_CHOICES = 4096;
    public static final Type<SieveChoicesPacket> TYPE = new Type<>(ResourceLocation.parse("ae2mm:sieve_choices"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SieveChoicesPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SieveChoicesPacket::containerId,
            ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_CHOICES)), SieveChoicesPacket::choices,
            ItemStack.OPTIONAL_STREAM_CODEC, SieveChoicesPacket::selected, SieveChoicesPacket::new);
    @Override public Type<SieveChoicesPacket> type() { return TYPE; }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) -> {
            if (context.player().containerMenu instanceof SieveMenu menu && menu.containerId == packet.containerId()) menu.receiveChoices(packet);
        });
    }
}