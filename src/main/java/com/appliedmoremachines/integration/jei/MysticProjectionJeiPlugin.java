package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.AppliedMoreMachines;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.resources.ResourceLocation;

@JeiPlugin
public final class MysticProjectionJeiPlugin implements IModPlugin {
    static final ResourceLocation STRUCTURE_ID = ResourceLocation.fromNamespaceAndPath(
            AppliedMoreMachines.MOD_ID, "ae_mystic_projection_factory");
    static final RecipeType<MysticProjectionJeiRecipe> TYPE = new RecipeType<>(STRUCTURE_ID, MysticProjectionJeiRecipe.class);

    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, "mystic_projection_jei");
    }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new MysticProjectionJeiCategory());
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(TYPE, List.of(MysticProjectionJeiRecipe.create()));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        MysticPlatformIcon.register(registration, TYPE);
    }
}
