package com.appliedmoremachines.structure;

import appeng.api.stacks.AEItemKey;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;

public final class StructureUnlocks extends SavedData {
    public enum Structure implements StringRepresentable {
        MYSTIC("ae_mystic_projection_factory"), ENERGY("ae_energy_hub"), TOWER("ae_immersive_tower");
        private final String id;
        Structure(String id) { this.id = id; }
        @Override public String getSerializedName() { return id; }
    }

    public static Structure structureOnPage(int page, boolean platformAvailable) {
        if (page < 1) return null;
        int index = page - 1 + (platformAvailable ? 0 : 1);
        return index >= 0 && index < Structure.values().length ? Structure.values()[index] : null;
    }

    private final Map<UUID, EnumSet<Structure>> unlocked = new HashMap<>();
    private static final Map<net.minecraft.world.item.crafting.RecipeManager, Catalog> CATALOG = new WeakHashMap<>();
    private record Catalog(Object loaded, Map<Structure, Map<AEItemKey, Long>> costs) {}

    public static Map<AEItemKey, Long> price(ServerLevel level, Structure structure) {
        var manager = level.getRecipeManager();
        if (manager == null || !net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE.containsKey(
                net.minecraft.resources.ResourceLocation.parse("ae2mm:unlock"))) return Map.of();
        var loaded = manager.getRecipes();
        var catalog = CATALOG.get(manager);
        if (catalog == null || catalog.loaded() != loaded) {
            var costs = new EnumMap<Structure, Map<AEItemKey, Long>>(Structure.class);
            for (var holder : manager.getAllRecipesFor(StructureUnlockRecipe.TYPE.get())) {
                var rule = holder.value();
                var target = structureOnPage(rule.page(), com.appliedmoremachines.occultism.OccultismRecipes.loaded());
                if (target == null) continue;
                var sum = costs.computeIfAbsent(target, key -> new LinkedHashMap<>());
                for (var cost : rule.materials()) if (cost.item() != Items.AIR)
                    sum.merge(AEItemKey.of(cost.item()), (long)cost.count(), Math::addExact);
            }
            costs.replaceAll((key, value) -> Collections.unmodifiableMap(value));
            catalog = new Catalog(loaded, costs);
            CATALOG.put(manager, catalog);
        }
        return catalog.costs().getOrDefault(structure, Map.of());
    }

    private static StructureUnlocks data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(
                StructureUnlocks::new, StructureUnlocks::load), "ae2mm_structure_unlocks");
    }

    public static boolean allowed(ServerLevel level, UUID player, Structure structure) {
        return price(level, structure).isEmpty() || player != null && data(level).unlocked
                .getOrDefault(player, EnumSet.noneOf(Structure.class)).contains(structure);
    }

    public static boolean grant(ServerLevel level, UUID player, Structure structure) {
        var data = data(level);
        if (!data.unlocked.computeIfAbsent(player, key -> EnumSet.noneOf(Structure.class)).add(structure)) return false;
        data.setDirty();
        return true;
    }

    public static Component missing(Map<AEItemKey, Long> missing) {
        var items = Component.empty();
        missing.forEach((key, count) -> {
            if (!items.getSiblings().isEmpty()) items.append(Component.translatable("gui.ae2mm.factory.upgrades.material_separator"));
            items.append(key.getDisplayName()).append(" ×" + count);
        });
        return Component.translatable("gui.ae2mm.structure_unlock.missing", items).withStyle(ChatFormatting.RED);
    }

    static StructureUnlocks load(CompoundTag tag, HolderLookup.Provider registries) {
        var result = new StructureUnlocks();
        for (var row : tag.getList("Players", Tag.TAG_COMPOUND)) if (row instanceof CompoundTag entry && entry.hasUUID("Player")) {
            var values = EnumSet.noneOf(Structure.class);
            int bits = entry.getInt("Unlocked");
            for (var structure : Structure.values()) if ((bits & (1 << structure.ordinal())) != 0) values.add(structure);
            result.unlocked.put(entry.getUUID("Player"), values);
        }
        return result;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var players = new ListTag();
        unlocked.forEach((uuid, values) -> {
            var player = new CompoundTag();
            player.putUUID("Player", uuid);
            int bits = 0;
            for (var value : values) bits |= 1 << value.ordinal();
            player.putInt("Unlocked", bits);
            players.add(player);
        });
        tag.put("Players", players);
        return tag;
    }
}
