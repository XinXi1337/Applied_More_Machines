package com.appliedmoremachines.production;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.me.helpers.IGridConnectedBlockEntity;
import com.appliedmoremachines.*;
import com.appliedmoremachines.integration.IndustrialForegoingAddons;
import com.appliedmoremachines.structure.StructureUnlocks;
import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.item.crafting.RecipeManager;

public final class MachineUpgradeRules {
    public static final String FACTORY = "ae2mm:ae_factory_controller", REACTOR = "ae2mm:ae_reactors_controller";
    public static final String ENERGY = "ae2mm:ae_energy_hub", TOWER = "ae2mm:ae_immersive_tower", MYSTIC = "ae2mm:ae_mystic_projection_factory";
    public static final String MULTIPLICATION = "data_energistics:multiplication_card";
    public static final String SPEED = "ae2:speed_card", OVERLOAD = "ae2cs:overload_card";
    private static final Pattern END_BATCH = Pattern.compile("(basic|vivid|crystalline|melodic|stellar)_batch_upgrade");
    private static final Map<RecipeManager, Snapshot> CACHE = new WeakHashMap<>();
    private static final Set<ParallelInscriberBlockEntity> INSCRIBERS = Collections.newSetFromMap(new WeakHashMap<>());
    private record Snapshot(Map<String, Set<String>> rules) {}
    private MachineUpgradeRules() {}

    public static String family(ResourceLocation id) {
        for (String group : List.of("speed", "efficiency", "processing", "energy", "heal")) {
            if (IndustrialForegoingAddons.machineTier(id, group) > 0 || IndustrialForegoingAddons.tier(id, group, 1) > 0
                    || id.getNamespace().equals("industrialforegoing") && id.getPath().matches(group + "_addon_tier_[12]"))
                return "industrialforegoing:" + group + "_family";
        }
        String path = id.getPath();
        if (id.getNamespace().equals("mekanism") && path.matches("upgrade_speed|speed_upgrade")) return "mekanism:upgrade_speed";
        if (id.getNamespace().equals("mekanism") && path.matches("upgrade_stack|stack_upgrade")) return "mekanism_extras:upgrade_stack";
        if (id.getNamespace().equals("enderio_evolution") && END_BATCH.matcher(path).matches()) return "enderio_evolution:batch_family";
        if (id.getNamespace().equals("ae2lt") && path.matches("energy_module_t[123]")) return "ae2lt:energy_module_family";
        if (id.getNamespace().equals("jdte") && path.matches("(ultimate_)?(overclock|capacity)_upgrade"))
            return "jdte:" + path.replaceFirst("^ultimate_", "");
        return id.toString();
    }

    private static String target(String target) {
        if (!target.matches("00[123]")) return target;
        var structure = StructureUnlocks.structureOnPage(Integer.parseInt(target), com.appliedmoremachines.occultism.OccultismRecipes.loaded());
        return structure == null ? "" : "ae2mm:" + structure.getSerializedName();
    }

    public static synchronized void invalidate(RecipeManager manager) { CACHE.remove(manager); }

    private static synchronized Set<String> disabled(Level level, String machine) {
        if (level == null || level.getRecipeManager() == null || !UpgradeDisableRecipe.TYPE.isBound()) return Set.of();
        var manager = level.getRecipeManager();
        var snapshot = CACHE.computeIfAbsent(manager, key -> {
            var rules = new HashMap<String, Set<String>>();
            for (var holder : key.getAllRecipesFor(UpgradeDisableRecipe.TYPE.get())) {
                var rule = holder.value();
                var groups = rules.computeIfAbsent(target(rule.machine()), ignored -> new HashSet<>());
                rule.cards().forEach(card -> groups.add(family(card)));
            }
            return new Snapshot(rules);
        });
        return snapshot.rules().getOrDefault(machine, Set.of());
    }

    public static boolean allowed(Level level, String machine, ResourceLocation id) {
        var disabled = disabled(level, machine);
        return disabled.isEmpty() || !disabled.contains(family(id));
    }
    public static boolean allowed(Level level, String machine, ItemStack stack) {
        return allowed(level, machine, BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }
    public static boolean allowed(BlockEntity owner, ItemStack stack) {
        return allowed(owner.getLevel(), machine(owner), stack);
    }
    public static String machine(BlockEntity owner) { return BuiltInRegistries.BLOCK.getKey(owner.getBlockState().getBlock()).toString(); }
    public static boolean available(Level level, String machine, String id) {
        var key = ResourceLocation.parse(id);
        return BuiltInRegistries.ITEM.containsKey(key) && allowed(level, machine, key);
    }
    public static boolean speedAvailable(Level level, String machine) {
        return available(level, machine, SPEED) || available(level, machine, OVERLOAD);
    }

    public static void track(ParallelInscriberBlockEntity inscriber) { INSCRIBERS.add(inscriber); }

    public static void tickIdleInscribers(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 0) return;
        var it = INSCRIBERS.iterator();
        while (it.hasNext()) {
            var inscriber = it.next();
            if (inscriber.isRemoved()) it.remove();
            else if (inscriber.getLevel() == level) tick(inscriber);
        }
    }

    public static void tick(BlockEntity owner) {
        String machine = machine(owner);
        if (owner instanceof MultiblockDisplayBlockEntity display) {
            display.ejectDisabledStructureUpgrades();
            return;
        }
        if (disabled(owner.getLevel(), machine).isEmpty()) return;
        if (owner instanceof MultiplicationHost host) eject(owner, host.multiplicationUpgrade(), 0, 1, machine);
        if (owner instanceof ParallelInscriberBlockEntity inscriber) {
            inscriber.ejectDisabledNativeUpgrades();
            return;
        }
        if (!(owner instanceof Container inventory)) return;
        int start = switch (machine) {
            case "ae2mm:ae_infusion_pedesta" -> InfusionPedestaBlockEntity.UPGRADE_START;
            case "ae2mm:ae_crafting_core" -> CraftingCoreBlockEntity.UPGRADE_START;
            case "ae2mm:ae_fish" -> AEFishBlockEntity.UPGRADE_START;
            case "ae2mm:ae_brewing" -> AEBrewingBlockEntity.UPGRADE_START;
            case "ae2mm:ae_energizing_orb" -> AEEnergizingBlockEntity.UPGRADE_START;
            case "ae2mm:ae_dissolution_chamber_front" -> DissolutionChamberBlockEntity.UPGRADE_START;
            case "ae2mm:ae_latex_extraction_processor" -> LatexExtractionProcessorBlockEntity.UPGRADE_START;
            case "ae2mm:ae_fluid_laser_base" -> com.appliedmoremachines.laser.FluidLaserSlots.UPGRADE;
            case FACTORY, REACTOR -> 0;
            case "ae2mm:ae_bee_gene_bank", "ae2mm:ae_bee_nest", "ae2mm:ae_sieve", "ae2mm:ae_hammer",
                    "ae2mm:ae_empowerer", "ae2mm:ae_atomic_reconstructor", "ae2mm:ae_time_crystal_grower",
                    "ae2mm:ae_world_interaction_machine", "ae2mm:ae_adaptive_compact_factory" -> inventory.getContainerSize() - 4;
            default -> -1;
        };
        if (start >= 0) eject(owner, inventory, start, machine.equals("ae2mm:ae_infusion_pedesta")
                ? start + InfusionPedestaBlockEntity.UPGRADE_COUNT : inventory.getContainerSize(), machine);
    }

    public static int families(Level level, String machine, boolean industrial, boolean healing) {
        int count = healing ? 0 : (available(level, machine, SPEED) ? 1 : 0) + (available(level, machine, OVERLOAD) ? 1 : 0);
        if (!industrial && !healing) return count;
        for (String group : healing ? List.of("heal") : List.of("speed", "efficiency", "processing"))
            if (addonAvailable(level, machine, group)) count++;
        return count;
    }

    public static boolean addonAvailable(Level level, String machine, String group) {
        boolean healing = group.equals("heal");
        for (int tier = 1; tier <= 6; tier++) {
            if (tier <= 2 && !healing && available(level, machine, "industrialforegoing:" + group + "_addon_tier_" + tier)) return true;
            if ((tier >= 3 || healing) && (available(level, machine, "ifeu:" + group + "_addon_" + tier)
                    || available(level, machine, "industrialforegoingextra:" + group + "_addon_" + tier))) return true;
        }
        return false;
    }

    public static boolean industrialSlot(Level level, String machine, Container inventory, int first, int slot) {
        if (slot == first + 5) return families(level, machine, false, true) > 0;
        int free = families(level, machine, true, false);
        if (free == 0) return false;
        var stack = inventory.getItem(slot);
        if (!stack.isEmpty()) return allowed(level, machine, stack);
        for (int i = first; i < first + 5; i++) {
            var installed = inventory.getItem(i);
            if (!installed.isEmpty() && allowed(level, machine, installed)) free--;
            else if (installed.isEmpty() && i < slot) free--;
        }
        return free > 0;
    }

    public static void eject(BlockEntity owner, Container inventory, int start, int end, String machine) {
        if (!(owner.getLevel() instanceof ServerLevel level)) return;
        var blocked = disabled(level, machine);
        if (blocked.isEmpty()) return;
        for (int i = start; i < end; i++) {
            var stack = inventory.getItem(i);
            if (!stack.isEmpty() && blocked.contains(family(BuiltInRegistries.ITEM.getKey(stack.getItem())))) {
                refund(owner, inventory.removeItemNoUpdate(i));
                inventory.setChanged();
            }
        }
    }

    public static void refund(BlockEntity owner, ItemStack original) {
        if (original.isEmpty() || !(owner.getLevel() instanceof ServerLevel level)) return;
        var stack = original.copy();
        if (owner instanceof IGridConnectedBlockEntity host && host.getMainNode().isActive()) {
            var grid = host.getMainNode().getGrid();
            if (grid != null) {
                long inserted = grid.getStorageService().getInventory().insert(AEItemKey.of(stack), stack.getCount(),
                        Actionable.MODULATE, IActionSource.ofMachine(host));
                stack.shrink((int) Math.clamp(inserted, 0, stack.getCount()));
            }
        }
        var pos = owner.getBlockPos().getCenter();
        while (!stack.isEmpty()) Containers.dropItemStack(level, pos.x, pos.y, pos.z, stack.split(stack.getMaxStackSize()));
        owner.setChanged();
    }
}
