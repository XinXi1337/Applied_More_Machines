package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.ModBlocks;
import com.appliedmoremachines.adaptive.FakeRecipes;
import com.appliedmoremachines.adaptive.FakeTier;
import com.appliedmoremachines.integration.FakeDataFlow;
import appeng.api.stacks.GenericStack;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.ingredients.IIngredientType;
import java.util.List;
import mezz.jei.api.gui.ITickTimer;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.fluids.FluidStack;

/** Reuses the installed reaction-chamber GUI and its actual nine input positions. */
public final class FakeJeiCategory implements IRecipeCategory<FakeRecipes.Entry> {
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/gui/ae_adaptive_compact_factory/reaction_chamber.png");
    private final IDrawable icon;
    private final ITickTimer timer;
    private final FakeTier tier;
    public FakeJeiCategory(IGuiHelper gui, FakeTier tier) {
        this.tier = tier;
        icon = gui.createDrawableItemLike(switch(tier) {
            case FLAWED -> ModBlocks.AE_FLAWED_FAKE.get();
            case PERFECT -> ModBlocks.AE_PERFECT_FAKE.get();
            case REAL -> ModBlocks.AE_REAL.get();
        });
        timer = gui.createTickTimer(80, 24, false);
    }
    @Override public RecipeType<FakeRecipes.Entry> getRecipeType() { return AdaptiveJeiPlugin.fakeType(tier); }
    @Override public Component getTitle() { return Component.translatable("item.ae2mm." + tier.id); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 176; }
    @Override public int getHeight() { return 92; }
    @Override public ResourceLocation getRegistryName(FakeRecipes.Entry recipe) { return recipe.id(); }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, FakeRecipes.Entry recipe, IFocusGroup focuses) {
        var inputs = recipe.displayInputs();
        for (int i = 0; i < inputs.size(); i++)
            if (!inputs.get(i).isEmpty())
                builder.addSlot(RecipeIngredientRole.INPUT, 33 + 18 * (i % 3), 31 + 18 * (i / 3)).addItemStack(inputs.get(i));
        if (recipe.dataFlow() > 0 && FakeDataFlow.key() != null)
            dataFlow(builder.addSlot(RecipeIngredientRole.INPUT, 51, 31).setSlotName("data_flow"), recipe.dataFlow());
        if (!recipe.output().isEmpty()) builder.addSlot(RecipeIngredientRole.OUTPUT, 127, 49).addItemStack(recipe.output());
        fluid(builder, RecipeIngredientRole.INPUT, "input_fluid", 14, recipe.fluidInput());
        fluid(builder, RecipeIngredientRole.OUTPUT, "output_fluid", 148, recipe.fluidOutput());
    }
    @SuppressWarnings("unchecked")
    private static void dataFlow(IRecipeSlotBuilder slot, int amount) {
        var stack = new GenericStack(FakeDataFlow.key(), amount);
        try {
            var type = Class.forName("com.fish_dan_.data_energistics.integration.viewer.jei.ingredient.DataResourceJeiIngredient");
            var ingredient = type.getMethod("from", GenericStack.class).invoke(null, stack);
            if (ingredient != null) {
                slot.addIngredient((IIngredientType<Object>) type.getField("TYPE").get(null), ingredient);
                return;
            }
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            // Older integrations can still display AE's generic-stack wrapper.
        }
        slot.addItemStack(GenericStack.wrapInItemStack(stack));
    }
    private static void fluid(IRecipeLayoutBuilder builder, RecipeIngredientRole role, String name, int x, FluidStack stack) {
        if (stack.isEmpty()) return;
        builder.addSlot(role, x, 32).setSlotName(name).addFluidStack(stack.getFluid(), stack.getAmount())
                .setFluidRenderer(stack.getAmount(), false, 14, 50).setOverlay(new IDrawable() {
                    @Override public int getWidth() { return 14; }
                    @Override public int getHeight() { return 50; }
                    @Override public void draw(GuiGraphics graphics, int dx, int dy) {
                        for (int i = 0; i < 10; i++) {
                            int width = i % 2 == 0 ? 2 : 4;
                            graphics.blit(TEXTURE, dx + 13 - width, dy + 3 + i * 5,
                                    x + 13 - width, 35 + i * 5, width, 1, 256, 256);
                        }
                    }
                }, 0, 0);
    }
    @Override public void draw(FakeRecipes.Entry recipe, IRecipeSlotsView slots, GuiGraphics graphics, double x, double y) {
        graphics.blit(TEXTURE, 0, 0, 0, 0, 176, 92, 256, 256);
        // The fake-core JEI entry has no machine slot. Copy a blank part of the
        // same texture over the reaction-chamber selector in the upper right.
        graphics.blit(TEXTURE, 150, 6, 130, 6, 18, 18, 256, 256);
        graphics.blit(TEXTURE, 94, 48, 184, 8, timer.getValue(), 18, 256, 256);
    }
    @SuppressWarnings("removal")
    @Override public List<Component> getTooltipStrings(FakeRecipes.Entry recipe, IRecipeSlotsView slots, double x, double y) {
        return x >= 94 && x < 118 && y >= 48 && y < 66
                ? List.of(recipe.energy() != FakeRecipes.ENERGY ? Component.literal(String.format(java.util.Locale.ROOT, "%,.2f AE", recipe.energy()))
                        : Component.translatable("gui.ae2mm.fake.cost")) : List.of();
    }
}
