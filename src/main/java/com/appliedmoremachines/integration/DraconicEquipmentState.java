package com.appliedmoremachines.integration;

import com.brandon3055.draconicevolution.api.capability.DECapabilities;
import com.brandon3055.draconicevolution.api.capability.ModuleHost;
import com.brandon3055.draconicevolution.api.capability.PropertyProvider;
import com.brandon3055.draconicevolution.init.EquipCfg;
import com.brandon3055.draconicevolution.init.ItemData;
import com.brandon3055.draconicevolution.items.equipment.IModularItem;
import com.brandon3055.draconicevolution.items.equipment.IModularTieredItem;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** Keeps DE's blank equipment stable without clearing any persisted state. */
public final class DraconicEquipmentState {
    private DraconicEquipmentState() {}

    public interface HostState {
        void amm$bindEquipment(ItemStack stack);
        void amm$persistSelection(UUID identity);
    }

    public interface EnergyState {
        void amm$bindEquipment(ItemStack stack);
    }

    public static boolean isEquipment(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof IModularItem
                && BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("draconicevolution");
    }

    public static boolean hasHostData(ItemStack stack) {
        return stack.has(ItemData.PROVIDER_IDENTITY) || stack.has(ItemData.CONFIG_PROPERTIES) || stack.has(ItemData.MODULE_ENTITIES);
    }

    public static boolean isBlank(ItemStack stack) {
        return isEquipment(stack) && stack.getComponentsPatch().isEmpty() && !hasHostData(stack)
                && !stack.has(ItemData.MODULAR_ENERGY_CAPABILITY);
    }

    public static void persistSelection(PropertyProvider host, UUID identity) {
        if (host instanceof HostState bound) bound.amm$persistSelection(identity);
    }

    public static ItemStack activateSelection(ItemStack stack) {
        if (isEquipment(stack) && !hasSavedIdentity(stack)) {
            try (ModuleHost host = DECapabilities.getHost(stack)) {
                if (host != null) persistSelection(host, host.getIdentity());
            }
        }
        return stack;
    }

    public static boolean hasSavedIdentity(ItemStack stack) {
        return !isEquipment(stack) || stack.has(ItemData.PROVIDER_IDENTITY);
    }

    public static IModularTieredItem.AttributeData blankAttributes(ItemStack stack) {
        if (!isBlank(stack) || !(stack.getItem() instanceof IModularTieredItem item)) return null;
        try (ModuleHost host = DECapabilities.getHost(stack)) {
            if (host != null) return new IModularTieredItem.AttributeData(item.getAttackDamage(host, stack), 1);
        }
        return new IModularTieredItem.AttributeData(item.getItemTier().getAttackDamageBonus() * item.getDamageMultiplier() - 1, 1);
    }

    public static IModularItem.DestroySpeedData blankMining(ItemStack stack) {
        if (!isBlank(stack)) return null;
        float setting = 1;
        float aoe = 0;
        try (ModuleHost host = DECapabilities.getHost(stack)) {
            if (host != null && host.hasDecimal("mining_speed")) {
                float value = (float) host.getDecimal("mining_speed").getValue();
                setting = value * value;
            }
            if (host != null && host.hasInt("mining_aoe")) aoe = host.getInt("mining_aoe").getValue();
        }
        float speed = EquipCfg.energyHarvest > 0 ? 0 : aoe > 0 ? Math.min(setting, 1 / (1 + aoe * 10)) : setting;
        return new IModularItem.DestroySpeedData(speed, setting, aoe);
    }
}
