package com.appliedmoremachines.integration.jei;

import appeng.core.definitions.AEItems;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@JeiPlugin
public final class CreativeCellJeiPlugin implements IModPlugin {
    static final RecipeType<ItemStack> TYPE = RecipeType.create("ae2mm", "creative_me_cell", ItemStack.class);

    @Override public ResourceLocation getPluginUid() { return ResourceLocation.parse("ae2mm:creative_me_cell_jei"); }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new CreativeCellJeiCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(TYPE, List.of(AEItems.CREATIVE_CELL.stack()));
    }
}
