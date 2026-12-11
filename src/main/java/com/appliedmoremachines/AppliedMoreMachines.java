package com.appliedmoremachines;

import appeng.api.stacks.AEKey;
import appeng.api.AECapabilities;
import com.appliedmoremachines.processing.SeedRecipes;
import com.appliedmoremachines.fusion.CoreRecipes;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import com.mojang.logging.LogUtils;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(AppliedMoreMachines.MOD_ID)
public final class AppliedMoreMachines {
    public static final String MOD_ID = "ae2mm";
    public static final Logger LOGGER = LogUtils.getLogger();
    public AppliedMoreMachines(IEventBus modEventBus) {
        com.appliedmoremachines.world.AnvilRecipe.register(modEventBus);
        com.appliedmoremachines.processing.MachineProcessingRecipe.register(modEventBus);
        com.appliedmoremachines.processing.FixedBindingRecipe.register(modEventBus);
        com.appliedmoremachines.structure.StructureUnlockRecipe.register(modEventBus);
        com.appliedmoremachines.production.UpgradeDisableRecipe.register(modEventBus);
        com.appliedmoremachines.structure.MultiblockChunks.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, MachineWrenchInteraction::rightClick);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, MachineWrenchInteraction::harvest);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, WorldInteractionUpgradeInteraction::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, com.appliedmoremachines.world.ChatLightning::onChat);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, com.appliedmoremachines.structure.FirstStructureGuide::reply);
        NeoForge.EVENT_BUS.addListener(com.appliedmoremachines.structure.FirstStructureGuide::login);
        NeoForge.EVENT_BUS.addListener(com.appliedmoremachines.production.MachineUpgradeRules::tickIdleInscribers);
        ModBlocks.register(modEventBus);
        modEventBus.addListener(com.appliedmoremachines.protection.ProtectionNetwork::register);
        if (ModBlocks.AE_WORLD_MODULATION != null) {
            modEventBus.addListener(com.appliedmoremachines.world.WorldModulationPacket::register);
            NeoForge.EVENT_BUS.addListener(com.appliedmoremachines.world.WorldModulation::joined);
            NeoForge.EVENT_BUS.addListener(com.appliedmoremachines.world.WorldModulation::changedDimension);
        }
        modEventBus.addListener(com.appliedmoremachines.sieve.SieveChoicesPacket::register);
        modEventBus.addListener(com.appliedmoremachines.adaptive.CatalyzerSelectionPacket::register);
        modEventBus.addListener(com.appliedmoremachines.tower.TowerTaskDisplay::register);
        modEventBus.addListener(com.appliedmoremachines.factory.FactoryUpgradeFeedback::register);
        modEventBus.addListener(com.appliedmoremachines.power.EnergyHubCardFeedback::register);
        modEventBus.addListener(com.appliedmoremachines.occultism.MysticMaterialBookmarks::register);
        NeoForge.EVENT_BUS.addListener(com.appliedmoremachines.protection.ProtectionNetwork::tick);
        NeoForge.EVENT_BUS.addListener(com.appliedmoremachines.protection.ProtectionNetwork::logout);
        NeoForge.EVENT_BUS.addListener(com.appliedmoremachines.protection.ProtectionNetwork::stopped);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, com.appliedmoremachines.protection.ProtectionService::leftClick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, MysticProjectionOperations::leftClick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, MysticProjectionOperations::rightClick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, com.appliedmoremachines.protection.ProtectionService::breaking);
        NeoForge.EVENT_BUS.addListener(com.appliedmoremachines.protection.ProtectionService::stopped);
        if (ModBlocks.BLADE_OF_BENEVOLENCE != null) {
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, com.appliedmoremachines.items.VirtueTools::attack);
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, com.appliedmoremachines.items.VirtueTools::leftClick);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, com.appliedmoremachines.items.VirtueTools::breakBlock);
        }
        ModCreativeTabs.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ModMenus.register(modEventBus);
        modEventBus.addListener(AppliedMoreMachines::registerCapabilities);
        if (ModBlocks.AE_QUESTS_DETECTOR != null) com.appliedmoremachines.quests.FtbQuestDetector.register();
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, com.appliedmoremachines.production.MultiplicationInteraction::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, InfusionUpgradeInteraction::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, DissolutionUpgradeInteraction::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, AdaptiveUpgradeInteraction::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, BrewingUpgradeInteraction::onRightClickBlock);
        if (ModBlocks.AE_ENERGIZING_ORB != null) NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, EnergizingUpgradeInteraction::onRightClickBlock);
        if (ModBlocks.AE_FLUID_LASER_BASE != null)
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, FluidLaserUpgradeInteraction::onRightClickBlock);
        if (ModBlocks.AE_SALVAGING_TABLE != null) SalvageProgress.registerEvents();
        if (ModBlocks.AE_TIME_CRYSTAL_GROWER != null)
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, TimeCrystalGrowerUpgradeInteraction::onRightClickBlock);
        if (ModBlocks.AE_ATOMIC_RECONSTRUCTOR != null)
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ReconstructorUpgradeInteraction::onRightClickBlock);
        if (ModBlocks.AE_SIEVE != null)
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, SieveUpgradeInteraction::onRightClickBlock);
        if (ModBlocks.AE_BEE_NEST != null)
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, BeeNestUpgradeInteraction::onRightClickBlock);
        if (ModBlocks.AE_BEE_GENE_BANK != null)
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, BeeGeneBankUpgradeInteraction::onRightClickBlock);
        if (ModBlocks.AE_EMPOWERER != null)
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, EmpowererUpgradeInteraction::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LatexUpgradeInteraction::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, FactoryTierUpgradeInteraction::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.TagsUpdatedEvent event) -> {
            ColliderRecipes.reload();
            com.appliedmoremachines.adaptive.NativeRecipes.invalidate();
            if (ModBlocks.AE_ENERGIZING_ORB != null) com.appliedmoremachines.energizing.EnergizingRecipes.invalidate();
            com.appliedmoremachines.world.WorldRecipes.invalidate();
            SeedRecipes.invalidate();
            com.appliedmoremachines.brewing.BrewingRecipes.invalidate();
            com.appliedmoremachines.hammer.HammerRecipes.invalidate();
            com.appliedmoremachines.sieve.SieveCompaction.invalidate();
            com.appliedmoremachines.sieve.SieveRecipes.invalidate();
            com.appliedmoremachines.laser.FluidLaserRecipes.invalidate();
            com.appliedmoremachines.dissolution.DissolutionRecipes.invalidate();
            com.appliedmoremachines.latex.LatexRecipes.invalidate();
            CoreRecipes.invalidate();
            com.appliedmoremachines.fishing.FishingLoot.invalidate();
            com.appliedmoremachines.factory.FactoryRecipes.invalidate();
            com.appliedmoremachines.occultism.OccultismRecipes.invalidate();
            com.appliedmoremachines.reactor.ReactorRecipes.invalidate();
        });
        LOGGER.info("Applied:MoreMachines loaded; AE2 API: {}", AEKey.class.getName());
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        if (ModBlockEntities.AE_PARTICLE_COLLIDER != null) {
            var type=ModBlockEntities.AE_PARTICLE_COLLIDER.get();
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,type,(machine,unused)->machine.host());
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,type,ParticleColliderBlockEntity::logistics);
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,type,ParticleColliderBlockEntity::fe);
        }
        if (ModBlockEntities.AE_QUESTS_DETECTOR != null) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                    ModBlockEntities.AE_QUESTS_DETECTOR.get(), (machine, side) -> machine);
        }
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, ModBlockEntities.AE_MULTIBLOCK_DISPLAY.get(), (display, side) -> display);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, ModBlockEntities.AE_CONTAINER_PROTECTION.get(), (machine, side) -> machine);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.AE_CONTAINER_PROTECTION.get(), (machine, side) -> machine.getForgeEnergyStorage());
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                ModBlockEntities.AE_ADAPTIVE_COMPACT_FACTORY.get(), (machine, side) -> machine);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.AE_ADAPTIVE_COMPACT_FACTORY.get(), (machine, side) -> machine.getAutomationInventory(side));
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntities.AE_ADAPTIVE_COMPACT_FACTORY.get(), (machine, side) -> machine.getFluidHandler(side));
        event.registerBlockEntity(AECapabilities.ME_STORAGE, ModBlockEntities.AE_ADAPTIVE_COMPACT_FACTORY.get(),
                com.appliedmoremachines.adaptive.AdaptiveDataFlowStorage::create);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.AE_ADAPTIVE_COMPACT_FACTORY.get(), (machine, side) -> machine.getForgeEnergyStorage());
        if (ModBlockEntities.AE_HIDDEN_BACKUP_POWER != null) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                    ModBlockEntities.AE_HIDDEN_BACKUP_POWER.get(), (host, side) -> host);
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                    ModBlockEntities.AE_HIDDEN_BACKUP_POWER.get(), (host, side) -> host.getForgeEnergyStorage(side));
        }
        for (var type : java.util.List.of(ModBlockEntities.INSCRIBER_X8.get(), ModBlockEntities.INSCRIBER_X64.get())) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, type, (machine, side) -> machine);
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type, appeng.blockentity.powersink.AEBasePoweredBlockEntity::getEnergyStorage);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, appeng.blockentity.AEBaseInvBlockEntity::getExposedItemHandler);
            event.registerBlockEntity(AECapabilities.CRANKABLE, type, appeng.blockentity.misc.InscriberBlockEntity::getCrankable);
        }
        if (ModBlockEntities.AE_ENERGIZING_ORB != null) {
            event.registerBlockEntity(appeng.api.AECapabilities.IN_WORLD_GRID_NODE_HOST, ModBlockEntities.AE_ENERGIZING_ORB.get(), (machine, side) -> machine);
            event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, ModBlockEntities.AE_ENERGIZING_ORB.get(), (machine, side) -> machine.getForgeEnergyStorage());
            event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, ModBlockEntities.AE_ENERGIZING_ORB.get(), (machine, side) -> machine.getAutomationInventory());
        }
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                ModBlockEntities.AE_BREWING.get(), (machine, side) -> machine);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.AE_BREWING.get(), (machine, side) -> machine.getForgeEnergyStorage());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,
                ModBlockEntities.AE_BREWING.get(), (machine, side) -> machine.getAutomationInventory());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,
                ModBlockEntities.AE_BREWING.get(), (machine, side) -> machine.getWaterDisplay());
        if (ModBlockEntities.AE_REACTORS_CONTROLLER != null) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                    ModBlockEntities.AE_REACTORS_CONTROLLER.get(), (machine, side) -> machine);
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                    ModBlockEntities.AE_REACTORS_PATTERN.get(), (machine, side) -> machine);
        }
        if (ModBlockEntities.AE_FLUID_LASER_BASE != null) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                    ModBlockEntities.AE_FLUID_LASER_BASE.get(), (machine, side) -> machine);
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                    ModBlockEntities.AE_FLUID_LASER_BASE.get(), (machine, side) -> machine.getForgeEnergyStorage());
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,
                    ModBlockEntities.AE_FLUID_LASER_BASE.get(), (machine, side) -> machine.getFluidHandler(side));
        }
        if (ModBlockEntities.AE_SALVAGING_TABLE != null) {
            var grower = ModBlockEntities.AE_SALVAGING_TABLE.get();
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, grower, (machine, side) -> machine);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, grower, SalvagingTableBlockEntity::getAutomationInventory);
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, grower, (machine, side) -> machine.getForgeEnergyStorage());
        }
        if (ModBlockEntities.AE_TIME_CRYSTAL_GROWER != null) {
            var grower = ModBlockEntities.AE_TIME_CRYSTAL_GROWER.get();
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, grower, (machine, side) -> machine);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, grower, TimeCrystalGrowerBlockEntity::getAutomationInventory);
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, grower, (machine, side) -> machine.getForgeEnergyStorage());
        }
        if (ModBlockEntities.AE_WORLD_INTERACTION_MACHINE != null) {
            var grower = ModBlockEntities.AE_WORLD_INTERACTION_MACHINE.get();
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, grower, (machine, side) -> machine);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, grower, WorldInteractionBlockEntity::getAutomationInventory);
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, grower, (machine, side) -> machine.getForgeEnergyStorage());
        }
        if (ModBlockEntities.AE_ATOMIC_RECONSTRUCTOR != null) {
            var type = ModBlockEntities.AE_ATOMIC_RECONSTRUCTOR.get();
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, type, (machine, side) -> machine);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, ReconstructorBlockEntity::getAutomationInventory);
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type, (machine, side) -> machine.getForgeEnergyStorage());
        }
        if (ModBlockEntities.AE_EMPOWERER != null) {
            var type = ModBlockEntities.AE_EMPOWERER.get();
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, type, (machine, side) -> machine);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, EmpowererBlockEntity::getAutomationInventory);
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type, (machine, side) -> machine.getForgeEnergyStorage());
        }
        if (ModBlockEntities.AE_HAMMER != null) {
            var type = ModBlockEntities.AE_HAMMER.get();
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, type, (machine, side) -> machine);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, SieveBlockEntity::getAutomationInventory);
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type, (machine, side) -> machine.getForgeEnergyStorage());
        }
        if (ModBlockEntities.AE_SIEVE != null) {
            var type = ModBlockEntities.AE_SIEVE.get();
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, type, (machine, side) -> machine);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, SieveBlockEntity::getAutomationInventory);
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type, (machine, side) -> machine.getForgeEnergyStorage());
        }
        if (ModBlockEntities.AE_BEE_NEST != null) {
            var type = ModBlockEntities.AE_BEE_NEST.get();
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, type, (machine, side) -> machine);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, BeeNestBlockEntity::getAutomationInventory);
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type, (machine, side) -> machine.getForgeEnergyStorage());
        }
        if (ModBlockEntities.AE_BEE_GENE_BANK != null) {
            var type = ModBlockEntities.AE_BEE_GENE_BANK.get();
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, type, (machine, side) -> machine);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, BeeGeneBankBlockEntity::getAutomationInventory);
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type, (machine, side) -> machine.getForgeEnergyStorage());
        }
        if (ModBlockEntities.AE_DISSOLUTION_CHAMBER_FRONT != null) {
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,
                    ModBlockEntities.AE_DISSOLUTION_CHAMBER_FRONT.get(), (machine, side) -> machine.getAutomationInventory(side));
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,
                    ModBlockEntities.AE_DISSOLUTION_CHAMBER_FRONT.get(), (machine, side) -> machine.getFluidHandler(side));
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                    ModBlockEntities.AE_DISSOLUTION_CHAMBER_FRONT.get(), (machine, side) -> machine);
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                    ModBlockEntities.AE_DISSOLUTION_CHAMBER_FRONT.get(), (machine, side) -> machine.getForgeEnergyStorage());
        }
        if (ModBlockEntities.AE_LATEX_EXTRACTION_PROCESSOR != null) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                    ModBlockEntities.AE_LATEX_EXTRACTION_PROCESSOR.get(), (machine, side) -> machine);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,
                    ModBlockEntities.AE_LATEX_EXTRACTION_PROCESSOR.get(), (machine, side) -> machine.getAutomationInventory(side));
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,
                    ModBlockEntities.AE_LATEX_EXTRACTION_PROCESSOR.get(), (machine, side) -> machine.getFluidHandler(side));
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                    ModBlockEntities.AE_LATEX_EXTRACTION_PROCESSOR.get(), (machine, side) -> machine.getForgeEnergyStorage());
        }
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                ModBlockEntities.AE_FISH.get(), (fish, side) -> fish);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,
                ModBlockEntities.AE_FISH.get(), (fish, side) -> fish.getAutomationInventory());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.AE_FISH.get(), (fish, side) -> fish.getForgeEnergyStorage());
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                ModBlockEntities.AE_ENCHANTING_TABLE.get(), (table, context) -> table);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.AE_ENCHANTING_TABLE.get(), (table, side) -> table.getForgeEnergyStorage());
        if (ModBlockEntities.AE_INFUSION_PEDESTA != null) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                    ModBlockEntities.AE_INFUSION_PEDESTA.get(), (altar, context) -> altar);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,
                    ModBlockEntities.AE_INFUSION_PEDESTA.get(), (altar, side) -> altar.getAutomationInventory());
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                    ModBlockEntities.AE_INFUSION_PEDESTA.get(), (altar, side) -> altar.getForgeEnergyStorage());
        }
        if (ModBlockEntities.AE_CRAFTING_CORE != null) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                    ModBlockEntities.AE_CRAFTING_CORE.get(), (core, context) -> core);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,
                    ModBlockEntities.AE_CRAFTING_CORE.get(), (core, side) -> core.getAutomationInventory());
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                    ModBlockEntities.AE_CRAFTING_CORE.get(), (core, side) -> core.getForgeEnergyStorage());
        }
        if (ModBlockEntities.AE_FACTORY_CONTROLLER != null) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                    ModBlockEntities.AE_FACTORY_CONTROLLER.get(), (controller, side) -> controller);
        }
        if (ModBlockEntities.AE_FACTORY_PATTERN != null) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                    ModBlockEntities.AE_FACTORY_PATTERN.get(), (pattern, side) -> pattern.isStructureFormed() ? pattern : null);
        }
    }
}
