package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.client.ImmersiveTowerThumbnail;
import com.appliedmoremachines.structure.MysticProjectionStructure;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class MysticProjectionJeiCategory implements IRecipeCategory<MysticProjectionJeiRecipe> {
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(
            AppliedMoreMachines.MOD_ID, "textures/gui/jei/ae_factory_jei_1.png");
    private static final ResourceLocation MATERIALS = ResourceLocation.fromNamespaceAndPath(
            AppliedMoreMachines.MOD_ID, "textures/gui/jei/ae_factory_jei_2.png");
    private static final int WIDTH = 183;
    private static final int HEIGHT = 126;
    private static final int PREVIEW_X = 5;
    private static final int PREVIEW_Y = 7;
    private static final int PREVIEW_WIDTH = 107;
    private static final int PREVIEW_HEIGHT = 99;

    private final boolean energyHub;
    private final boolean tower;
    private final IDrawable icon;

    MysticProjectionJeiCategory() { this(false, MysticPlatformIcon.INSTANCE); }

    MysticProjectionJeiCategory(boolean energyHub, IDrawable icon) {
        this(energyHub, false, icon);
    }

    MysticProjectionJeiCategory(boolean energyHub, boolean tower, IDrawable icon) {
        this.energyHub = energyHub;
        this.tower = tower;
        this.icon = icon;
    }

    @Override public RecipeType<MysticProjectionJeiRecipe> getRecipeType() {
        return tower ? ImmersiveTowerJei.STRUCTURE : energyHub ? EnergyHubJeiPlugin.TYPE : MysticProjectionJeiPlugin.TYPE;
    }
    @Override public Component getTitle() { return Component.translatable(tower ? "gui.ae2mm.immersive_tower.title" : energyHub
            ? "gui.ae2mm.energy_hub.title" : "gui.ae2mm.mystic_projection_jei.title"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return HEIGHT; }
    @Override public ResourceLocation getRegistryName(MysticProjectionJeiRecipe recipe) {
        return tower ? ImmersiveTowerJei.STRUCTURE_ID : energyHub ? EnergyHubJeiPlugin.ID : MysticProjectionJeiPlugin.STRUCTURE_ID;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, MysticProjectionJeiRecipe recipe, IFocusGroup focuses) {
        for (int i = 0; i < recipe.materials().size(); i++) {
            builder.addSlot(RecipeIngredientRole.INPUT, 0, 0)
                    .setSlotName("material_" + i)
                    .addItemStack(recipe.materials().get(i).copy());
        }
        var book = new ItemStack(Items.WRITABLE_BOOK);
        book.set(DataComponents.CUSTOM_NAME, Component.literal(tower ? "AE沉浸塔" : energyHub ? "AE能源中枢" : "AE神秘投影平台"));
        builder.addSlot(RecipeIngredientRole.OUTPUT, 7, 107).setSlotName("structure_pattern_output").addItemStack(book);
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder extras, MysticProjectionJeiRecipe recipe, IFocusGroup focuses) {
        var materialSlots = extras.getRecipeSlots().getSlots().stream()
                .filter(slot -> slot.getRole() == RecipeIngredientRole.INPUT).toList();
        var scroll = new ReactorMaterialScroll(materialSlots.size());
        extras.addSlottedWidget(new ReactorMaterialGridWidget(materialSlots, scroll), materialSlots);
        extras.addGuiEventListener(new ReactorMaterialScrollHandler(scroll));
        if (tower) return;
        var rotation = new ReactorPreviewRotation();
        var structure = recipe.structure();
        extras.addWidget(new StructurePreviewWidget<>(structure.cells(), structure.size(),
                MysticProjectionStructure.Cell::offset, MysticProjectionStructure.Cell::state, rotation,
                PREVIEW_X, PREVIEW_Y, PREVIEW_WIDTH, PREVIEW_HEIGHT));
        extras.addInputHandler(new ReactorPreviewInputHandler(rotation, PREVIEW_X, PREVIEW_Y, PREVIEW_WIDTH, PREVIEW_HEIGHT));
    }

    @Override public void draw(MysticProjectionJeiRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics,
            double mouseX, double mouseY) {
        graphics.blit(BACKGROUND, 0, 0, 0, 0, WIDTH, HEIGHT, WIDTH, 133);
        graphics.blit(MATERIALS, 116, 10, 0, 0, 65, 112, 65, 112);
        if (tower) ImmersiveTowerThumbnail.draw(graphics, PREVIEW_X, PREVIEW_Y, PREVIEW_WIDTH, PREVIEW_HEIGHT);
    }
}
