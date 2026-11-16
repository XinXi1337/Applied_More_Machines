package com.appliedmoremachines.adaptive;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Machine-owned progress. The note and its ritual data are never modified. */
public final class ResearchNoteDecoder {
    public static final int DURATION = 120;
    private ItemStack note = ItemStack.EMPTY;
    private List<ItemStack> materials = List.of();
    private int ticks;
    private boolean running;
    public boolean valid() { return materials.size() == 9; }
    public int ticks() { return ticks; }
    public boolean running() { return running; }
    public void bind(ItemStack stack) {
        if (stack.getCount() == note.getCount() && ItemStack.isSameItemSameComponents(note, stack)) return;
        reset(stack);
    }
    public void reset(ItemStack stack) {
        note = stack.copy(); materials = ResearchNotes.read(stack); ticks = 0; running = false;
    }
    public boolean start(boolean online) {
        if (!online || !valid() || running || ticks >= DURATION) return false;
        running = true; return true;
    }
    public boolean tick(boolean online) {
        if (!online || !valid() || !running) return false;
        ticks = Math.min(DURATION, ticks + 1);
        if (ticks == DURATION) running = false;
        return true;
    }
    public List<ItemStack> revealed(int elapsed) {
        if (!valid()) return List.of();
        return materials.subList(0, 3 + Math.clamp(elapsed, 0, DURATION) / 20).stream().map(ItemStack::copy).toList();
    }
    public CompoundTag save(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        if (valid()) {
            tag.put("Note", note.save(lookup)); tag.putInt("Ticks", ticks); tag.putBoolean("Running", running);
        }
        return tag;
    }
    public void load(CompoundTag tag, ItemStack stack, HolderLookup.Provider lookup) {
        reset(stack);
        if (!valid() || !ItemStack.isSameItemSameComponents(note, ItemStack.parseOptional(lookup, tag.getCompound("Note")))) return;
        ticks = Math.clamp(tag.getInt("Ticks"), 0, DURATION);
        running = tag.getBoolean("Running") && ticks < DURATION;
    }
}
