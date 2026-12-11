package com.appliedmoremachines.quests;

import dev.ftb.mods.ftbquests.events.ClaimRewardEvent;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

final class FtbRewardCompat {
    private static final MethodHandle CLAIM = claimHandle();
    private static final boolean HAS_PRE_EVENT = hasEvent("Pre");
    private static final boolean HAS_GRANT_ITEM_EVENT = hasEvent("GrantItem");

    private FtbRewardCompat() {}

    static boolean ready(TeamData data, UUID recipient, Reward reward) {
        return !data.isLocked() && !data.isRewardBlocked(reward) && !data.isRewardClaimed(recipient, reward);
    }

    static boolean allowClaim(Reward reward, ServerPlayer player) {
        return player == null || !HAS_PRE_EVENT || PreEvent.allows(reward, player);
    }

    static boolean allowItem(ServerPlayer player, UUID recipient, ServerLevel level, BlockEntity machine, ItemStack stack) {
        return !HAS_GRANT_ITEM_EVENT || GrantItemEvent.allows(player, recipient, level, machine, stack);
    }

    static boolean apply(Reward reward, ServerPlayer player) {
        try {
            return (boolean) CLAIM.invokeExact(reward, player, false);
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Could not invoke the FTB reward", failure);
        }
    }

    private static MethodHandle claimHandle() {
        var lookup = MethodHandles.publicLookup();
        var result = MethodType.methodType(boolean.class, ServerPlayer.class, boolean.class);
        try {
            try {
                return lookup.findVirtual(Reward.class, "claim", result);
            } catch (NoSuchMethodException legacy) {
                var claim = lookup.findVirtual(Reward.class, "claim", result.changeReturnType(void.class));
                // 旧版原生领奖按调用正常返回处理，没有可检查的返回值
                return MethodHandles.filterReturnValue(claim, MethodHandles.constant(boolean.class, true));
            }
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Unsupported FTB Quests reward API", failure);
        }
    }

    private static boolean hasEvent(String name) {
        try {
            Class.forName("dev.ftb.mods.ftbquests.events.ClaimRewardEvent$" + name, false, Reward.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException legacy) {
            return false;
        }
    }

    private static final class PreEvent {
        private static boolean allows(Reward reward, ServerPlayer player) {
            return !ClaimRewardEvent.Pre.EVENT.invoker().onClaim(reward, player).isFalse();
        }
    }

    private static final class GrantItemEvent {
        private static boolean allows(ServerPlayer player, UUID recipient, ServerLevel level, BlockEntity machine, ItemStack stack) {
            return !ClaimRewardEvent.GrantItem.EVENT.invoker().onClaimItem(player, recipient, level, machine, stack).isFalse();
        }
    }
}
