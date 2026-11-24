package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.client.ReconstructorScreen;
import com.appliedmoremachines.reconstructor.ReconstructorRecipes;
import java.util.Collection;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.recipe.IFocusFactory;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

@JeiPlugin
public final class ReconstructorJeiPlugin implements IModPlugin, IGuiContainerHandler<ReconstructorScreen>, IGuiClickableArea {
    public static final RecipeType<ReconstructorRecipes.Display> TYPE = RecipeType.create(
            "ae2mm", "ae_atomic_reconstructor", ReconstructorRecipes.Display.class);

    @Override public ResourceLocation getPluginUid() { return ResourceLocation.parse("ae2mm:reconstructor_jei"); }
    private static boolean available() { return ModBlocks.AE_ATOMIC_RECONSTRUCTOR != null; }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        if (available()) registration.addRecipeCategories(new ReconstructorJeiCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        if (available()) registration.addRecipes(TYPE, ReconstructorRecipes.forJei(Minecraft.getInstance().level));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if (available()) registration.addRecipeCatalyst(ModBlocks.AE_ATOMIC_RECONSTRUCTOR.get(), TYPE);
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if (available()) registration.addGuiContainerHandler(ReconstructorScreen.class, this);
    }

    @Override public Collection<IGuiClickableArea> getGuiClickableAreas(ReconstructorScreen screen, double x, double y) {
        return screen.isRecipeAreaAvailable() ? List.of(this) : List.of();
    }

    @Override public Rect2i getArea() {
        return new Rect2i(ReconstructorScreen.PROGRESS_X, ReconstructorScreen.PROGRESS_Y,
                ReconstructorScreen.PROGRESS_WIDTH, ReconstructorScreen.PROGRESS_HEIGHT);
    }

    @Override public void getTooltip(ITooltipBuilder tooltip) { tooltip.add(Component.translatable("gui.ae2mm.show_recipes")); }

    @Override public void onClick(IFocusFactory focuses, IRecipesGui recipes) { recipes.showTypes(List.of(TYPE)); }
}
