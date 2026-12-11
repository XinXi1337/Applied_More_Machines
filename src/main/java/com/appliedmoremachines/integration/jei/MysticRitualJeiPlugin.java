package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.AEEnergizingMenu;
import com.appliedmoremachines.client.FactoryControllerScreen;
import com.appliedmoremachines.client.MysticProjectionScreen;
import com.appliedmoremachines.occultism.OccultismRecipes;
import com.appliedmoremachines.occultism.PentacleRequirements;
import java.util.Collection;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.IFocusFactory;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;

@JeiPlugin
public final class MysticRitualJeiPlugin implements IModPlugin, IGuiContainerHandler<MysticProjectionScreen>, IGuiClickableArea {
    static final RecipeType<OccultismRecipes.Entry> TYPE = RecipeType.create("ae2mm", "mystic_rituals", OccultismRecipes.Entry.class);

    @Override public ResourceLocation getPluginUid() { return TYPE.getUid(); }
    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        if (OccultismRecipes.loaded()) registration.addRecipeCategories(new Category());
    }
    @Override public void registerRecipes(IRecipeRegistration registration) {
        if (OccultismRecipes.loaded()) registration.addRecipes(TYPE, OccultismRecipes.catalog(Minecraft.getInstance().level).entries());
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if (OccultismRecipes.loaded()) MysticPlatformIcon.register(registration, TYPE);
    }
    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if (OccultismRecipes.loaded()) registration.addGuiContainerHandler(MysticProjectionScreen.class, this);
    }
    @Override public Collection<IGuiClickableArea> getGuiClickableAreas(MysticProjectionScreen screen, double x, double y) {
        return screen.isRecipeAreaAvailable() ? List.of(this) : List.of();
    }
    @Override public Rect2i getArea() {
        return new Rect2i(FactoryControllerScreen.RECIPE_AREA_X, FactoryControllerScreen.RECIPE_AREA_Y,
                FactoryControllerScreen.RECIPE_AREA_WIDTH, FactoryControllerScreen.RECIPE_AREA_HEIGHT);
    }
    @Override public void getTooltip(ITooltipBuilder tooltip) {
        tooltip.add(Component.translatable("gui.ae2mm.show_recipes"));
    }
    @Override public void onClick(IFocusFactory focuses, IRecipesGui recipes) {
        recipes.showTypes(List.of(TYPE));
    }

    static final class Category implements IRecipeCategory<OccultismRecipes.Entry> {
        private static final ResourceLocation TEXTURE = ResourceLocation.parse("ae2mm:textures/gui/jei/ae_energizing_orb_jei.png");
        @Override public RecipeType<OccultismRecipes.Entry> getRecipeType() { return TYPE; }
        @Override public Component getTitle() { return Component.translatable("gui.ae2mm.mystic_projection.rituals"); }
        @Override public IDrawable getIcon() { return MysticPlatformIcon.INSTANCE; }
        @Override public int getWidth() { return 176; }
        @Override public int getHeight() { return 100; }
        @Override public ResourceLocation getRegistryName(OccultismRecipes.Entry entry) { return entry.id(); }

        @Override @SuppressWarnings("removal") public void setRecipe(IRecipeLayoutBuilder builder, OccultismRecipes.Entry entry, IFocusGroup focuses) {
            var level = Minecraft.getInstance().level;
            var activations = examples(level, entry.center());
            builder.addSlot(RecipeIngredientRole.INPUT, 44, 42).addItemStacks(activations);
            int[][] positions = AEEnergizingMenu.positions(true);
            for (int i = 0; i < Math.min(entry.materials().size(), positions.length); i++) {
                builder.addSlot(RecipeIngredientRole.INPUT, positions[i][0], positions[i][1]).addItemStacks(examples(level, entry.materials().get(i)));
            }
            if (!entry.tool().isEmpty()) {
                int[] pos = positions[positions.length - 1];
                builder.addSlot(RecipeIngredientRole.INPUT, pos[0], pos[1]).addItemStacks(examples(level, entry.tool())).addTooltipCallback(
                        (view, tooltip) -> tooltip.add(Component.translatable("gui.ae2mm.mystic_projection.tool_return")));
            }
            if (entry.named()) {
                var outputs = activations.stream().map(item -> OccultismRecipes.output(entry, item))
                        .filter(stack -> !stack.isEmpty()).toList();
                builder.addSlot(RecipeIngredientRole.OUTPUT, 148, 42).addItemStacks(outputs.isEmpty() ? List.of(entry.output()) : outputs);
            } else builder.addSlot(RecipeIngredientRole.OUTPUT, 148, 42).addItemStack(entry.output());
        }

        static List<ItemStack> examples(Level level, Ingredient ingredient) {
            var result = new java.util.ArrayList<ItemStack>();
            for (var stack : ingredient.getItems()) {
                var preferred = boundExample(level, ingredient, stack);
                if (result.stream().noneMatch(other -> ItemStack.matches(other, preferred))) result.add(preferred);
            }
            return result;
        }

        private static ItemStack boundExample(Level level, Ingredient ingredient, ItemStack stack) {
            var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            String prefix = "book_of_binding_bound_";
            if (level == null || !id.getNamespace().equals("occultism") || !id.getPath().startsWith(prefix)) return stack;
            var binding = ResourceLocation.fromNamespaceAndPath("ae2mm", "fixed_binding/" + id.getPath().substring(prefix.length()));
            return level.getRecipeManager().byKey(binding).map(holder -> holder.value().getResultItem(level.registryAccess()))
                    .filter(result -> result.is(stack.getItem()) && ingredient.test(result)).orElse(stack);
        }

        @Override public void draw(OccultismRecipes.Entry entry, IRecipeSlotsView slots, GuiGraphics graphics, double x, double y) {
            graphics.blit(TEXTURE, 0, 0, 0, 0, 176, 100, 176, 100);
            for (var p : AEEnergizingMenu.positions(true)) {
                graphics.fill(p[0], p[1], p[0] + 15, p[1] + 16, 0xffadb0c4);
            }
            int[][] inner = AEEnergizingMenu.positions(false);
            for (int i = 0; i < inner.length; i++) if (i != 4) {
                var p = inner[i];
                graphics.fill(p[0] - 1, p[1] - 1, p[0] + 17, p[1] + 17, 0xffcbccd4);
            }
            com.appliedmoremachines.client.EnergizingVisuals.progress(graphics, 108, 40, 1, 0xffffffff);
        }

        @Override @SuppressWarnings("removal") public List<Component> getTooltipStrings(OccultismRecipes.Entry entry,
                IRecipeSlotsView slots, double x, double y) {
            if (x < 108 || x >= 136 || y < 40 || y >= 60) return List.of();
            var tooltip = new java.util.ArrayList<Component>();
            tooltip.add(Component.translatable("gui.ae2mm.mystic_projection.energy", entry.energy()));
            tooltip.add(Component.translatable("gui.ae2mm.mystic_projection.speed", entry.ticks()));
            if (!entry.fire()) {
                tooltip.add(Component.translatable(net.minecraft.Util.makeDescriptionId("multiblock", entry.pentacle())));
                for (var stack : PentacleRequirements.select(entry, null).required()) tooltip.add(Component.translatable(
                        "gui.ae2mm.mystic_projection.material_amount", stack.getHoverName(), stack.getCount()));
            }
            return tooltip;
        }
    }
}
