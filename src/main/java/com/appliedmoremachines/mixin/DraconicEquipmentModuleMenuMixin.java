package com.appliedmoremachines.mixin;

import com.appliedmoremachines.integration.DraconicEquipmentState;
import com.brandon3055.draconicevolution.api.capability.ModuleHost;
import com.brandon3055.draconicevolution.init.ItemData;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.brandon3055.draconicevolution.inventory.ModularItemMenu", remap = false)
public abstract class DraconicEquipmentModuleMenuMixin {
    @Shadow private Player player;
    @Shadow public ItemStack hostStack;
    @Shadow private UUID hostIdentity;
    @Unique private Item amm$awaitingIdentityFor;

    @WrapOperation(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lcom/brandon3055/brandonscore/inventory/PlayerSlot;)V",
            at = @At(value = "INVOKE", target = "Lcom/brandon3055/draconicevolution/api/capability/IdentityProvider;resolveDuplicateIdentities(Ljava/util/stream/Stream;Lnet/minecraft/core/HolderLookup$Provider;)V"))
    private void amm$onlyCheckSavedIdentities(Stream<ItemStack> stacks, HolderLookup.Provider registries, Operation<Void> original) {
        original.call(stacks.filter(DraconicEquipmentState::hasSavedIdentity), registries);
    }

    @WrapOperation(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lcom/brandon3055/brandonscore/inventory/PlayerSlot;)V",
            at = @At(value = "INVOKE", target = "Lcom/brandon3055/draconicevolution/api/capability/ModuleHost;getIdentity()Ljava/util/UUID;"))
    private UUID amm$activateModuleMenuSelection(ModuleHost host, Operation<UUID> original) {
        UUID identity = original.call(host);
        if (!player.level().isClientSide) DraconicEquipmentState.persistSelection(host, identity);
        else if (!DraconicEquipmentState.hasSavedIdentity(hostStack)) amm$awaitingIdentityFor = hostStack.getItem();
        return identity;
    }

    @Inject(method = {"initializeContents", "setItem"}, at = @At("RETURN"))
    private void amm$useSyncedModuleIdentity(CallbackInfo ci) {
        if (amm$awaitingIdentityFor != null && hostStack.is(amm$awaitingIdentityFor)) {
            UUID synced = hostStack.get(ItemData.PROVIDER_IDENTITY);
            if (synced != null) {
                hostIdentity = synced;
                amm$awaitingIdentityFor = null;
            }
        }
    }
}
