package com.appliedmoremachines.integration.jei;

import appeng.api.stacks.*;
import com.appliedmoremachines.client.FactoryControllerScreen;
import com.appliedmoremachines.client.FactoryProgressMask;
import com.appliedmoremachines.client.ImmersiveTowerScreen;
import com.appliedmoremachines.structure.ImmersiveTowerFormation;
import com.appliedmoremachines.tower.TowerRecipes;
import java.util.*;
import mezz.jei.api.*;
import mezz.jei.api.gui.builder.*;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.handlers.*;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.*;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

@JeiPlugin
public final class ImmersiveTowerJei implements IModPlugin {
    static final ResourceLocation STRUCTURE_ID=ResourceLocation.parse("ae2mm:ae_immersive_tower");
    static final RecipeType<MysticProjectionJeiRecipe> STRUCTURE=new RecipeType<>(STRUCTURE_ID,MysticProjectionJeiRecipe.class);
    static final RecipeType<TowerRecipes.Entry> PROCESSING=new RecipeType<>(ResourceLocation.parse("ae2mm:immersive_tower_processing"),TowerRecipes.Entry.class);
    @Override public ResourceLocation getPluginUid() { return STRUCTURE_ID; }
    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui=registration.getJeiHelpers().getGuiHelper();
        var icon=ImmersiveTowerIcon.INSTANCE;
        registration.addRecipeCategories(new MysticProjectionJeiCategory(false,true,icon),new Processing(icon,gui.createTickTimer(160,160,false)));
    }
    @Override public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(STRUCTURE,List.of(MysticProjectionJeiRecipe.create(ImmersiveTowerFormation.definition())));
        registration.addRecipes(PROCESSING,TowerRecipes.entries(Minecraft.getInstance().level));
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        ImmersiveTowerIcon.register(registration, STRUCTURE);
        ImmersiveTowerIcon.register(registration, PROCESSING);
    }
    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(ImmersiveTowerScreen.class,new IGuiContainerHandler<>() {
            @Override public Collection<IGuiClickableArea> getGuiClickableAreas(ImmersiveTowerScreen screen,double x,double y) {
                if (!screen.getMenu().getCarried().isEmpty()) return List.of();
                return List.of(new IGuiClickableArea() {
                    @Override public Rect2i getArea() { return new Rect2i(FactoryControllerScreen.RECIPE_AREA_X,
                            FactoryControllerScreen.RECIPE_AREA_Y,FactoryControllerScreen.RECIPE_AREA_WIDTH,FactoryControllerScreen.RECIPE_AREA_HEIGHT); }
                    @Override public void getTooltip(ITooltipBuilder tooltip) { tooltip.add(Component.translatable("gui.ae2mm.show_recipes")); }
                    @Override public void onClick(IFocusFactory focuses,IRecipesGui recipes) { recipes.showTypes(List.of(PROCESSING)); }
                });
            }
        });
    }
    private static final class Processing implements IRecipeCategory<TowerRecipes.Entry> {
        private static final ResourceLocation TEXTURE=ResourceLocation.parse("ae2mm:textures/gui/jei/ae_factory_jei.png");
        private final IDrawable icon;
        private final mezz.jei.api.gui.ITickTimer timer;
        private FactoryProgressMask progress;
        Processing(IDrawable icon, mezz.jei.api.gui.ITickTimer timer) { this.icon=icon; this.timer=timer; }
        @Override public RecipeType<TowerRecipes.Entry> getRecipeType() { return PROCESSING; }
        @Override public Component getTitle() { return Component.translatable("gui.ae2mm.immersive_tower.processing"); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 209; }
        @Override public int getHeight() { return 167; }
        @Override public ResourceLocation getRegistryName(TowerRecipes.Entry recipe) { return recipe.id(); }
        @Override public void setRecipe(IRecipeLayoutBuilder builder,TowerRecipes.Entry entry,IFocusGroup focus) {
            builder.moveRecipeTransferButton(181,34);
            var inputSlots = new ArrayList<IRecipeSlotBuilder>();
            for (int i=0;i<entry.inputs().size();i++) {
                var input=entry.inputs().get(i);
                var slot=slot(builder,RecipeIngredientRole.INPUT,13,i);
                values(slot,input.examples());
                inputSlots.add(slot);
                if (input.returned()) slot.addRichTooltipCallback((view,tooltip)->tooltip.add(Component.translatable("gui.ae2mm.immersive_tower.returned")));
            }
            var products=com.appliedmoremachines.factory.FactoryAmounts.of(entry.products()).entrySet().stream()
                    .map(part->new GenericStack(part.getKey(),part.getValue())).toList();
            int next=0;
            for (var product:products) values(slot(builder,RecipeIngredientRole.OUTPUT,144,next++),List.of(product));
            // Deterministic returns must be outputs so an encoded pattern can reuse them on the CPU.
            for (int index=0;index<entry.inputs().size();index++) {
                var input=entry.inputs().get(index);
                var returns=input.returned() ? input.examples() : input.examples().stream().filter(s->s.what() instanceof AEItemKey)
                        .map(s->{ var rem=((AEItemKey)s.what()).toStack().getCraftingRemainingItem();
                            return rem.isEmpty()?null:new GenericStack(AEItemKey.of(rem),s.amount()*rem.getCount()); }).filter(Objects::nonNull).toList();
                if (!returns.isEmpty()) {
                    boolean guaranteed=returns.size()==input.examples().size();
                    var slot=slot(builder,guaranteed ? RecipeIngredientRole.OUTPUT : RecipeIngredientRole.RENDER_ONLY,144,next++);
                    values(slot,returns);
                    if (guaranteed && returns.size()>1) builder.createFocusLink(inputSlots.get(index),slot);
                    slot.addRichTooltipCallback((view,tooltip)->tooltip.add(Component.translatable("gui.ae2mm.immersive_tower.returned")));
                }
            }
        }
        private static IRecipeSlotBuilder slot(IRecipeLayoutBuilder b,RecipeIngredientRole role,int x,int i) {
            return i<18 ? b.addSlot(role,x+i%3*18,57+i/3*18) : b.addSlot(role,-1000,-1000);
        }
        private static void values(IRecipeSlotBuilder slot,List<GenericStack> values) {
            if (values.getFirst().what() instanceof AEFluidKey) {
                var fluids=values.stream().map(s->((AEFluidKey)s.what()).toStack(Math.toIntExact(s.amount()))).toList();
                slot.addIngredientsUnsafe(fluids).setFluidRenderer(fluids.stream().mapToInt(s->s.getAmount()).max().orElse(1),false,16,16);
            } else slot.addItemStacks(values.stream().map(s->((AEItemKey)s.what()).toStack(Math.toIntExact(s.amount()))).toList());
        }
        @Override public void draw(TowerRecipes.Entry recipe,IRecipeSlotsView slots,GuiGraphics graphics,double x,double y) {
            graphics.blit(TEXTURE,0,0,0,0,getWidth(),getHeight(),256,256);
            if (progress==null) progress=new FactoryProgressMask(TEXTURE,80,65,48,36);
            progress.draw(graphics,0,0,timer.getValue()/160F);
        }
        @Override public void getTooltip(ITooltipBuilder tooltip,TowerRecipes.Entry recipe,IRecipeSlotsView slots,double x,double y) {
            if (x>=84 && x<124 && y>=69 && y<97) tooltip.add(Component.translatable("gui.ae2mm.factory_jei.round_cost","8,000"));
        }
    }
}
