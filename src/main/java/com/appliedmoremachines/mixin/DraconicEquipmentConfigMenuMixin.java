package com.appliedmoremachines.mixin;

import com.appliedmoremachines.integration.DraconicEquipmentState;
import com.brandon3055.brandonscore.inventory.PlayerSlot;
import com.brandon3055.draconicevolution.api.capability.PropertyProvider;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.brandon3055.draconicevolution.inventory.ConfigurableItemMenu", remap = false)
public abstract class DraconicEquipmentConfigMenuMixin {
    @WrapOperation(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lcom/brandon3055/brandonscore/inventory/PlayerSlot;)V",
            at = @At(value = "INVOKE", target = "Lcom/brandon3055/draconicevolution/api/capability/IdentityProvider;resolveDuplicateIdentities(Ljava/util/stream/Stream;Lnet/minecraft/core/HolderLookup$Provider;)V"))
    private void amm$onlyCheckSavedIdentities(Stream<ItemStack> stacks, HolderLookup.Provider registries, Operation<Void> original) {
        original.call(stacks.filter(DraconicEquipmentState::hasSavedIdentity), registries);
    }

    @WrapOperation(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lcom/brandon3055/brandonscore/inventory/PlayerSlot;)V",
            at = @At(value = "INVOKE", target = "Lcom/brandon3055/brandonscore/inventory/PlayerSlot;getStackInSlot(Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/item/ItemStack;", ordinal = 0))
    private ItemStack amm$activateInitialSelection(PlayerSlot slot, Player player, Operation<ItemStack> original) {
        ItemStack stack = original.call(slot, player);
        return player.level().isClientSide ? stack : DraconicEquipmentState.activateSelection(stack);
    }

    @WrapOperation(method = "clicked", at = @At(value = "INVOKE", target = "Lcom/brandon3055/draconicevolution/api/capability/PropertyProvider;getIdentity()Ljava/util/UUID;"))
    private UUID amm$activateClickedSelection(PropertyProvider provider, Operation<UUID> original,
            int index, int button, ClickType type, Player player) {
        UUID identity = original.call(provider);
        if (!player.level().isClientSide) DraconicEquipmentState.persistSelection(provider, identity);
        return identity;
    }
}
