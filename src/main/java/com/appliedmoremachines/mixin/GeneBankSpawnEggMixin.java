package com.appliedmoremachines.mixin;

import com.appliedmoremachines.genebank.ProductiveGeneBank;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SpawnEggItem.class)
public abstract class GeneBankSpawnEggMixin {
    @WrapOperation(method = "spawnOffspringFromSpawnEgg", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntityWithPassengers(Lnet/minecraft/world/entity/Entity;)V"))
    private void ae2mm$restoreOffspringGenes(ServerLevel world, Entity entity, Operation<Void> original,
            Player player, net.minecraft.world.entity.Mob parent, EntityType<?> type, ServerLevel level, Vec3 pos, ItemStack egg) {
        if (entity instanceof Bee bee && ModList.get().isLoaded("productivebees")
                && egg.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean(ProductiveGeneBank.EGG_MARK))
            ProductiveGeneBank.restoreOffspringGenes(egg, bee);
        original.call(world, entity);
    }
}
