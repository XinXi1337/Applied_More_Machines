package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.*;
import com.appliedmoremachines.world.*;
import com.appliedmoremachines.client.BrewingVisuals;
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

/** Display three real bottle slots; the encoding bridge aggregates their amount to three. */
public final class WorldInteractionJeiCategory implements IRecipeCategory<WorldRecipes.Entry> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AppliedMoreMachines.MOD_ID, "textures/gui/jei/ae_world_interaction_machine_jei.png");
    private final IDrawable icon;
    private final ITickTimer timer;
    public WorldInteractionJeiCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemLike(ModBlocks.AE_WORLD_INTERACTION_MACHINE.get());
        timer = gui.createTickTimer(400, 400, false);
    }
    @Override public RecipeType<WorldRecipes.Entry> getRecipeType() { return WorldInteractionJeiPlugin.TYPE; }
    @Override public Component getTitle() { return Component.translatable("block.ae2mm.ae_world_interaction_machine"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 176; }
    @Override public int getHeight() { return 100; }
    @Override public ResourceLocation getRegistryName(WorldRecipes.Entry recipe) { return ResourceLocation.parse(recipe.id()); }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, WorldRecipes.Entry recipe, IFocusGroup focuses) {
        int i=0;
        for(var n:recipe.needs()) {
            if(i>=9) break;
            int cell = n.displayCell() >= 0 ? n.displayCell() : i;
            var slot=builder.addSlot(n.consume() && recipe.kind() != WorldRecipes.Kind.FIRE
                    ? RecipeIngredientRole.INPUT : RecipeIngredientRole.CATALYST,40+(cell%3)*18,22+(cell/3)*18);
            if(!n.exact().isEmpty())slot.addItemStack(n.exact().copyWithCount(n.count()));
            else slot.addItemStacks(java.util.Arrays.stream(n.ingredient().getItems()).map(stack->stack.copyWithCount(n.count())).toList());
            i++;
        }
        for (i = 0; i < recipe.results().size(); i++) {
            var output = builder.addSlot(RecipeIngredientRole.OUTPUT, 125, 22 + i * 18).addItemStack(recipe.results().get(i));
            if (recipe.researchNoteWeight() >= 0) output.addRichTooltipCallback((slot, tooltip) -> {
                int weight = recipe.researchNoteWeight();
                if (weight >= 0) tooltip.add(Component.translatable("gui.ae2mm.world_machine.research_chance",
                        java.math.BigDecimal.valueOf(weight, 2).stripTrailingZeros().toPlainString()));
            });
        }
    }
    @Override public void draw(WorldRecipes.Entry recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mx, double my) {
        graphics.blit(TEXTURE, 0, 0, 0, 0, 176, 100, 256, 256);
    }
    @Override public List<Component> getTooltipStrings(WorldRecipes.Entry entry,IRecipeSlotsView slots,double x,double y){
        return x>=96 && x<120 && y>=39 && y<57 ? List.of(
                Component.literal(String.format(java.util.Locale.ROOT,"%,d AE",entry.cost())),
                entry.fixedTicks() > 0 ? Component.translatable("gui.ae2mm.world_machine.fixed_ticks", entry.fixedTicks())
                        : Component.translatable("gui.ae2mm.world_machine.base_seconds", entry.duration(0) / 20)) : List.of();
    }
}
