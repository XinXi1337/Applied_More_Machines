package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.world.WorldRecipes;
import com.appliedmoremachines.client.WorldInteractionScreen;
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

/** The screen stays independent of the optional JEI API. */
@JeiPlugin
public final class WorldInteractionJeiPlugin implements IModPlugin, IGuiContainerHandler<WorldInteractionScreen>, IGuiClickableArea {
    public static final RecipeType<WorldRecipes.Entry> TYPE = RecipeType.create(
            AppliedMoreMachines.MOD_ID, "ae_world_interaction_machine", WorldRecipes.Entry.class);

    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, "world_interaction_jei");
    }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new WorldInteractionJeiCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        var level = Minecraft.getInstance().level;
        if (level != null) registration.addRecipes(TYPE, WorldRecipes.forJei(level));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(ModBlocks.AE_WORLD_INTERACTION_MACHINE.get(), TYPE);
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(WorldInteractionScreen.class, this);
    }

    @Override public Collection<IGuiClickableArea> getGuiClickableAreas(WorldInteractionScreen screen, double mouseX, double mouseY) {
        return screen.isRecipeAreaAvailable() ? List.of(this) : List.of();
    }

    @Override public Rect2i getArea() {
        return new Rect2i(WorldInteractionScreen.PROGRESS_X, WorldInteractionScreen.PROGRESS_Y,
                WorldInteractionScreen.PROGRESS_WIDTH, WorldInteractionScreen.PROGRESS_HEIGHT);
    }

    @Override public void getTooltip(ITooltipBuilder tooltip) {
        tooltip.add(Component.translatable("gui.ae2mm.show_recipes"));
    }

    @Override public void onClick(IFocusFactory focuses, IRecipesGui recipes) {
        recipes.showTypes(List.of(TYPE));
    }
}
