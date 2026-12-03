package com.appliedmoremachines.power;

import com.appliedmoremachines.EnergyHubCardMenu;
import com.appliedmoremachines.EnergyHubMenu;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record EnergyHubCardFeedback(int containerId, List<Component> lines, boolean success) implements CustomPacketPayload {
    private static final Type<EnergyHubCardFeedback> TYPE = new Type<>(ResourceLocation.parse("ae2mm:energy_hub_card_feedback"));
    private static final StreamCodec<RegistryFriendlyByteBuf, EnergyHubCardFeedback> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, EnergyHubCardFeedback::containerId,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(128)), EnergyHubCardFeedback::lines,
            ByteBufCodecs.BOOL, EnergyHubCardFeedback::success, EnergyHubCardFeedback::new);

    @Override public Type<EnergyHubCardFeedback> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) -> {
            if (context.player().containerMenu instanceof EnergyHubCardMenu menu && menu.containerId == packet.containerId())
                menu.receive(packet.lines(), packet.success());
            else if (context.player().containerMenu instanceof EnergyHubMenu menu && menu.upgrade() && menu.containerId == packet.containerId())
                menu.receive(packet.lines(), packet.success());
        });
    }
}
