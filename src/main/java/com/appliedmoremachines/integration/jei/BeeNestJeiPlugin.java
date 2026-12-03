package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.client.BeeNestScreen;
import com.appliedmoremachines.beenest.BeeNestRecipes;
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
public final class BeeNestJeiPlugin implements IModPlugin, IGuiContainerHandler<BeeNestScreen>, IGuiClickableArea {
    public static final RecipeType<BeeNestRecipes.Entry> TYPE = RecipeType.create(
            "ae2mm", "ae_bee_nest", BeeNestRecipes.Entry.class);

    @Override public ResourceLocation getPluginUid() { return ResourceLocation.parse("ae2mm:bee_nest_jei"); }
    private static boolean available() { return ModBlocks.AE_BEE_NEST != null; }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        if (available()) registration.addRecipeCategories(new BeeNestJeiCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        if (available()) registration.addRecipes(TYPE, BeeNestRecipes.all(Minecraft.getInstance().level));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if (available()) registration.addRecipeCatalyst(ModBlocks.AE_BEE_NEST.get(), TYPE);
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if (available()) registration.addGuiContainerHandler(BeeNestScreen.class, this);
    }

    @Override public Collection<IGuiClickableArea> getGuiClickableAreas(BeeNestScreen screen, double x, double y) {
        return screen.isRecipeAreaAvailable() ? List.of(this) : List.of();
    }

    @Override public Rect2i getArea() {
        return new Rect2i(BeeNestScreen.PROGRESS_X, BeeNestScreen.PROGRESS_Y,
                BeeNestScreen.PROGRESS_WIDTH, BeeNestScreen.PROGRESS_HEIGHT);
    }

    @Override public void getTooltip(ITooltipBuilder tooltip) { tooltip.add(Component.translatable("gui.ae2mm.show_recipes")); }

    @Override public void onClick(IFocusFactory focuses, IRecipesGui recipes) { recipes.showTypes(List.of(TYPE)); }
}
