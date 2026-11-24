package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.client.FactoryProgressMask;
import com.appliedmoremachines.reconstructor.ReconstructorBatch;
import com.appliedmoremachines.reconstructor.ReconstructorRecipes.Display;
import mezz.jei.api.gui.ITickTimer;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class ReconstructorJeiCategory implements IRecipeCategory<Display> {
    public static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/gui/jei/ae_atomic_reconstructor_jei.png");
    public static final int WIDTH = 120, HEIGHT = 48;
    public static final int INPUT_X = 23, OUTPUT_X = 81, SLOT_Y = 16;
    private final IDrawable icon;
    private final ITickTimer timer;
    private FactoryProgressMask progress;

    public ReconstructorJeiCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemLike(ModBlocks.AE_ATOMIC_RECONSTRUCTOR.get());
        timer = gui.createTickTimer(ReconstructorBatch.BASE_TICKS, ReconstructorBatch.BASE_TICKS, false);
    }

    @Override public RecipeType<Display> getRecipeType() { return ReconstructorJeiPlugin.TYPE; }
    @Override public Component getTitle() { return Component.translatable("block.ae2mm.ae_atomic_reconstructor"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return HEIGHT; }
    @Override public ResourceLocation getRegistryName(Display recipe) { return recipe.id(); }

    @Override public void setRecipe(IRecipeLayoutBuilder builder, Display recipe, IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.INPUT, INPUT_X, SLOT_Y).addItemStacks(recipe.inputs());
        builder.addSlot(RecipeIngredientRole.OUTPUT, OUTPUT_X, SLOT_Y).addItemStack(recipe.match().output());
    }

    @Override public void draw(Display recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        graphics.blit(TEXTURE, 0, 0, 0, 0, WIDTH, HEIGHT, 256, 256);
        if (progress == null) progress = new FactoryProgressMask(TEXTURE, 48, 14, 24, 20);
        progress.draw(graphics, 0, 0, (float) timer.getValue() / ReconstructorBatch.BASE_TICKS);
    }
}
