package com.appliedmoremachines.protection;

import com.appliedmoremachines.AppliedMoreMachines;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Only server verdicts cross the wire; no client inventory guesses or client-side machine index. */
public final class ProtectionNetwork {
    private record Active(boolean enabled, ResourceLocation dimension) {}
    private static final Map<ServerPlayer, Active> ENABLED = new WeakHashMap<>();
    private static final Map<ServerPlayer, Long> LAST_QUERY = new WeakHashMap<>();
    private static Consumer<State> clientState = ignored -> {};
    private static Consumer<Reply> clientReply = ignored -> {};
    private ProtectionNetwork() {}
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, path));
    }
    public record State(boolean enabled) implements CustomPacketPayload {
        public static final Type<State> TYPE = ProtectionNetwork.type("protection_state");
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of(
                (buf, value) -> buf.writeBoolean(value.enabled), buf -> new State(buf.readBoolean()));
        @Override public Type<State> type() { return TYPE; }
    }
    public record Query(int sequence, ResourceLocation dimension, BlockPos pos) implements CustomPacketPayload {
        public static final Type<Query> TYPE = ProtectionNetwork.type("protection_query");
        public static final StreamCodec<FriendlyByteBuf, Query> CODEC = StreamCodec.of(
                (buf, value) -> { buf.writeVarInt(value.sequence); buf.writeResourceLocation(value.dimension); buf.writeBlockPos(value.pos); },
                buf -> new Query(buf.readVarInt(), buf.readResourceLocation(), buf.readBlockPos()));
        @Override public Type<Query> type() { return TYPE; }
    }
    public record Reply(int sequence, ResourceLocation dimension, BlockPos pos, boolean enabled, boolean denied) implements CustomPacketPayload {
        public static final Type<Reply> TYPE = ProtectionNetwork.type("protection_reply");
        public static final StreamCodec<FriendlyByteBuf, Reply> CODEC = StreamCodec.of(
                (buf, value) -> { buf.writeVarInt(value.sequence); buf.writeResourceLocation(value.dimension); buf.writeBlockPos(value.pos);
                    buf.writeBoolean(value.enabled); buf.writeBoolean(value.denied); },
                buf -> new Reply(buf.readVarInt(), buf.readResourceLocation(), buf.readBlockPos(), buf.readBoolean(), buf.readBoolean()));
        @Override public Type<Reply> type() { return TYPE; }
    }
    public static void bindClient(Consumer<State> state, Consumer<Reply> reply) {
        clientState = state; clientReply = reply;
    }
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1"); // MAIN is the default, including integrated servers.
        registrar.playToClient(State.TYPE, State.CODEC, (packet, context) -> clientState.accept(packet));
        registrar.playToClient(Reply.TYPE, Reply.CODEC, (packet, context) -> clientReply.accept(packet));
        registrar.playToServer(Query.TYPE, Query.CODEC, ProtectionNetwork::query);
    }
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        boolean enabled = ProtectionService.hasProtection(player);
        var current = new Active(enabled, player.serverLevel().dimension().location());
        var previous = ENABLED.put(player, current);
        if (!current.equals(previous)) PacketDistributor.sendToPlayer(player, new State(enabled));
    }
    public static Reply evaluate(ServerPlayer player, Query query) {
        boolean enabled = ProtectionService.hasProtection(player);
        boolean denied = enabled && player.serverLevel().dimension().location().equals(query.dimension)
                && ProtectionService.shouldProtect(player, query.pos);
        return new Reply(query.sequence, query.dimension, query.pos, enabled, denied);
    }
    private static void query(Query query, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        long now = player.serverLevel().getGameTime();
        var previous = LAST_QUERY.put(player, now);
        if (previous != null && previous == now) return; // At most one inventory scan per player tick.
        context.reply(evaluate(player, query));
    }
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) { ENABLED.remove(player); LAST_QUERY.remove(player); }
    }
    public static void stopped(ServerStoppedEvent event) { ENABLED.clear(); LAST_QUERY.clear(); }
}
