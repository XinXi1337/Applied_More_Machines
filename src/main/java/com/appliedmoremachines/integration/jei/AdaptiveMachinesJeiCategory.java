package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.AdaptiveCompactFactoryBlockEntity;
import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.adaptive.AdaptiveKind;
import com.appliedmoremachines.adaptive.ResearchNotes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

final class AdaptiveMachinesJeiCategory implements IRecipeCategory<AdaptiveMachinesJeiCategory.Page> {
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/gui/jei/ae_adaptive_compact_factory_jei.png");
    private static final ResourceLocation RESEARCH_NOTE = ResourceLocation.parse("ae2lt:research_note");
    private static final int COLUMNS = 9;
    private static final int CAPACITY = COLUMNS * 3;
    private final IDrawable icon;

    record Page(int index, List<ItemStack> machines) {
        Page { machines = List.copyOf(machines); }
    }

    static List<Page> pages() {
        var machines = new ArrayList<>(Arrays.stream(AdaptiveKind.values()).filter(kind -> kind != AdaptiveKind.NONE)
                .map(kind -> BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(kind.id)))
                .flatMap(java.util.Optional::stream).map(ItemStack::new)
                .filter(AdaptiveCompactFactoryBlockEntity::acceptsMachine).toList());
        BuiltInRegistries.ITEM.getOptional(RESEARCH_NOTE).map(ItemStack::new).ifPresent(machines::add);
        var pages = new ArrayList<Page>();
        for (int start = 0; start < machines.size(); start += CAPACITY) {
            pages.add(new Page(pages.size(), machines.subList(start, Math.min(start + CAPACITY, machines.size()))));
        }
        return List.copyOf(pages);
    }

    AdaptiveMachinesJeiCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemLike(ModBlocks.AE_ADAPTIVE_COMPACT_FACTORY.get());
    }

    @Override public RecipeType<Page> getRecipeType() { return AdaptiveJeiPlugin.SUPPORTED_MACHINES; }
    @Override public Component getTitle() { return Component.translatable("gui.ae2mm.adaptive_supported_machines"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 176; }
    @Override public int getHeight() { return 100; }
    @Override public ResourceLocation getRegistryName(Page page) {
        return ResourceLocation.fromNamespaceAndPath("ae2mm", "adaptive_supported_machines/" + page.index());
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, Page page, IFocusGroup focuses) {
        for (int i = 0; i < page.machines().size(); i++) {
            var stack = page.machines().get(i);
            boolean note = ResearchNotes.isNote(stack);
            var slot = builder.addSlot(note ? RecipeIngredientRole.RENDER_ONLY : RecipeIngredientRole.INPUT,
                    8 + i % COLUMNS * 18, 7 + i / COLUMNS * 18).addItemStack(stack.copy());
            if (note) slot.addRichTooltipCallback((view, tooltip) ->
                    tooltip.add(Component.translatable("gui.ae2mm.adaptive_supported_research_note")));
        }
    }

    @Override
    public void draw(Page page, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        graphics.blit(TEXTURE, 0, 0, 0, 0, getWidth(), getHeight(), 256, 256);
    }
}
