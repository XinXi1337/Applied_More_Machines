package com.appliedmoremachines.client;

import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.items.FakeCoreItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Render-only snapshots: never replace a stack in an inventory or save animation state. */
@EventBusSubscriber(modid = AppliedMoreMachines.MOD_ID, value = Dist.CLIENT)
public final class FakeCoreAppearance {
    private static final List<Item> MINERALS = List.of(
            Items.COAL, Items.RAW_IRON, Items.IRON_INGOT, Items.IRON_NUGGET,
            Items.RAW_COPPER, Items.COPPER_INGOT, Items.RAW_GOLD, Items.GOLD_INGOT, Items.GOLD_NUGGET,
            Items.REDSTONE, Items.LAPIS_LAZULI, Items.DIAMOND, Items.EMERALD, Items.QUARTZ,
            Items.AMETHYST_SHARD, Items.NETHERITE_SCRAP, Items.NETHERITE_INGOT,
            Items.FLINT, Items.GLOWSTONE_DUST,
            Items.COAL_ORE, Items.DEEPSLATE_COAL_ORE, Items.IRON_ORE, Items.DEEPSLATE_IRON_ORE,
            Items.COPPER_ORE, Items.DEEPSLATE_COPPER_ORE, Items.GOLD_ORE, Items.DEEPSLATE_GOLD_ORE,
            Items.REDSTONE_ORE, Items.DEEPSLATE_REDSTONE_ORE, Items.LAPIS_ORE, Items.DEEPSLATE_LAPIS_ORE,
            Items.DIAMOND_ORE, Items.DEEPSLATE_DIAMOND_ORE, Items.EMERALD_ORE, Items.DEEPSLATE_EMERALD_ORE,
            Items.NETHER_GOLD_ORE, Items.NETHER_QUARTZ_ORE, Items.ANCIENT_DEBRIS,
            Items.COAL_BLOCK, Items.RAW_IRON_BLOCK, Items.IRON_BLOCK, Items.RAW_COPPER_BLOCK, Items.COPPER_BLOCK,
            Items.RAW_GOLD_BLOCK, Items.GOLD_BLOCK, Items.REDSTONE_BLOCK, Items.LAPIS_BLOCK,
            Items.DIAMOND_BLOCK, Items.EMERALD_BLOCK, Items.QUARTZ_BLOCK, Items.NETHERITE_BLOCK,
            Items.AMETHYST_BLOCK, Items.BUDDING_AMETHYST, Items.SMALL_AMETHYST_BUD,
            Items.MEDIUM_AMETHYST_BUD, Items.LARGE_AMETHYST_BUD, Items.AMETHYST_CLUSTER, Items.GLOWSTONE);
    private static final Random RANDOM = new Random();
    private static final Frame NORMAL = new Frame(), FAST = new Frame();
    private static long ticks;
    private static int factoryDepth, borrowedDepth;
    private static Player owner;

    private FakeCoreAppearance() {}

    @SubscribeEvent public static void tick(ClientTickEvent.Pre event) { ticks++; }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        owner = null; NORMAL.clear(); FAST.clear();
    }

    public static void inFactorySlot(Runnable draw) {
        factoryDepth++;
        try { draw.run(); } finally { factoryDepth--; }
    }

    /** Suppress nested borrowing if another item's custom renderer renders a core itself. */
    public static void renderBorrowed(Runnable draw) {
        borrowedDepth++;
        try { draw.run(); } finally { borrowedDepth--; }
    }

    public static ItemStack display(ItemStack original) {
        if (borrowedDepth > 0 || !FakeCoreItem.isCore(original)) return original;
        var player = Minecraft.getInstance().player;
        if (owner != player) { owner = player; NORMAL.clear(); FAST.clear(); }
        return (factoryDepth > 0 ? FAST : NORMAL).at(factoryDepth > 0 ? ticks : ticks / 20, player);
    }

    static List<ItemStack> candidates(Player player) {
        var pool = new ArrayList<ItemStack>();
        for (var item : MINERALS) pool.add(new ItemStack(item));
        for (var color : DyeColor.values()) pool.add(new ItemStack(DyeItem.byColor(color)));
        if (player != null) {
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                var stack = inventory.getItem(i);
                if (!stack.isEmpty() && !FakeCoreItem.isCore(stack)
                        && pool.stream().noneMatch(s -> ItemStack.isSameItemSameComponents(s, stack)))
                    pool.add(stack.copyWithCount(1));
            }
        }
        return pool;
    }

    static final class Frame {
        private long step = Long.MIN_VALUE;
        private ItemStack shown = ItemStack.EMPTY;
        void clear() { step = Long.MIN_VALUE; shown = ItemStack.EMPTY; }
        ItemStack at(long now, Player player) {
            if (now != step || shown.isEmpty()) {
                var pool = candidates(player);
                var previous = shown.getItem();
                pool.removeIf(s -> s.getItem() == previous);
                shown = pool.get(RANDOM.nextInt(pool.size()));
                step = now;
            }
            return shown.copy();
        }
    }
}
