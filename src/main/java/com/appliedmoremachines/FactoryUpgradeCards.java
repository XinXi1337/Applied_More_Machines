package com.appliedmoremachines;

import appeng.core.definitions.AEItems;
import com.appliedmoremachines.production.MachineUpgradeRules;
import com.appliedmoremachines.factory.FactoryStructure;
import com.appliedmoremachines.factory.FactoryMachineTiers;
import com.appliedmoremachines.factory.FactoryStructures;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Upgrade admission and combined metrics shared by both factory controllers. */
public final class FactoryUpgradeCards {
    private static final ResourceLocation OVERLOAD_CARD = id("ae2cs:overload_card");
    private static final ResourceLocation MEKANISM_SPEED = id("mekanism:upgrade_speed");
    private static final ResourceLocation MEKANISM_SPEED_LEGACY = id("mekanism:speed_upgrade");
    private static final ResourceLocation MEKANISM_STACK = id("mekanism_extras:upgrade_stack");
    private static final ResourceLocation MEKANISM_STACK_LEGACY = id("mekanism:upgrade_stack");
    private static final ResourceLocation MEKANISM_STACK_LEGACY_2 = id("mekanism:stack_upgrade");
    private static final ResourceLocation CREATIVE = id("mekanism_extras:upgrade_creative");
    static final List<Integer> SHARED_SLOTS = List.of(0, 1, FactoryControllerBlockEntity.GENERAL_SLOT);

    public enum Kind {
        AE_SPEED(4, "item.ae2.speed_card", 10, 64, 0.5D),
        OVERLOAD(4, "gui.ae2mm.overload_card", 20, 256, 1.0D),
        MEKANISM_SPEED(16, "item.mekanism.upgrade_speed", 2, 128, 0.1D),
        MEKANISM_STACK(8, "item.mekanism_extras.upgrade_stack", 0, 0, 0.0D),
        EMPOWERED_SPEED(8, "gui.ae2mm.factory.empowered_speed", 0, 0, 0.0D),
        BATCH(32, "gui.ae2mm.factory.batch_upgrade", 0, 0, 0.0D);

        private final int limit;
        private final String translationKey;
        private final int ticksReduction;
        private final int parallel;
        private final double secondsReduction;

        Kind(int limit, String translationKey, int ticksReduction, int parallel, double secondsReduction) {
            this.limit = limit;
            this.translationKey = translationKey;
            this.ticksReduction = ticksReduction;
            this.parallel = parallel;
            this.secondsReduction = secondsReduction;
        }

        public int limit() { return limit; }
        public int ticksReduction() { return ticksReduction; }
        public int parallel() { return parallel; }
        public double secondsReduction() { return secondsReduction; }
        public Component label() { return Component.translatable(translationKey); }
    }

    private FactoryUpgradeCards() {}

    public static boolean creativeAvailable(Level level) {
        return MachineUpgradeRules.available(level, MachineUpgradeRules.FACTORY, CREATIVE.toString());
    }

    public static boolean isCreativeCard(ItemStack stack) {
        return !stack.isEmpty() && CREATIVE.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    public static boolean creative(FactoryControllerBlockEntity owner) {
        if (!owner.isFormed()) return false;
        if (!MachineUpgradeRules.allowed(owner.getLevel(), MachineUpgradeRules.FACTORY, CREATIVE)) return false;
        if (owner.isUpgradeController()) return isCreativeCard(owner.getUpgrade(FactoryControllerBlockEntity.CREATIVE_SLOT));
        var level = owner.getLevel();
        var right = owner.formation().position(FactoryStructure.definition().controllerOffsets().get(1));
        return level != null && level.hasChunkAt(right) && level.getBlockEntity(right) instanceof FactoryControllerBlockEntity controller
                && owner.formation().equals(controller.formation()) && isCreativeCard(controller.getUpgrade(FactoryControllerBlockEntity.CREATIVE_SLOT));
    }

    public static boolean available(Kind kind) {
        return available(null, kind);
    }

    public static boolean available(Level level, Kind kind) {
        List<ResourceLocation> ids = switch (kind) {
            case AE_SPEED -> List.of(AEItems.SPEED_CARD.id());
            case OVERLOAD -> List.of(OVERLOAD_CARD);
            case MEKANISM_SPEED -> List.of(MEKANISM_SPEED, MEKANISM_SPEED_LEGACY);
            case MEKANISM_STACK -> List.of(MEKANISM_STACK, MEKANISM_STACK_LEGACY, MEKANISM_STACK_LEGACY_2);
            case EMPOWERED_SPEED -> List.of(FactoryGeneralUpgrades.SPEED);
            case BATCH -> FactoryGeneralUpgrades.BATCH;
        };
        for (var id : ids) if (MachineUpgradeRules.available(level, MachineUpgradeRules.FACTORY, id.toString())) return true;
        return false;
    }

    public static boolean standardSlot(Level level, boolean right, int slot) {
        if (right && slot == 1 && !available(Kind.MEKANISM_STACK)) return false;
        for (var kind : Kind.values()) {
            if (available(level, kind)) return true;
        }
        return false;
    }

    public static Kind type(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.is(AEItems.SPEED_CARD.asItem())) return Kind.AE_SPEED;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (OVERLOAD_CARD.equals(id)) return Kind.OVERLOAD;
        if (MEKANISM_SPEED.equals(id) || MEKANISM_SPEED_LEGACY.equals(id)) return Kind.MEKANISM_SPEED;
        if (MEKANISM_STACK.equals(id) || MEKANISM_STACK_LEGACY.equals(id)
                || MEKANISM_STACK_LEGACY_2.equals(id)) return Kind.MEKANISM_STACK;
        if (FactoryGeneralUpgrades.SPEED.equals(id)) return Kind.EMPOWERED_SPEED;
        if (FactoryGeneralUpgrades.BATCH.contains(id)) return Kind.BATCH;
        return null;
    }

    public static boolean canAccept(FactoryControllerBlockEntity owner, int slot, ItemStack stack) {
        if (!MachineUpgradeRules.allowed(owner, stack)) return false;
        if (slot == FactoryControllerBlockEntity.CREATIVE_SLOT) return owner.upgradeSlotEnabled(slot) && isCreativeCard(stack);
        Kind kind = type(stack);
        if (kind == null || !SHARED_SLOTS.contains(slot)
                || !owner.upgradeSlotEnabled(slot)) return false;

        ItemStack current = owner.getUpgrade(slot);
        if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current, stack)) return false;

        for (FactoryControllerBlockEntity controller : controllers(owner)) {
            for (int localSlot : SHARED_SLOTS) {
                if (controller == owner && localSlot == slot) continue;
                if (type(controller.getUpgrade(localSlot)) == kind) return false;
            }
        }
        return true;
    }

    public static int count(FactoryControllerBlockEntity owner, Kind kind) {
        int total = 0;
        for (FactoryControllerBlockEntity controller : controllers(owner)) {
            for (int slot : SHARED_SLOTS) {
                ItemStack stack = controller.getUpgrade(slot);
                if (type(stack) != kind || !MachineUpgradeRules.allowed(controller, stack)) continue;
                if (kind == Kind.BATCH) return Math.min(stack.getCount(), kind.limit());
                total += stack.getCount();
            }
        }
        return kind == Kind.EMPOWERED_SPEED ? Math.min(total, kind.limit()) : total;
    }

    public static int parallel(FactoryControllerBlockEntity owner) {
        return FactoryGeneralUpgrades.parallel(owner, metrics(owner).parallel());
    }

    public static int durationTicks(FactoryControllerBlockEntity owner) {
        return metrics(owner).durationTicks();
    }

    private static FactoryUpgradeMath.Metrics metrics(FactoryControllerBlockEntity owner) {
        var base = FactoryUpgradeMath.calculate(count(owner, Kind.AE_SPEED), count(owner, Kind.OVERLOAD),
                count(owner, Kind.MEKANISM_SPEED), count(owner, Kind.MEKANISM_STACK));
        var processor = owner.processor();
        return processor == null || processor.paidTiers() == 0 ? base : FactoryMachineTiers.effective(
                FactoryStructures.view(owner.getLevel()), owner.formation(), processor.paidTiers()).apply(base);
    }

    /**
     * Returns both controllers of a formed factory. An unformed controller only
     * exposes only its own slots, avoiding accidental merging with nearby builds.
     */
    public static List<FactoryControllerBlockEntity> controllers(FactoryControllerBlockEntity owner) {
        if (owner.getLevel() == null || owner.formation() == null) return List.of(owner);
        List<FactoryControllerBlockEntity> result = new ArrayList<>(2);
        for (var offset : FactoryStructure.definition().controllerOffsets()) {
            var pos = owner.formation().position(offset);
            if (!owner.getLevel().hasChunkAt(pos)) continue;
            if (owner.getLevel().getBlockEntity(pos) instanceof FactoryControllerBlockEntity controller
                    && !result.contains(controller)) {
                result.add(controller);
            }
        }
        return result.isEmpty() ? List.of(owner) : List.copyOf(result);
    }

    private static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }
}
