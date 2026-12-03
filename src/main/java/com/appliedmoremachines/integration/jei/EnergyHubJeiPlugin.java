package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.client.EnergyHubCardScreen;
import com.appliedmoremachines.client.EnergyHubScreen;
import com.appliedmoremachines.client.EnergyHubThumbnail;
import com.appliedmoremachines.structure.EnergyHubFormation;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.builder.IClickableIngredientFactory;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IClickableIngredient;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

@JeiPlugin
public final class EnergyHubJeiPlugin implements IModPlugin {
    static final ResourceLocation ID = ResourceLocation.parse("ae2mm:ae_energy_hub");
    static final RecipeType<MysticProjectionJeiRecipe> TYPE = new RecipeType<>(ID, MysticProjectionJeiRecipe.class);
    private static final HubIcon ICON = new HubIcon();

    @Override public ResourceLocation getPluginUid() { return ResourceLocation.parse("ae2mm:energy_hub_jei"); }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new MysticProjectionJeiCategory(true, ICON));
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(TYPE, List.of(MysticProjectionJeiRecipe.create(EnergyHubFormation.definition())));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(TYPE, ingredients -> {
            ingredients.addItemStack(ModBlocks.AE_MULTIBLOCK_DISPLAY_ITEM.get().getDefaultInstance());
            if (ingredients instanceof IRecipeSlotBuilder slot) slot.setCustomRenderer(VanillaTypes.ITEM_STACK, ICON);
        });
    }

    private static final class HubIcon implements IDrawable, IIngredientRenderer<ItemStack> {
        @Override public int getWidth() { return 16; }
        @Override public int getHeight() { return 16; }
        @Override public void draw(GuiGraphics graphics, int x, int y) {
            EnergyHubThumbnail.draw(graphics, x, y + 2, 16, 11);
        }
        @Override public void render(GuiGraphics graphics, ItemStack stack) { draw(graphics, 0, 0); }
        @Override public List<Component> getTooltip(ItemStack stack, TooltipFlag flag) {
            return List.of(Component.translatable("gui.ae2mm.energy_hub.title"));
        }
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(EnergyHubCardScreen.class, new IGuiContainerHandler<EnergyHubCardScreen>() {
            @Override public Optional<? extends IClickableIngredient<?>> getClickableIngredientUnderMouse(
                    IClickableIngredientFactory factory, EnergyHubCardScreen screen, double x, double y) {
                var stack = screen.cardIngredientAt(x, y);
                if (stack.isEmpty()) return Optional.empty();
                var area = screen.cardIngredientArea(screen.cardIndexAt(x, y));
                return factory.createBuilder(stack).buildWithArea(area.getX(), area.getY(), area.getWidth(), area.getHeight());
            }
        });
        registration.addGuiContainerHandler(EnergyHubScreen.class, new IGuiContainerHandler<EnergyHubScreen>() {
            @Override public Optional<? extends IClickableIngredient<?>> getClickableIngredientUnderMouse(
                    IClickableIngredientFactory factory, EnergyHubScreen screen, double x, double y) {
                var ingredient = screen.generatorIngredientAt(x, y);
                if (ingredient == null) return Optional.empty();
                return factory.createBuilder(ingredient.stack()).buildWithArea(ingredient.x(), ingredient.y(), 18, 18);
            }
        });
    }
}
