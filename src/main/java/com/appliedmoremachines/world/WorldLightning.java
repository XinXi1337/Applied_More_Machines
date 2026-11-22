package com.appliedmoremachines.world;

import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import com.moakiee.ae2lt.lightning.LightningTransformRecipe;
import com.moakiee.ae2lt.lightning.strike.LightningStrikeRecipe;

final class WorldLightning {
    static void collect(List<WorldRecipes.Entry> entries, String id, Recipe<?> recipe, Level level) {
        var needs=new ArrayList<WorldRecipes.Need>(); int priority=0;
        if(recipe instanceof LightningTransformRecipe t){
            priority=t.priority();
            for(var input:t.inputs())needs.add(new WorldRecipes.Need(input.ingredient(),input.count(),true,ItemStack.EMPTY));
        }else if(recipe instanceof LightningStrikeRecipe s){
            boolean[] occupied = new boolean[9];
            occupied[4] = true;
            boolean planar = true;
            for (var requirement : s.requirements()) {
                var offset = requirement.offset();
                if (offset.getY() != 0 || Math.abs(offset.getX()) > 1 || Math.abs(offset.getZ()) > 1) {
                    planar = false;
                    break;
                }
                int cell = (offset.getZ() + 1) * 3 + offset.getX() + 1;
                if (occupied[cell]) { planar = false; break; }
                occupied[cell] = true;
            }
            needs.add(new WorldRecipes.Need(Ingredient.of(s.centerInput()), 1, true, ItemStack.EMPTY, planar ? 4 : -1));
            for (var requirement : s.requirements()) {
                var offset = requirement.offset();
                int cell = planar ? (offset.getZ() + 1) * 3 + offset.getX() + 1 : -1;
                needs.add(new WorldRecipes.Need(Ingredient.of(requirement.block()), 1, requirement.consume(), ItemStack.EMPTY, cell));
            }
        }else return;
        entries.add(new WorldRecipes.Entry(id,WorldRecipes.Kind.LIGHTNING,needs,List.of(recipe.getResultItem(level.registryAccess())),null,priority));
    }
}
