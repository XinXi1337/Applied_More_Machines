package com.appliedmoremachines;

import java.util.List;
import com.appliedmoremachines.production.MachineUpgradeRules;
import com.appliedmoremachines.FactoryUpgradeCards.Kind;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class FactoryGeneralUpgrades {
    public static final ResourceLocation SPEED = ResourceLocation.parse("mekanism_empowered_unleashed:upgrade_empowered_speed");
    public static final List<ResourceLocation> BATCH = List.of("basic", "vivid", "crystalline", "melodic", "stellar").stream()
            .map(tier -> ResourceLocation.parse("enderio_evolution:" + tier + "_batch_upgrade")).toList();
    private FactoryGeneralUpgrades() {}

    private static ResourceLocation id(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()); }

    static void enforceLimits(FactoryControllerBlockEntity owner) {
        if (!owner.isFormed()) return;
        int speed = Kind.EMPOWERED_SPEED.limit(), batch = Kind.BATCH.limit();
        for (var controller : FactoryUpgradeCards.controllers(owner)) {
            for (int slot : FactoryUpgradeCards.SHARED_SLOTS) {
                var stack = controller.getUpgrade(slot);
                var kind = FactoryUpgradeCards.type(stack);
                if (kind != Kind.EMPOWERED_SPEED && kind != Kind.BATCH || !MachineUpgradeRules.allowed(controller, stack)) continue;
                int kept = Math.min(stack.getCount(), kind == Kind.EMPOWERED_SPEED ? speed : batch);
                int excess = stack.getCount() - kept;
                if (kind == Kind.EMPOWERED_SPEED) speed -= kept;
                else batch = 0;
                if (excess > 0) MachineUpgradeRules.refund(controller, controller.removeItem(slot, excess));
            }
        }
    }

    public static int parallel(FactoryControllerBlockEntity owner, int base) {
        int speed = 0, bonus = 0;
        for (var controller : FactoryUpgradeCards.controllers(owner)) {
            for (int slot : FactoryUpgradeCards.SHARED_SLOTS) {
                var stack = controller.getUpgrade(slot);
                if (stack.isEmpty() || !MachineUpgradeRules.allowed(controller, stack)) continue;
                var id = id(stack);
                if (SPEED.equals(id)) speed += stack.getCount();
                int tier = BATCH.indexOf(id);
                if (tier >= 0 && bonus == 0) {
                    bonus = Math.min(Kind.BATCH.limit(), stack.getCount()) * (4 << tier);
                }
            }
        }
        return compound(base, bonus, speed);
    }

    public static int compound(int base, int bonus, int speed) {
        return java.math.BigDecimal.valueOf((long) base + bonus)
                .multiply(new java.math.BigDecimal("1.05").pow(Math.clamp(speed, 0, Kind.EMPOWERED_SPEED.limit())))
                .min(java.math.BigDecimal.valueOf(Integer.MAX_VALUE)).intValue();
    }
}
