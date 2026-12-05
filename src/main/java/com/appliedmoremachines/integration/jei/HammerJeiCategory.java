package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.hammer.HammerRecipes;
import java.util.Arrays;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;

public final class HammerJeiCategory implements IRecipeCategory<HammerRecipes.Entry> {
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/gui/jei/ae_hammer_jei.png");
    private final IDrawable icon;
    public HammerJeiCategory(IGuiHelper gui) { icon = gui.createDrawableItemLike(ModBlocks.AE_HAMMER.get()); }
    @Override public RecipeType<HammerRecipes.Entry> getRecipeType() { return SieveJeiPlugin.HAMMER; }
    @Override public Component getTitle() { return Component.translatable("block.ae2mm.ae_hammer"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 88; }
    @Override public int getHeight() { return 34; }
    @Override public ResourceLocation getRegistryName(HammerRecipes.Entry entry) { return entry.id(); }
    @Override public void setRecipe(IRecipeLayoutBuilder layout, HammerRecipes.Entry entry, IFocusGroup focus) {
        layout.addSlot(RecipeIngredientRole.INPUT, 8, 8).addItemStacks(Arrays.stream(entry.input().getItems())
                .filter(entry.input()::test).toList()).addRichTooltipCallback((slot, tooltip) -> tooltip.add(Component.translatable(
                        entry.compressed() ? "gui.ae2mm.hammer.compressed" : "gui.ae2mm.hammer.normal")));
        int count = entry.amount() instanceof ConstantValue constant ? Math.max(1, constant.getInt(null)) : 1;
        layout.addSlot(RecipeIngredientRole.OUTPUT, 64, 8).addItemStack(entry.output().copyWithCount(count))
                .addRichTooltipCallback((slot, tooltip) -> {
                    if (!(entry.amount() instanceof ConstantValue)) tooltip.add(Component.translatable("gui.ae2mm.hammer.variable"));
                    else if (count != 1) tooltip.add(Component.translatable("gui.ae2mm.hammer.output_count", count));
                });
    }
    @Override public void draw(HammerRecipes.Entry entry, IRecipeSlotsView slots, GuiGraphics g, double x, double y) {
        g.blit(TEXTURE, 0, 0, 0, 0, getWidth(), getHeight(), 256, 256);
    }
}