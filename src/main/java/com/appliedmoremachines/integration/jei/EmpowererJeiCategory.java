package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.client.FactoryProgressMask;
import com.appliedmoremachines.empowerer.EmpowererRecipes;
import com.appliedmoremachines.empowerer.EmpowererRecipes.Entry;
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

public final class EmpowererJeiCategory implements IRecipeCategory<Entry> {
    public static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/gui/jei/ae_empowerer_jei.png");
    public static final int WIDTH = 136, HEIGHT = 72;
    private static final int[][] INPUTS = {{31,28}, {13,28}, {31,10}, {49,28}, {31,46}};
    private final IDrawable icon;
    private final ITickTimer timer;
    private FactoryProgressMask progress;

    public EmpowererJeiCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemLike(ModBlocks.AE_EMPOWERER.get());
        timer = gui.createTickTimer(EmpowererRecipes.BASE_TICKS, EmpowererRecipes.BASE_TICKS, false);
    }

    @Override public RecipeType<Entry> getRecipeType() { return EmpowererJeiPlugin.TYPE; }
    @Override public Component getTitle() { return Component.translatable("block.ae2mm.ae_empowerer"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return HEIGHT; }
    @Override public ResourceLocation getRegistryName(Entry recipe) { return recipe.id(); }

    @Override public void setRecipe(IRecipeLayoutBuilder builder, Entry recipe, IFocusGroup focuses) {
        for (int i = 0; i < INPUTS.length; i++) {
            var position = INPUTS[i];
            var slot = builder.addSlot(RecipeIngredientRole.INPUT, position[0], position[1]);
            int amount = recipe.amounts().get(i);
            if (amount == 1) slot.addIngredients(recipe.ingredients().get(i));
            else slot.addItemStacks(java.util.Arrays.stream(recipe.ingredients().get(i).getItems())
                    .map(stack -> stack.copyWithCount(amount)).toList());
        }
        builder.addSlot(RecipeIngredientRole.OUTPUT, 107, 28).addItemStack(recipe.output());
    }

    @Override public void draw(Entry recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        graphics.blit(TEXTURE, 0, 0, 0, 0, WIDTH, HEIGHT, 256, 256);
        if (progress == null) progress = new FactoryProgressMask(TEXTURE, 74, 26, 24, 20);
        progress.draw(graphics, 0, 0, (float) timer.getValue() / EmpowererRecipes.BASE_TICKS);
    }
}
