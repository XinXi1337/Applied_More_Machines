package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.ModBlocks;
import java.util.List;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

final class MysticPlatformIcon implements IDrawable, IIngredientRenderer<ItemStack> {
    static final MysticPlatformIcon INSTANCE = new MysticPlatformIcon();
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/ae_occ.png");
    static final int WIDTH = 16, HEIGHT = 11, SOURCE_WIDTH = 351, SOURCE_HEIGHT = 245;

    static void register(IRecipeCatalystRegistration registration, RecipeType<?> type) {
        registration.addRecipeCatalyst(type, ingredients -> {
            ingredients.addItemStack(ModBlocks.AE_MULTIBLOCK_DISPLAY_ITEM.get().getDefaultInstance());
            if (ingredients instanceof IRecipeSlotBuilder slot) slot.setCustomRenderer(VanillaTypes.ITEM_STACK, INSTANCE);
        });
    }

    @Override public int getWidth() { return 16; }
    @Override public int getHeight() { return 16; }
    @Override public void draw(GuiGraphics graphics, int x, int y) {
        graphics.blit(TEXTURE, x, y + (getHeight() - HEIGHT) / 2, WIDTH, HEIGHT,
                0, 0, SOURCE_WIDTH, SOURCE_HEIGHT, SOURCE_WIDTH, SOURCE_HEIGHT);
    }
    @Override public void render(GuiGraphics graphics, ItemStack stack) { draw(graphics, 0, 0); }
    @Override public List<Component> getTooltip(ItemStack stack, TooltipFlag flag) {
        return List.of(Component.translatable("gui.ae2mm.mystic_projection_jei.title"));
    }
}
