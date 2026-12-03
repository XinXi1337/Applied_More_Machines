package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.BeeNestMenu;
import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.beenest.BeeNestRecipes;
import com.appliedmoremachines.client.BeeNestScreen;
import com.appliedmoremachines.client.FactoryProgressMask;
import java.text.NumberFormat;
import java.util.Arrays;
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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class BeeNestJeiCategory implements IRecipeCategory<BeeNestRecipes.Entry> {
    public static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/gui/jei/ae_bee_nest_jei.png");
    private final IDrawable icon;
    private final ITickTimer timer;
    private FactoryProgressMask progress;

    public BeeNestJeiCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemLike(ModBlocks.AE_BEE_NEST.get());
        timer = gui.createTickTimer(BeeNestRecipes.BASE_TICKS, BeeNestRecipes.BASE_TICKS, false);
    }
    @Override public RecipeType<BeeNestRecipes.Entry> getRecipeType() { return BeeNestJeiPlugin.TYPE; }
    @Override public Component getTitle() { return Component.translatable("block.ae2mm.ae_bee_nest"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 176; }
    @Override public int getHeight() { return 100; }
    @Override public ResourceLocation getRegistryName(BeeNestRecipes.Entry recipe) { return recipe.id(); }

    @Override public void setRecipe(IRecipeLayoutBuilder builder, BeeNestRecipes.Entry recipe, IFocusGroup focuses) {
        for (int slot = 0; slot < recipe.inputs().size(); slot++) {
            var ingredient = recipe.inputs().get(slot);
            int count = recipe.amounts().get(slot);
            builder.addSlot(RecipeIngredientRole.INPUT, BeeNestMenu.INPUT_X, BeeNestMenu.INPUT_Y + 18 * slot)
                    .addItemStacks(Arrays.stream(ingredient.getItems()).filter(ingredient::test)
                            .map(stack -> stack.copyWithCount(count)).toList());
        }
        builder.addSlot(RecipeIngredientRole.OUTPUT, BeeNestMenu.RESULT_X, BeeNestMenu.RESULT_Y).addItemStack(recipe.output());
    }

    @Override public void draw(BeeNestRecipes.Entry recipe, IRecipeSlotsView slots, GuiGraphics graphics, double x, double y) {
        graphics.blit(TEXTURE, 0, 0, 0, 0, getWidth(), getHeight(), 256, 256);
        if (progress == null) progress = new FactoryProgressMask(TEXTURE, BeeNestScreen.PROGRESS_X, BeeNestScreen.PROGRESS_Y,
                BeeNestScreen.PROGRESS_WIDTH, BeeNestScreen.PROGRESS_HEIGHT);
        progress.draw(graphics, 0, 0, (float) timer.getValue() / BeeNestRecipes.BASE_TICKS);
    }

    @Override public void getTooltip(ITooltipBuilder tooltip, BeeNestRecipes.Entry recipe, IRecipeSlotsView slots, double x, double y) {
        if (x < BeeNestScreen.PROGRESS_X || x >= BeeNestScreen.PROGRESS_X + BeeNestScreen.PROGRESS_WIDTH
                || y < BeeNestScreen.PROGRESS_Y || y >= BeeNestScreen.PROGRESS_Y + BeeNestScreen.PROGRESS_HEIGHT) return;
        tooltip.add(Component.translatable("gui.ae2mm.latex.jei.time", BeeNestRecipes.BASE_TICKS / 20));
        tooltip.add(Component.translatable("gui.ae2mm.latex.jei.energy", NumberFormat.getNumberInstance(java.util.Locale.ROOT).format(recipe.fee())));
    }
}
