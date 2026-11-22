package com.appliedmoremachines;

import dev.shadowsoffire.apotheosis.advancements.EquippedItemTrigger;
import dev.shadowsoffire.apotheosis.affix.AffixHelper;
import dev.shadowsoffire.apotheosis.loot.LootCategory;
import dev.shadowsoffire.apotheosis.socket.gem.GemItem;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

public final class SalvageProgress extends SavedData {
    private static final String PROTECTED = "ae2mm_salvage_protected";
    private final Set<UUID> initialized = new HashSet<>();
    private final Map<UUID, Set<String>> deferred = new HashMap<>();

    public static void registerEvents() {
        NeoForge.EVENT_BUS.addListener(SalvageProgress::onEquip);
        NeoForge.EVENT_BUS.addListener(SalvageProgress::onLogin);
    }

    static boolean gear(ItemStack stack) {
        return !stack.isEmpty() && !(stack.getItem() instanceof GemItem)
                && (stack.has(dev.shadowsoffire.apotheosis.Apoth.Components.RARITY) || stack.has(dev.shadowsoffire.apotheosis.Apoth.Components.AFFIXES))
                && (AffixHelper.getRarity(stack).isBound() || AffixHelper.hasAffixes(stack))
                && !LootCategory.forItem(stack).isNone();
    }
    static boolean eligible(ItemStack stack, boolean gems) { return gear(stack) || gems && stack.getItem() instanceof GemItem; }
    static boolean protectedItem(ItemStack s) {
        return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(PROTECTED);
    }
    private static void protect(ItemStack s) {
        if (gear(s) && !protectedItem(s)) CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.putBoolean(PROTECTED, true));
    }
    private static void onEquip(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            var worn = player.getItemBySlot(event.getSlot());
            if (gear(worn) && acceptsSlot(worn, event.getSlot())) protect(worn);
        }
    }
    static EquipmentSlot slot(ItemStack stack) {
        if (stack.getItem() instanceof Equipable wearable) return wearable.getEquipmentSlot();
        return EquipmentSlot.MAINHAND;
    }
    private static boolean acceptsSlot(ItemStack stack, EquipmentSlot slot) {
        var expected = slot(stack);
        return expected == slot || expected == EquipmentSlot.MAINHAND && slot == EquipmentSlot.OFFHAND;
    }
    private static SalvageProgress get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(SalvageProgress::new, SalvageProgress::load), "ae2mm_salvage_progress");
    }
    static void firstInventoryUse(ServerPlayer player) {
        var data = get(player.server);
        if (!data.initialized.add(player.getUUID())) return;
        for (int i=0; i<player.getInventory().getContainerSize(); i++) protect(player.getInventory().getItem(i));
        player.getInventory().setChanged();
        data.setDirty();
    }
    static void credit(MinecraftServer server, UUID actor, ItemStack item) {
        if (actor == null || !gear(item)) return;
        var player = server.getPlayerList().getPlayer(actor);
        for (var holder : server.getAdvancements().getAllAdvancements()) {
            var id = holder.id();
            if (!id.getNamespace().equals("apotheosis") || !id.getPath().startsWith("progression/")) continue;
            for (var criterion : holder.value().criteria().entrySet()) {
                if (!(criterion.getValue().triggerInstance() instanceof EquippedItemTrigger.TriggerInstance equipped)
                        || !equipped.matches(slot(item), item)) continue;
                String name = criterion.getKey();
                if (player != null) player.getAdvancements().award(holder, name);
                else {
                    var data = get(server);
                    if (data.deferred.computeIfAbsent(actor, k -> new HashSet<>()).add(id + "|" + name)) data.setDirty();
                }
            }
        }
    }
    private static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        var data = get(p.server);
        var due = data.deferred.remove(p.getUUID());
        if (due == null) return;
        for (var entry : due) {
            int sep = entry.indexOf('|');
            if (sep < 1) continue;
            var id = ResourceLocation.tryParse(entry.substring(0,sep));
            var h = id == null ? null : p.server.getAdvancements().get(id);
            var key = entry.substring(sep+1);
            if (h != null && h.value().criteria().containsKey(key) && h.value().criteria().get(key).triggerInstance() instanceof EquippedItemTrigger.TriggerInstance)
                p.getAdvancements().award(h,key);
        }
        data.setDirty();
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        var users = new CompoundTag();
        initialized.forEach(id -> users.putBoolean(id.toString(), true)); tag.put("Initialized", users);
        var pending = new CompoundTag();
        deferred.forEach((id, set) -> { var list=new ListTag();set.forEach(s -> list.add(StringTag.valueOf(s)));pending.put(id.toString(),list); });
        tag.put("Pending",pending);return tag;
    }
    private static SalvageProgress load(CompoundTag tag, HolderLookup.Provider lookup) {
        var data=new SalvageProgress();
        for (var key : tag.getCompound("Initialized").getAllKeys()) data.initialized.add(UUID.fromString(key));
        var pending=tag.getCompound("Pending");
        for (var key : pending.getAllKeys()) {
            var set=new HashSet<String>();pending.getList(key,Tag.TAG_STRING).forEach(t -> set.add(t.getAsString()));
            data.deferred.put(UUID.fromString(key),set);
        }
        return data;
    }
}
