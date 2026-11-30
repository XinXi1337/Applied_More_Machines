package com.appliedmoremachines.mixin;

import com.appliedmoremachines.processing.AltarCraftingFallback;
import com.google.gson.JsonElement;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(RecipeManager.class)
public abstract class AltarCraftingFallbackMixin {
    @Shadow @Final private HolderLookup.Provider registries;

    @WrapMethod(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V")
    private void ae2mm$selectAltarIngredient(Map<ResourceLocation, JsonElement> json, ResourceManager resources,
            ProfilerFiller profiler, Operation<Void> original) {
        original.call(json, resources, profiler);
        AltarCraftingFallback.apply((RecipeManager) (Object) this, registries);
    }
}
