package com.appliedmoremachines.world;

import cy.jdkdigital.productivebees.common.recipe.BeeConversionRecipe;
import cy.jdkdigital.productivebees.init.ModDataComponents;
import cy.jdkdigital.productivebees.util.BeeCreator;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.*;
import java.util.ArrayList;
import java.util.List;

final class WorldBees {
    static void collect(List<WorldRecipes.Entry> entries,String id, Recipe<?> value) {
        if (!(value instanceof BeeConversionRecipe recipe)) return;
        var source=recipe.source.get(); var result=recipe.result.get();
        if(source==null || result==null) return;
        var in=BeeCreator.getSpawnEgg(source.getBeeType());
        var out=BeeCreator.getSpawnEgg(result.getBeeType());
        if(in.isEmpty() || out.isEmpty()) return;
        entries.add(new WorldRecipes.Entry(id, WorldRecipes.Kind.BEE,List.of(new WorldRecipes.Need(Ingredient.of(in),1,true,in),
                WorldRecipes.Need.of(recipe.item)),List.of(out),null,0));
    }

    static void collectRadioactive(List<WorldRecipes.Entry> entries) {
        var radioactive = ResourceLocation.parse("productivebees:radioactive");
        var wasted = ResourceLocation.parse("productivebees:wasted_radioactive");
        var in = BeeCreator.getSpawnEgg(radioactive);
        var out = BeeCreator.getSpawnEgg(wasted);
        var comb = WorldRecipes.item("productivebees:configurable_comb");
        if (in.isEmpty() || out.isEmpty() || comb.isEmpty()) return;
        comb.set(ModDataComponents.BEE_TYPE.get(), radioactive);
        var needs = new ArrayList<WorldRecipes.Need>(9);
        needs.add(new WorldRecipes.Need(Ingredient.of(in), 1, true, in));
        var combStack = new WorldRecipes.Need(Ingredient.of(comb), 64, true, comb);
        for (int i = 0; i < 8; i++) needs.add(combStack);
        entries.add(new WorldRecipes.Entry("ae2mm:bee/wasted_radioactive", WorldRecipes.Kind.BEE,
                List.copyOf(needs), List.of(out), null, 0, 8_000_000));
    }
}
