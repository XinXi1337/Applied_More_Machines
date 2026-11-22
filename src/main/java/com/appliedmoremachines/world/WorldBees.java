package com.appliedmoremachines.world;

import cy.jdkdigital.productivebees.common.recipe.BeeConversionRecipe;
import cy.jdkdigital.productivebees.util.BeeCreator;
import net.minecraft.world.item.crafting.*;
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
}
