package com.appliedmoremachines.world;

import com.moakiee.ae2lt.config.AE2LTCommonConfig;
import com.moakiee.ae2lt.item.FixedInfiniteCellItem;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

final class WorldResearchExplosion {
    static final String ID = "ae2mm:overload_tnt_mysterious_cell";

    private WorldResearchExplosion() {}

    static void collect(List<WorldRecipes.Entry> entries) {
        if (!AE2LTCommonConfig.easterEggEnabled()) return;
        var trigger = net.minecraft.resources.ResourceLocation.tryParse(AE2LTCommonConfig.easterEggItem());
        if (trigger == null) return;
        var catalyst = WorldRecipes.item(trigger.toString());
        var tnt = WorldRecipes.item("ae2lt:overload_tnt");
        var output = WorldRecipes.item("ae2lt:mysterious_cell");
        if (catalyst.isEmpty() || tnt.isEmpty() || output.isEmpty()) return;
        entries.add(new WorldRecipes.Entry(ID, WorldRecipes.Kind.EXPLOSION,
                List.of(WorldRecipes.Need.of(Ingredient.of(tnt)), WorldRecipes.Need.of(Ingredient.of(catalyst))),
                List.of(output), null, 0));
    }

    static void initialize(ItemStack output) {
        FixedInfiniteCellItem.initializeOuterCell(output);
    }

    static int researchWeight() {
        return AE2LTCommonConfig.easterEggWeight();
    }
}
