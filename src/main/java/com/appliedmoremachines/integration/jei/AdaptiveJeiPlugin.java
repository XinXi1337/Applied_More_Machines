package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.client.AdaptiveCompactFactoryScreen;
import java.util.*;
import mezz.jei.api.*;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.*;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.recipe.*;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@JeiPlugin
public final class AdaptiveJeiPlugin implements IModPlugin {
    @Override public ResourceLocation getPluginUid(){return ResourceLocation.parse("applied_more_machines:adaptive_native_recipes");}
    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration){
        registration.addGuiContainerHandler(AdaptiveCompactFactoryScreen.class,new IGuiContainerHandler<AdaptiveCompactFactoryScreen>(){
            @Override public Collection<IGuiClickableArea> getGuiClickableAreas(AdaptiveCompactFactoryScreen screen,double x,double y){
                if(!screen.isRecipeAreaAvailable())return List.of();
                return List.of(new IGuiClickableArea(){
                    @Override public Rect2i getArea(){return new Rect2i(screen.recipeX(),48,24,18);}
                    @Override public void getTooltip(ITooltipBuilder tooltip){tooltip.add(Component.translatable("gui.applied_more_machines.show_recipes"));}
                    @Override public void onClick(IFocusFactory factory,IRecipesGui gui){
                        var item=BuiltInRegistries.ITEM.get(ResourceLocation.parse(screen.nativeMachineId()));
                        gui.show(List.of(factory.createFocus(RecipeIngredientRole.CATALYST,VanillaTypes.ITEM_STACK,new ItemStack(item))));
                    }
                });
            }
        });
    }
}
