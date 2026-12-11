package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.ColliderRecipes;
import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.ParticleColliderMenu;
import com.appliedmoremachines.client.FactoryProgressMask;
import com.appliedmoremachines.client.ParticleColliderScreen;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.ITickTimer;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import static com.appliedmoremachines.client.ParticleColliderScreen.*;

@JeiPlugin
public final class ColliderJeiPlugin implements IModPlugin {
    static final RecipeType<ColliderRecipes.Entry> TYPE = RecipeType.create("ae2mm", "ae_particle_collider", ColliderRecipes.Entry.class);

    @Override public ResourceLocation getPluginUid() { return ResourceLocation.parse("ae2mm:collider_jei"); }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        if (ModBlocks.AE_PARTICLE_COLLIDER != null) registration.addRecipeCategories(new Category(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        if (ModBlocks.AE_PARTICLE_COLLIDER != null) registration.addRecipes(TYPE, ColliderRecipes.get(Minecraft.getInstance().level));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if (ModBlocks.AE_PARTICLE_COLLIDER != null) registration.addRecipeCatalyst(ModBlocks.AE_PARTICLE_COLLIDER.get(), TYPE);
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if (ModBlocks.AE_PARTICLE_COLLIDER != null) registration.addRecipeClickArea(ParticleColliderScreen.class,
                PROGRESS_X, PROGRESS_Y, PROGRESS_WIDTH, PROGRESS_HEIGHT, TYPE);
    }

    static final class Category implements IRecipeCategory<ColliderRecipes.Entry> {
        private static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/gui/jei/ae_particle_collider_jei.png");
        private final IDrawable icon;
        private final ITickTimer timer;
        private FactoryProgressMask mask;

        Category(IGuiHelper gui) {
            icon = gui.createDrawableItemLike(ModBlocks.AE_PARTICLE_COLLIDER.get());
            timer = gui.createTickTimer(80, 80, false);
        }

        @Override public RecipeType<ColliderRecipes.Entry> getRecipeType() { return TYPE; }
        @Override public Component getTitle() { return Component.translatable("block.ae2mm.ae_particle_collider"); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 176; }
        @Override public int getHeight() { return 100; }
        @Override public ResourceLocation getRegistryName(ColliderRecipes.Entry recipe) { return recipe.id(); }

        @Override public void setRecipe(IRecipeLayoutBuilder builder, ColliderRecipes.Entry recipe, IFocusGroup focuses) {
            builder.addSlot(RecipeIngredientRole.INPUT, ParticleColliderMenu.INPUT_X, ParticleColliderMenu.FIRST_Y).addIngredients(recipe.first());
            builder.addSlot(RecipeIngredientRole.INPUT, ParticleColliderMenu.INPUT_X, ParticleColliderMenu.SECOND_Y).addIngredients(recipe.second());
            for (int i = 0; i < recipe.results().size(); i++) {
                var slot = i == 0 ? builder.addSlot(RecipeIngredientRole.OUTPUT, ParticleColliderMenu.OUTPUT_X, ParticleColliderMenu.OUTPUT_Y)
                        : builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT);
                slot.addItemStack(recipe.results().get(i).copy());
            }
        }

        @Override public void draw(ColliderRecipes.Entry recipe, IRecipeSlotsView slots, GuiGraphics graphics, double x, double y) {
            graphics.blit(TEXTURE, 0, 0, 0, 0, getWidth(), getHeight(), getWidth(), getHeight());
            if (mask == null) mask = new FactoryProgressMask(TEXTURE, PROGRESS_X, PROGRESS_Y, PROGRESS_WIDTH, PROGRESS_HEIGHT);
            mask.draw(graphics, 0, 0, timer.getValue() / (float) timer.getMaxValue());
        }

        @Override public void getTooltip(ITooltipBuilder tooltip, ColliderRecipes.Entry recipe, IRecipeSlotsView slots, double x, double y) {
            if (x >= PROGRESS_X && x < PROGRESS_X + PROGRESS_WIDTH && y >= PROGRESS_Y && y < PROGRESS_Y + PROGRESS_HEIGHT) {
                tooltip.add(Component.translatable("gui.ae2mm.collider.laps", recipe.laps()));
                tooltip.add(Component.translatable("gui.ae2mm.collider.energy_per_lap", recipe.laps()));
            }
        }
    }
}
