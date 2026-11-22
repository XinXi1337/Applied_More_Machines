package com.appliedmoremachines.adaptive;

import com.appliedmoremachines.AdaptiveCompactFactoryMenu;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record CatalyzerSelectionPacket(int containerId, List<ItemStack> choices) implements CustomPacketPayload {
    public static final Type<CatalyzerSelectionPacket> TYPE = new Type<>(ResourceLocation.parse("ae2mm:catalyzer_choices"));
    public static final int MAX_CHOICES = 4096;
    public static final StreamCodec<RegistryFriendlyByteBuf, CatalyzerSelectionPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CatalyzerSelectionPacket::containerId,
            ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_CHOICES)), CatalyzerSelectionPacket::choices,
            CatalyzerSelectionPacket::new);

    @Override public Type<CatalyzerSelectionPacket> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) -> {
            if (context.player().containerMenu instanceof AdaptiveCompactFactoryMenu menu && menu.containerId == packet.containerId())
                menu.receiveCatalyzerChoices(packet.choices());
        });
    }
}
