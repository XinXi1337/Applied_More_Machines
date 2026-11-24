package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.client.AdaptiveCompactFactoryScreen;
import com.appliedmoremachines.client.ResearchJeiBridge;
import com.appliedmoremachines.adaptive.FakeRecipes;
import com.appliedmoremachines.adaptive.FakeTier;
import com.appliedmoremachines.adaptive.AdaptiveKind;
import mezz.jei.api.gui.builder.IClickableIngredientFactory;
import mezz.jei.api.runtime.IClickableIngredient;
import mezz.jei.api.runtime.IJeiRuntime;
import java.util.*;
import mezz.jei.api.*;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.*;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.recipe.*;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@JeiPlugin
public final class AdaptiveJeiPlugin implements IModPlugin {
    static final RecipeType<AdaptiveMachinesJeiCategory.Page> SUPPORTED_MACHINES = RecipeType.create(
            "ae2mm", "adaptive_supported_machines", AdaptiveMachinesJeiCategory.Page.class);
    public static final RecipeType<com.appliedmoremachines.adaptive.FakeRecipes.Entry> FAKE = RecipeType.create(
            "ae2mm", "fake", com.appliedmoremachines.adaptive.FakeRecipes.Entry.class);
    public static final RecipeType<FakeRecipes.Entry> FLAWED_FAKE = RecipeType.create("ae2mm", "flawed_fake", FakeRecipes.Entry.class);
    public static final RecipeType<FakeRecipes.Entry> REAL = RecipeType.create("ae2mm", "real", FakeRecipes.Entry.class);
    public static RecipeType<FakeRecipes.Entry> fakeType(FakeTier tier) {
        return switch(tier) { case FLAWED -> FLAWED_FAKE; case PERFECT -> FAKE; case REAL -> REAL; };
    }
    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new AdaptiveMachinesJeiCategory(registration.getJeiHelpers().getGuiHelper()));
        for(var tier:FakeTier.values())registration.addRecipeCategories(new FakeJeiCategory(registration.getJeiHelpers().getGuiHelper(),tier));
    }
    @Override public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(SUPPORTED_MACHINES, AdaptiveMachinesJeiCategory.pages());
        var client = net.minecraft.client.Minecraft.getInstance();
        var level = client == null ? null : client.level;
        for(var tier:FakeTier.values())registration.addRecipes(fakeType(tier),FakeRecipes.available(level, tier));
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(com.appliedmoremachines.ModBlocks.AE_ADAPTIVE_COMPACT_FACTORY.get(), SUPPORTED_MACHINES);
        for(var tier:FakeTier.values()){
            registration.addRecipeCatalyst(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("ae2mm",tier.id)),fakeType(tier));
            registration.addRecipeCatalyst(com.appliedmoremachines.ModBlocks.AE_ADAPTIVE_COMPACT_FACTORY.get(),fakeType(tier));
        }
    }
    @Override public ResourceLocation getPluginUid(){return ResourceLocation.parse("ae2mm:adaptive_native_recipes");}
    @Override public void onRuntimeAvailable(IJeiRuntime runtime){
        ResearchJeiBridge.bind(stacks->{
            var bookmarks=runtime.getBookmarkManager();
            for(var stack:stacks)runtime.getIngredientManager().createTypedIngredient(VanillaTypes.ITEM_STACK,stack.copy(),false)
                    .ifPresent(ingredient->{if(!bookmarks.contains(ingredient))bookmarks.add(ingredient);});
        });
    }
    @Override public void onRuntimeUnavailable(){ResearchJeiBridge.bind(null);}
    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration){
        registration.addGuiContainerHandler(AdaptiveCompactFactoryScreen.class,new IGuiContainerHandler<AdaptiveCompactFactoryScreen>(){
            @Override public Optional<? extends IClickableIngredient<?>> getClickableIngredientUnderMouse(
                    IClickableIngredientFactory factory,AdaptiveCompactFactoryScreen screen,double x,double y){
                var catalyst = screen.catalyzerIngredientAt(x, y);
                if (!catalyst.isEmpty()) {
                    int index = screen.catalyzerIndexAt(x, y);
                    var area = screen.catalyzerIngredientArea(index);
                    return factory.createBuilder(catalyst).buildWithArea(area.getX(), area.getY(), area.getWidth(), area.getHeight());
                }
                var stack=screen.researchIngredientAt(x,y);
                if(stack.isEmpty())return Optional.empty();
                int index=screen.researchIndexAt(x,y);
                return factory.createBuilder(stack).buildWithArea(screen.getGuiLeft()+AdaptiveCompactFactoryScreen.RESEARCH_X+index%3*18,
                        screen.getGuiTop()+AdaptiveCompactFactoryScreen.RESEARCH_Y+index/3*18,16,16);
            }
            @Override public Collection<IGuiClickableArea> getGuiClickableAreas(AdaptiveCompactFactoryScreen screen,double x,double y){
                if(!screen.isRecipeAreaAvailable())return List.of();
                return List.of(new IGuiClickableArea(){
                    @Override public Rect2i getArea(){return screen.recipeArea();}
                    @Override public void getTooltip(ITooltipBuilder tooltip){tooltip.add(Component.translatable("gui.ae2mm.show_recipes"));}
                    @Override public void onClick(IFocusFactory factory,IRecipesGui gui){
                        var item=BuiltInRegistries.ITEM.get(ResourceLocation.parse(screen.nativeMachineId()));
                        var tier=AdaptiveKind.of(new ItemStack(item)).fakeTier();
                        if(tier!=null){gui.showTypes(List.of(fakeType(tier)));return;}
                        gui.show(List.of(factory.createFocus(RecipeIngredientRole.CATALYST,VanillaTypes.ITEM_STACK,new ItemStack(item))));
                    }
                });
            }
        });
    }
}
