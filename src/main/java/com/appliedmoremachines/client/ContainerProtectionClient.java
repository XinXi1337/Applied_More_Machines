package com.appliedmoremachines.client;

import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.protection.ProtectionNetwork;
import com.appliedmoremachines.protection.ProtectionPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = AppliedMoreMachines.MOD_ID, value = Dist.CLIENT)
public final class ContainerProtectionClient {
    private static final ProtectionPreview PREVIEW = new ProtectionPreview();
    private static ClientLevel level;
    private static BlockState observedState;
    private static ProtectionPreview.Target pendingClick;
    private static Direction pendingFace;
    private static long ticks;
    private ContainerProtectionClient() {}
    public static void state(ProtectionNetwork.State state) {
        if (PREVIEW.enabled() != state.enabled()) pendingClick = null;
        PREVIEW.enabled(state.enabled());
    }
    private static ProtectionPreview.Target target(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.screen != null || mc.player.isSpectator()
                || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        // The server inventory reader also requires a block entity. No contents are guessed here.
        if (!mc.level.getBlockState(hit.getBlockPos()).hasBlockEntity()) return null;
        return new ProtectionPreview.Target(mc.level.dimension().location(), hit.getBlockPos().immutable());
    }
    private static ProtectionPreview.Target observe(Minecraft mc) {
        if (level != mc.level) { level = mc.level; observedState = null; pendingClick = null; PREVIEW.clearTarget(); }
        var current = target(mc);
        var state = current == null ? null : mc.level.getBlockState(current.pos());
        if (observedState != state) { PREVIEW.clearTarget(); observedState = state; }
        if (pendingClick != null && !pendingClick.equals(current)) pendingClick = null;
        var query = PREVIEW.observe(current, ticks);
        if (query != null) PacketDistributor.sendToServer(query);
        return current;
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Pre event) { ticks++; observe(Minecraft.getInstance()); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void attack(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isCanceled() || !event.isAttack() || !PREVIEW.enabled()) return;
        var mc = Minecraft.getInstance();
        var current = observe(mc);
        if (current == null || !PREVIEW.blocks(current, ticks)) return;
        event.setCanceled(true);
        // NeoForge's canceled hold-input branch still emits hit particles if shouldSwingHand is true.
        // Swing explicitly, suppress that branch, and stop the prediction/progress state itself.
        event.setSwingHand(false);
        mc.gameMode.stopDestroyBlock();
        mc.level.destroyBlockProgress(mc.player.getId(), current.pos(), -1);
        mc.player.swing(InteractionHand.MAIN_HAND);
        if (PREVIEW.needsVerdict(ticks)) {
            pendingClick = current;
            pendingFace = ((BlockHitResult)mc.hitResult).getDirection();
        }
    }
    public static void reply(ProtectionNetwork.Reply reply) {
        var mc = Minecraft.getInstance();
        var current = observe(mc);
        if (!PREVIEW.accept(reply, ticks)) return;
        if (current == null || !current.dimension().equals(reply.dimension()) || !current.pos().equals(reply.pos())) return;
        if (reply.denied()) {
            pendingClick = null;
            mc.gameMode.stopDestroyBlock();
            mc.level.destroyBlockProgress(mc.player.getId(), current.pos(), -1);
        } else if (current.equals(pendingClick)) {
            var face = pendingFace; pendingClick = null;
            if (!mc.player.isUsingItem()) {
                mc.gameMode.startDestroyBlock(current.pos(), face);
                if (!mc.options.keyAttack.isDown()) mc.gameMode.stopDestroyBlock();
            }
        }
    }
    private static void reset() { PREVIEW.reset(); level = null; observedState = null; pendingClick = null; }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { reset(); }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) { if (event.getLevel() == level) reset(); }
}
