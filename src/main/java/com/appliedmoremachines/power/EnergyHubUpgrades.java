package com.appliedmoremachines.power;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public enum EnergyHubUpgrades {
    SPEED(4, 0, "加速卡：增加0.1发电效率，可安装4", fixed(1, "ae2:speed_card")),
    OVERLOAD(4, 0, "陨石超频卡：增加0.2发电效率，可安装4", fixed(2, "ae2cs:overload_card")),
    ENERGY(4, 2, "能源卡：增加0.1存电倍率，可安装4", fixed(1, "ae2:energy_card")),
    GREATER_ENERGY(4, 2, "大型能源卡：增加0.2存电倍率，可安装4", fixed(2, "megacells:greater_energy_card")),
    MEK_SPEED(16, 0, "速度升级：增加0.1发电效率，可安装16", fixed(1, "mekanism:upgrade_speed")),
    MEK_ENERGY(16, 1, "能量升级：增加0.1发电倍率，可安装16", fixed(1, "mekanism:upgrade_energy")),
    STELLAR(32, 1, "批处理升级插件（恒星／旋律／晶化／生动／基础合金）：增加0.5/0.4/0.3/0.2/0.1发电倍率，可安装32",
            tier(1, 1, "enderio_evolution:basic_batch_upgrade"), tier(2, 2, "enderio_evolution:vivid_batch_upgrade"),
            tier(3, 3, "enderio_evolution:crystalline_batch_upgrade"), tier(4, 4, "enderio_evolution:melodic_batch_upgrade"),
            tier(5, 5, "enderio_evolution:stellar_batch_upgrade")),
    IF_SPEED(1, 0, "插件速度1-6：增加0.1/0.2/0.3/0.4/0.5/0.6发电效率，可安装1", industrial("speed", 1)),
    IF_EFFICIENCY(1, 0, "插件效率1-6：增加0.1/0.2/0.3/0.4/0.5/0.6发电效率，可安装1", industrial("efficiency", 1)),
    IF_PROCESSING(1, 1, "插件加工1-6：增加0.1/0.2/0.3/0.4/0.5/0.6发电倍率，可安装1", industrial("processing", 1)),
    IF_ENERGY(1, 2, "插件能量1-6：增加1.0/2.0/3.0/4.0/5.0/60.0存电倍率，可安装1", industrial("energy", 10, 600)),
    JDTE_OVERCLOCK(1, 0, "超频升级/顶级超频升级：增加1.0/10.0/发电效率，可安装1",
            tier(1, 10, "jdte:overclock_upgrade"), tier(2, 100, "jdte:ultimate_overclock_upgrade")),
    JDTE_CAPACITY(1, 2, "容量升级/顶级容量升级：增加5.0/50.0存电倍率，可安装1",
            tier(1, 50, "jdte:capacity_upgrade"), tier(2, 500, "jdte:ultimate_capacity_upgrade")),
    LIGHTNING_MODULE(1, 2, "能量模块T1/T2/T3：增加1.0/10.0/100.0存电倍率，可安装1",
            tier(1, 10, "ae2lt:energy_module_t1"), tier(2, 100, "ae2lt:energy_module_t2"), tier(3, 1000, "ae2lt:energy_module_t3")),
    MEK_UNIT(8, 2, "能量单元：增加1.0存电倍率，可安装8", fixed(10, "mekanism:module_energy_unit")),
    STACK(8, -1, "堆叠升级：放满八张生效，可以使机器堆叠提升到8", fixed(0, "mekanism_extras:upgrade_stack")),
    EMPOWERED_SPEED(8, 0, -1, Component.translatable("gui.ae2mm.energy_hub.cards.empowered_speed"),
            fixed(2, "mekanism_empowered_unleashed:upgrade_empowered_speed")),
    EMPOWERED_ENERGY(8, 1, 2, Component.translatable("gui.ae2mm.energy_hub.cards.empowered_energy"),
            fixed(2, "mekanism_empowered_unleashed:upgrade_empowered_energy"));

    public static final List<EnergyHubUpgrades> ALL = List.of(values());
    public static final long MAX_CAPACITY = EnergyHubData.CAPACITY * (10L + ALL.stream().filter(family -> family.affects(2))
            .mapToInt(family -> family.limit * family.tiers.stream().mapToInt(Tier::bonus).max().orElse(0)).sum()) / 10;
    public record Tier(int level, int bonus, List<ResourceLocation> ids) {
        public List<Item> items() { return ids.stream().flatMap(id -> BuiltInRegistries.ITEM.getOptional(id).stream()).toList(); }
    }

    private final int limit;
    private final int stat;
    private final int secondaryStat;
    private final Component description;
    private final List<Tier> tiers;

    EnergyHubUpgrades(int limit, int stat, String description, Tier... tiers) {
        this(limit, stat, -1, Component.literal(description), tiers);
    }

    EnergyHubUpgrades(int limit, int stat, int secondaryStat, Component description, Tier... tiers) {
        this.limit = limit;
        this.stat = stat;
        this.secondaryStat = secondaryStat;
        this.description = description;
        this.tiers = List.of(tiers);
    }

    public int limit() { return limit; }
    public Component description() { return description; }
    private boolean affects(int index) { return stat == index || secondaryStat == index; }
    public static List<EnergyHubUpgrades> displayOrder() {
        var ordered = new ArrayList<>(ALL);
        ordered.remove(STACK);
        ordered.add(ordered.indexOf(ENERGY) + 1, STACK);
        return ordered.stream().filter(f -> !f.available().isEmpty()).toList();
    }
    public List<Tier> available() { return tiers.stream().filter(t -> !t.items().isEmpty()).toList(); }
    public Tier tier(int level) { return tiers.stream().filter(t -> t.level() == level).findFirst().orElse(null); }
    public Tier tier(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return tiers.stream().filter(t -> t.ids().contains(id)).findFirst().orElse(null);
    }

    public static int[] stats(List<ItemStack> installed) {
        int[] stats = {10, 10, 10};
        for (var family : ALL) {
            var tier = family.installedTier(installed);
            if (tier == null) continue;
            int bonus = tier.bonus() * family.installedCount(installed);
            for (int index = 0; index < stats.length; index++) if (family.affects(index)) stats[index] += bonus;
        }
        return stats;
    }

    public Tier installedTier(List<ItemStack> stacks) {
        for (var stack : stacks) {
            var tier = tier(stack);
            if (tier != null) return tier;
        }
        return null;
    }

    public int installedCount(List<ItemStack> stacks) {
        var selected = installedTier(stacks);
        if (selected == null) return 0;
        return Math.min(limit, stacks.stream().filter(s -> tier(s) == selected).mapToInt(ItemStack::getCount).sum());
    }

    private static Tier fixed(int bonus, String id) { return tier(1, bonus, id); }
    private static Tier tier(int level, int bonus, String... ids) {
        return new Tier(level, bonus, Arrays.stream(ids).map(ResourceLocation::parse).toList());
    }

    private static Tier[] industrial(String kind, int factor) {
        return industrial(kind, factor, 6 * factor);
    }
    private static Tier[] industrial(String kind, int factor, int lastBonus) {
        var result = new Tier[6];
        for (int level = 1; level <= result.length; level++) {
            String name = kind + "_addon_";
            var ids = new ArrayList<String>();
            if (level <= 2) ids.add("industrialforegoing:" + name + "tier_" + level);
            ids.add("industrialforegoingextra:" + name + level);
            ids.add("ifeu:" + name + level);
            result[level - 1] = tier(level, level == result.length ? lastBonus : factor * level, ids.toArray(String[]::new));
        }
        return result;
    }
}
