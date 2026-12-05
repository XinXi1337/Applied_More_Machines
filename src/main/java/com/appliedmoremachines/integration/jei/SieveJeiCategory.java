package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.sieve.SieveRecipes;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Consumer;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;

public final class SieveJeiCategory implements IRecipeCategory<SieveJeiCategory.Page> {
    public static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/gui/jei/ae_sieve_jei.png");
    private static final int PAGE_SIZE = 27;
    private final IDrawable icon;
    private final Method dropTooltip;
    public record Page(SieveRecipes.Display recipe, List<SieveRecipes.Drop> drops, int page, int pages) {}
    public static List<Page> pages(List<SieveRecipes.Display> rows) {
        var pages = new ArrayList<Page>();
        for (var row : rows) for (int i = 0; i < row.drops().size(); i += PAGE_SIZE) {
            pages.add(new Page(row, row.drops().subList(i, Math.min(i + PAGE_SIZE, row.drops().size())),
                    1 + i / PAGE_SIZE, (row.drops().size() + PAGE_SIZE - 1) / PAGE_SIZE));
        }
        return List.copyOf(pages);
    }
    public SieveJeiCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemLike(ModBlocks.AE_SIEVE.get());
        Method tooltip = null;
        try {
            tooltip = Class.forName("thedarkcolour.exdeorum.compat.XeiUtil").getMethod("addSieveDropTooltip",
                    boolean.class, NumberProvider.class, Consumer.class);
        } catch (ReflectiveOperationException | LinkageError ignored) {}
        dropTooltip = tooltip;
    }
    @Override public RecipeType<Page> getRecipeType() { return SieveJeiPlugin.TYPE; }
    @Override public Component getTitle() { return Component.translatable("block.ae2mm.ae_sieve"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 176; }
    @Override public int getHeight() { return 94; }
    @Override public void setRecipe(IRecipeLayoutBuilder layout, Page page, IFocusGroup focuses) {
        layout.addSlot(RecipeIngredientRole.INPUT, 63, 8).addItemStack(page.recipe().material());
        layout.addSlot(RecipeIngredientRole.INPUT, 97, 8).addItemStack(page.recipe().mesh());
        for (int i = 0; i < page.drops().size(); i++) {
            var drop = page.drops().get(i);
            layout.addSlot(RecipeIngredientRole.OUTPUT, 8 + i % 9 * 18, 35 + i / 9 * 18).addItemStack(drop.result())
                    .addRichTooltipCallback((slot, tooltip) -> {
                        if (dropTooltip != null) try {
                            dropTooltip.invoke(null, false, drop.amount(), (Consumer<Component>) tooltip::add);
                            return;
                        } catch (ReflectiveOperationException | LinkageError ignored) {}
                        tooltip.add(Component.translatable("gui.ae2mm.sieve.native_roll"));
                    });
        }
    }
    @Override public void draw(Page page, IRecipeSlotsView slots, GuiGraphics graphics, double x, double y) {
        graphics.blit(TEXTURE, 0, 0, 0, 0, getWidth(), getHeight(), 256, 256);
        var font = Minecraft.getInstance().font;
        if (page.recipe().heavy()) graphics.drawString(font, Component.translatable("gui.ae2mm.sieve.heavy"), 7, 13, 0xff413f54, false);
        if (page.pages() > 1) {
            var label = page.page() + "/" + page.pages();
            graphics.drawString(font, label, 169 - font.width(label), 13, 0xff413f54, false);
        }
    }
}