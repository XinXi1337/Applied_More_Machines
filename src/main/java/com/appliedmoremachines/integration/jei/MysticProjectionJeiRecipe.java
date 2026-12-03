package com.appliedmoremachines.integration.jei;

import com.appliedmoremachines.structure.MysticProjectionStructure;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

record MysticProjectionJeiRecipe(MysticProjectionStructure structure, List<ItemStack> materials) {
    static MysticProjectionJeiRecipe create() {
        return create(MysticProjectionStructure.definition());
    }

    static MysticProjectionJeiRecipe create(MysticProjectionStructure structure) {
        Map<ResourceLocation, Integer> counts = new TreeMap<>();
        for (var cell : structure.cells()) {
            counts.merge(BuiltInRegistries.BLOCK.getKey(cell.state().getBlock()), cell.materialCount(), Integer::sum);
        }
        var materials = counts.entrySet().stream()
                .map(entry -> new ItemStack(BuiltInRegistries.BLOCK.get(entry.getKey()), entry.getValue()))
                .toList();
        return new MysticProjectionJeiRecipe(structure, materials);
    }
}
