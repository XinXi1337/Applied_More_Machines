package com.appliedmoremachines.factory;

import appeng.api.stacks.AEKey;
import com.appliedmoremachines.FactoryControllerMenu;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record FactoryUpgradeFeedback(int containerId, boolean missingPatterns, List<AEKey> materials)
        implements CustomPacketPayload {
    public static final Type<FactoryUpgradeFeedback> TYPE = new Type<>(ResourceLocation.parse("ae2mm:factory_upgrade_feedback"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FactoryUpgradeFeedback> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FactoryUpgradeFeedback::containerId,
            ByteBufCodecs.BOOL, FactoryUpgradeFeedback::missingPatterns,
            AEKey.STREAM_CODEC.apply(ByteBufCodecs.list()), FactoryUpgradeFeedback::materials,
            FactoryUpgradeFeedback::new);

    public FactoryUpgradeFeedback {
        materials = List.copyOf(materials);
    }

    @Override public Type<FactoryUpgradeFeedback> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) -> {
            if (context.player().containerMenu instanceof FactoryControllerMenu menu && menu.containerId == packet.containerId()) {
                menu.receiveUpgradeFeedback(packet);
            }
        });
    }
}
