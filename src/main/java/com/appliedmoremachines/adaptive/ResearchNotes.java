package com.appliedmoremachines.adaptive;

import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Read the optional mod's authoritative generated-note data, including its legacy ID migration. */
public final class ResearchNotes {
    private static final ResourceLocation ITEM = ResourceLocation.parse("ae2lt:research_note");
    private ResearchNotes() {}
    public static boolean isNote(ItemStack stack) {
        return !stack.isEmpty() && ITEM.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }
    public static List<ItemStack> read(ItemStack stack) {
        if (!isNote(stack) || stack.getCount() != 1) return List.of();
        try {
            Object data = NativeRecipes.staticCall("com.moakiee.ae2lt.item.ResearchNoteItem", "getData", stack);
            if (data == null || (boolean)NativeRecipes.call(data, "consumed")) return List.of();
            var ids = (List<?>)NativeRecipes.call(data, "recipeItems");
            if (ids.size() != 9) return List.of();
            List<ItemStack> result = new ArrayList<>(9);
            for (Object value : ids) {
                if (!(value instanceof ResourceLocation id) || !BuiltInRegistries.ITEM.containsKey(id)) return List.of();
                var item = new ItemStack(BuiltInRegistries.ITEM.get(id));
                if (item.isEmpty()) return List.of();
                result.add(item);
            }
            return List.copyOf(result);
        } catch (RuntimeException | LinkageError error) {
            NativeRecipes.report(ITEM.toString(), error);
            return List.of();
        }
    }
}
