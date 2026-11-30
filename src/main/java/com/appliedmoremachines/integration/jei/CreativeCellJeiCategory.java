package com.appliedmoremachines.integration.jei;

import appeng.core.definitions.AEItems;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

final class CreativeCellJeiCategory implements IRecipeCategory<ItemStack> {
    private static final int WIDTH = 160, HEIGHT = 64;
    private static final int BORDER = 0xff747783, HIGHLIGHT = 0xfff7f7fa, PANEL = 0xffd8dae2, TEXT = 0xff353743;
    private static final List<String> LINES = List.of(
            "\u804a\u5929\u6846\u91cc\u53d1 \u6211\u662f\u841d\u8389\u63a7",
            "\u81ea\u52a8\u83b7\u53d6\u521b\u9020ME\u5143\u4ef6");
    private final IDrawable icon;

    CreativeCellJeiCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemLike(AEItems.CREATIVE_CELL);
    }

    @Override public RecipeType<ItemStack> getRecipeType() { return CreativeCellJeiPlugin.TYPE; }
    @Override public Component getTitle() { return Component.translatable("item.ae2.creative_storage_cell"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return HEIGHT; }
    @Override public ResourceLocation getRegistryName(ItemStack stack) { return getRecipeType().getUid(); }

    @Override public void setRecipe(IRecipeLayoutBuilder builder, ItemStack stack, IFocusGroup focuses) {
        builder.addOutputSlot(WIDTH - 24, HEIGHT - 20).setStandardSlotBackground().addItemStack(stack.copy());
    }

    @Override public void draw(ItemStack stack, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        graphics.fill(0, 0, WIDTH, HEIGHT, BORDER);
        graphics.fill(1, 1, WIDTH - 1, HEIGHT - 1, HIGHLIGHT);
        graphics.fill(2, 2, WIDTH - 1, HEIGHT - 1, PANEL);
        var font = Minecraft.getInstance().font;
        int pitch = font.lineHeight + 3;
        int y = (HEIGHT - font.lineHeight - pitch * (LINES.size() - 1)) / 2;
        for (String line : LINES) {
            graphics.drawString(font, line, (WIDTH - font.width(line)) / 2, y, TEXT, false);
            y += pitch;
        }
    }
}
