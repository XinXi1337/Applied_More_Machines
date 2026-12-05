package com.appliedmoremachines.tower;

import appeng.api.stacks.GenericStack;
import com.appliedmoremachines.ImmersiveTowerMenu;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record TowerTaskDisplay(int containerId, String recipe, int copies, List<GenericStack> outputs) implements CustomPacketPayload {
    public static final int OUTPUT_LIMIT = 128;
    public static final Type<TowerTaskDisplay> TYPE = new Type<>(ResourceLocation.parse("ae2mm:immersive_tower_task"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TowerTaskDisplay> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TowerTaskDisplay::containerId,
            ByteBufCodecs.STRING_UTF8, TowerTaskDisplay::recipe,
            ByteBufCodecs.VAR_INT, TowerTaskDisplay::copies,
            GenericStack.STREAM_CODEC.apply(ByteBufCodecs.list(OUTPUT_LIMIT)), TowerTaskDisplay::outputs,
            TowerTaskDisplay::new);

    public TowerTaskDisplay { outputs = List.copyOf(outputs); }
    @Override public Type<TowerTaskDisplay> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) -> {
            if (context.player().containerMenu instanceof ImmersiveTowerMenu menu && menu.containerId == packet.containerId()) {
                menu.receiveTask(packet);
            }
        });
    }
}
