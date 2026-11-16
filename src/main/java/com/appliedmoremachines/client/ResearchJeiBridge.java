package com.appliedmoremachines.client;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.world.item.ItemStack;

/** The optional JEI plugin supplies the implementation; the screen never links JEI classes. */
public final class ResearchJeiBridge {
    private static Consumer<List<ItemStack>> bookmarks;
    private ResearchJeiBridge() {}
    public static void bind(Consumer<List<ItemStack>> action) { bookmarks = action; }
    public static boolean available() { return bookmarks != null; }
    public static void bookmark(List<ItemStack> stacks) { if (bookmarks != null) bookmarks.accept(stacks); }
}
