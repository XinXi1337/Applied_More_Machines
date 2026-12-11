package com.appliedmoremachines.world;

import java.util.function.IntConsumer;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record WorldModulationPacket(int weather) implements CustomPacketPayload {
    private static final Type<WorldModulationPacket> TYPE = new Type<>(ResourceLocation.parse("ae2mm:world_modulation"));
    private static IntConsumer receiver = ignored -> {};

    @Override public Type<WorldModulationPacket> type() { return TYPE; }
    public static void bindClient(IntConsumer callback) { receiver = callback; }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, StreamCodec.composite(ByteBufCodecs.VAR_INT,
                WorldModulationPacket::weather, WorldModulationPacket::new), (packet, context) -> receiver.accept(packet.weather));
    }
}
