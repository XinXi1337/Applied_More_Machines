package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.processing.SeedRecipe;
import java.util.List;
import static com.appliedmoremachines.InfusionPedestaMenu.WORK_OFFSET_X;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.IDrawableAnimated;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Nine input cells with the source recipe's material positions and quantities. */
public final class AltarRecipeCategory implements IRecipeCategory<SeedRecipe> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AppliedMoreMachines.MOD_ID, "textures/gui/ae_infusion_ui.png");
    private final IDrawable icon;
    private final IDrawable slot;
    private final IDrawableAnimated crystal;
    private final IDrawableAnimated progress;

    public AltarRecipeCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemLike(ModBlocks.AE_INFUSION_PEDESTA.get());
        slot = gui.createDrawable(TEXTURE, 52, 21, 18, 18);
        crystal = gui.createAnimatedDrawable(gui.createDrawable(TEXTURE, 204, 5, 13, 23),
                80, IDrawableAnimated.StartDirection.LEFT, false);
        progress = gui.createAnimatedDrawable(gui.createDrawable(TEXTURE, 176, 34, 6, 18),
                80, IDrawableAnimated.StartDirection.BOTTOM, false);
    }

    @Override public RecipeType<SeedRecipe> getRecipeType() { return AltarJeiPlugin.TYPE; }
    @Override public Component getTitle() { return Component.translatable("block.ae2mm.ae_infusion_pedesta"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 176; }
    @Override public int getHeight() { return 84; }
    @Override public ResourceLocation getRegistryName(SeedRecipe recipe) { return recipe.id(); }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, SeedRecipe recipe, IFocusGroup focuses) {
        List<SeedRecipe.DisplayIngredient> inputs = recipe.displayInputs();
        for (int i = 0; i < inputs.size(); i++) {
            int x = WORK_OFFSET_X + 17 + i % 3 * 18;
            int y = 22 + i / 3 * 18;
            builder.addSlot(RecipeIngredientRole.INPUT, x, y).setSlotName("material_" + i)
                    .addItemStacks(inputs.get(i).stacks());
        }
        var level = Minecraft.getInstance().level;
        if (level != null) {
            var result = recipe.source().getResultItem(level.registryAccess());
            if (result != null && !result.isEmpty()) {
                builder.addSlot(RecipeIngredientRole.OUTPUT, WORK_OFFSET_X + 109, 41).addItemStack(result.copy());
            }
        }
    }

    @Override
    public void draw(SeedRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        graphics.blit(TEXTURE, 0, 0, 0, 0, 176, 84, 256, 256);
        graphics.fill(1, 81, 175, 83, 0xffcbccd4);
        graphics.fill(0, 83, 176, 84, 0xff413f54);
        graphics.fill(2, 18, 174, 78, 0xffcbccd4);
        graphics.blit(TEXTURE, WORK_OFFSET_X + 78, 34, 78, 34, 60, 32, 256, 256);
        for (int i = 0; i < 9; i++) {
            slot.draw(graphics, WORK_OFFSET_X + 16 + i % 3 * 18, 21 + i / 3 * 18);
        }
        crystal.draw(graphics, WORK_OFFSET_X + 82, 39);
        progress.draw(graphics, WORK_OFFSET_X + 132, 40);
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, SeedRecipe recipe, IRecipeSlotsView slots, double x, double y) {
        if (x >= WORK_OFFSET_X + 78 && x <= WORK_OFFSET_X + 140 && y >= 32 && y <= 66) {
            tooltip.add(recipe.energy() == com.appliedmoremachines.processing.InfusionTiming.AE_PER_CRAFT
                    ? Component.translatable("gui.ae2mm.recipe_cost")
                    : Component.literal(java.text.NumberFormat.getNumberInstance(java.util.Locale.ROOT).format(recipe.energy()) + " AE"));
        }
    }
}
