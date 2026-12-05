package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.client.ImmersiveTowerThumbnail;
import java.util.List;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

final class ImmersiveTowerIcon implements IDrawable, IIngredientRenderer<ItemStack> {
    static final ImmersiveTowerIcon INSTANCE = new ImmersiveTowerIcon();

    static void register(IRecipeCatalystRegistration registration, RecipeType<?> type) {
        registration.addRecipeCatalyst(type, ingredients -> {
            ingredients.addItemStack(ModBlocks.AE_MULTIBLOCK_DISPLAY_ITEM.get().getDefaultInstance());
            if (ingredients instanceof IRecipeSlotBuilder slot) slot.setCustomRenderer(VanillaTypes.ITEM_STACK, INSTANCE);
        });
    }

    @Override public int getWidth() { return 16; }
    @Override public int getHeight() { return 16; }
    @Override public void draw(GuiGraphics graphics, int x, int y) { ImmersiveTowerThumbnail.draw(graphics, x, y, 16, 16); }
    @Override public void render(GuiGraphics graphics, ItemStack stack) { draw(graphics, 0, 0); }
    @Override public List<Component> getTooltip(ItemStack stack, TooltipFlag flag) {
        return List.of(Component.translatable("gui.ae2mm.immersive_tower.title"));
    }
}
