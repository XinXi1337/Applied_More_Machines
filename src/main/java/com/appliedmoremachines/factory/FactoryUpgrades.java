package com.appliedmoremachines.factory;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.MEStorage;
import com.appliedmoremachines.factory.FactoryStructure.Upgrade;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public final class FactoryUpgrades {
    private FactoryUpgrades() {}

    public record Placement(BlockPos pos, BlockState state) {}
    public record Plan(Map<AEItemKey, Long> materials, List<Placement> blocks, List<BlockPos> generated) {}
    public record PlayerTake(int slot, ItemStack stack) {}
    public record Funding(Map<AEItemKey, Long> network, List<PlayerTake> player, Map<AEItemKey, Long> missing) {}

    public static int availableMask() {
        var structure = FactoryStructure.definition();
        int mask = 0;
        for (var upgrade : Upgrade.values()) if (structure.upgradeAvailable(upgrade)) mask |= upgrade.bit();
        return mask;
    }

    public static List<ItemStack> materialIcons(int selection) {
        Map<AEItemKey, Long> materials = new LinkedHashMap<>();
        for (var upgrade : Upgrade.values()) if ((selection & upgrade.bit()) != 0) {
            for (var cell : FactoryStructure.definition().upgradeCells(upgrade)) {
                if (!cell.generated()) {
                    var key = AEItemKey.of(BuiltInRegistries.BLOCK.get(cell.block()));
                    if (key != null) materials.merge(key, 1L, Long::sum);
                }
            }
        }
        return materials.entrySet().stream().map(e -> e.getKey().toStack(Math.toIntExact(e.getValue()))).toList();
    }

    public static Plan plan(FactoryStructure.View view, FactoryFormation formation, int selection) {
        if (formation == null || selection == 0) return null;
        var structure = FactoryStructure.definition();
        var materials = new LinkedHashMap<AEItemKey, Long>();
        var blocks = new ArrayList<Placement>();
        var generated = new ArrayList<BlockPos>();
        for (var upgrade : Upgrade.values()) if ((selection & upgrade.bit()) != 0) {
            if (!structure.upgradeAvailable(upgrade)) return null;
            for (var cell : structure.upgradeCells(upgrade)) {
                var pos = formation.position(cell.offset());
                if (!view.loaded(pos)) return null;
                if (cell.block().equals(view.block(pos))) {
                    if (cell.generated() && (!view.loaded(pos.below()) || !upgrade.machine.equals(view.block(pos.below())))) return null;
                    continue;
                }
                var current = view.state(pos);
                if (current == null || !current.isAir()) return null;
                if (cell.generated()) {
                    generated.add(pos);
                } else {
                    var state = cell.placementState(formation.quarterTurns());
                    var key = AEItemKey.of(state.getBlock());
                    if (key == null) return null;
                    materials.merge(key, 1L, Long::sum);
                    blocks.add(new Placement(pos, state));
                }
            }
        }
        return new Plan(Collections.unmodifiableMap(materials), List.copyOf(blocks), List.copyOf(generated));
    }

    public static Map<AEItemKey, Long> shortages(Plan plan, MEStorage storage, IActionSource source) {
        return new MaterialSources(storage, null, source).fund(plan).missing();
    }

    public static final class MaterialSources {
        private final MEStorage storage;
        private final Inventory inventory;
        private final IActionSource source;
        private final Map<Item, List<AEItemKey>> variantsByItem = new LinkedHashMap<>();

        public MaterialSources(MEStorage storage, Inventory inventory, IActionSource source) {
            this.storage = storage;
            this.inventory = inventory;
            this.source = source;
            if (storage != null) for (var entry : storage.getAvailableStacks()) {
                if (entry.getLongValue() > 0 && entry.getKey() instanceof AEItemKey key) {
                    variantsByItem.computeIfAbsent(key.getReadOnlyStack().getItem(), unused -> new ArrayList<>()).add(key);
                }
            }
        }

        public Funding fund(Plan plan) {
            return fund(plan.materials());
        }

        public Funding fund(Map<AEItemKey, Long> materials) {
            var network = new LinkedHashMap<AEItemKey, Long>();
            var player = new ArrayList<PlayerTake>();
            var missing = new LinkedHashMap<AEItemKey, Long>();
            materials.forEach((canonical, amount) -> {
                Item item = canonical.getReadOnlyStack().getItem();
                long left = takeNetwork(network, canonical, amount);
                for (var variant : variantsByItem.getOrDefault(item, List.of())) {
                    if (left == 0) break;
                    if (!canonical.equals(variant)) left = takeNetwork(network, variant, left);
                }
                if (inventory != null) {
                    for (int slot = 0; slot < inventory.items.size() && left > 0; slot++) {
                        left = takePlayer(player, slot, item, left);
                    }
                    if (left > 0) left = takePlayer(player, Inventory.SLOT_OFFHAND, item, left);
                }
                if (left > 0) missing.put(canonical, left);
            });
            return new Funding(Collections.unmodifiableMap(network), List.copyOf(player), Collections.unmodifiableMap(missing));
        }

        private long takeNetwork(Map<AEItemKey, Long> network, AEItemKey key, long left) {
            if (storage == null) return left;
            long amount = Math.clamp(storage.extract(key, left, Actionable.SIMULATE, source), 0, left);
            if (amount > 0) network.put(key, amount);
            return left - amount;
        }

        private long takePlayer(List<PlayerTake> player, int slot, Item item, long left) {
            var stack = inventory.getItem(slot);
            if (!stack.is(item)) return left;
            int amount = (int) Math.min(left, stack.getCount());
            player.add(new PlayerTake(slot, stack.copyWithCount(amount)));
            return left - amount;
        }
    }
}
