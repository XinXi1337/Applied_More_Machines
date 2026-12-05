package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.hammer.HammerRecipes;
import com.appliedmoremachines.client.SieveScreen;
import com.appliedmoremachines.sieve.SieveRecipes;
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
public final class SieveJeiPlugin implements IModPlugin, IGuiContainerHandler<SieveScreen>, IGuiClickableArea {
    public static final RecipeType<SieveJeiCategory.Page> TYPE = RecipeType.create(
            "ae2mm", "ae_sieve", SieveJeiCategory.Page.class);

    public static final RecipeType<HammerRecipes.Entry> HAMMER = RecipeType.create("ae2mm", "ae_hammer", HammerRecipes.Entry.class);
    private final IGuiClickableArea hammerArea = new IGuiClickableArea() {
        @Override public Rect2i getArea() { return SieveJeiPlugin.this.getArea(); }
        @Override public void getTooltip(ITooltipBuilder tooltip) { SieveJeiPlugin.this.getTooltip(tooltip); }
        @Override public void onClick(IFocusFactory focuses, IRecipesGui recipes) { recipes.showTypes(List.of(HAMMER)); }
    };

    @Override public ResourceLocation getPluginUid() { return ResourceLocation.parse("ae2mm:sieve_jei"); }
    private static boolean available() { return ModBlocks.AE_SIEVE != null; }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        if (ModBlocks.AE_HAMMER != null) registration.addRecipeCategories(new HammerJeiCategory(registration.getJeiHelpers().getGuiHelper()));
        if (available()) registration.addRecipeCategories(new SieveJeiCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        if (ModBlocks.AE_HAMMER != null) registration.addRecipes(HAMMER, HammerRecipes.get(Minecraft.getInstance().level).entries());
        if (available()) registration.addRecipes(TYPE, SieveJeiCategory.pages(SieveRecipes.get(Minecraft.getInstance().level).display()));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if (ModBlocks.AE_HAMMER != null) registration.addRecipeCatalyst(ModBlocks.AE_HAMMER.get(), HAMMER);
        if (available()) registration.addRecipeCatalyst(ModBlocks.AE_SIEVE.get(), TYPE);
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if (available()) registration.addGuiContainerHandler(SieveScreen.class, this);
    }

    @Override public Collection<IGuiClickableArea> getGuiClickableAreas(SieveScreen screen, double x, double y) {
        return screen.isRecipeAreaAvailable() ? List.of(screen.getMenu().isHammer() ? hammerArea : this) : List.of();
    }

    @Override public Rect2i getArea() {
        return new Rect2i(SieveScreen.PROGRESS_X, SieveScreen.PROGRESS_Y,
                SieveScreen.PROGRESS_WIDTH, SieveScreen.PROGRESS_HEIGHT);
    }

    @Override public void getTooltip(ITooltipBuilder tooltip) { tooltip.add(Component.translatable("gui.ae2mm.show_recipes")); }

    @Override public void onClick(IFocusFactory focuses, IRecipesGui recipes) { recipes.showTypes(List.of(TYPE)); }
}
