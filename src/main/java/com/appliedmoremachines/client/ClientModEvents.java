package com.appliedmoremachines.client;

import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.ModMenus;
import com.appliedmoremachines.ModBlockEntities;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = AppliedMoreMachines.MOD_ID, value = Dist.CLIENT)
public final class ClientModEvents {
    private ClientModEvents() {}
    private static final int WORLD_MACHINE_TRIM = 0xB7E1E8;

    @SubscribeEvent public static void worldMachineEffects(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            com.appliedmoremachines.WorldInteractionBlockEntity.setClientEffects(machine -> {
                WorldMachineBeeSound.update(machine);
                if (com.appliedmoremachines.world.WorldGravity.loaded()) WorldGravityVisuals.tick(machine);
            });
            net.minecraft.client.renderer.item.ItemProperties.register(com.appliedmoremachines.ModBlocks.AE_WORLD_INTERACTION_MACHINE_ITEM.get(),
                    ResourceLocation.parse("ae2mm:no_rod"), (stack, level, entity, seed) ->
                            com.appliedmoremachines.WorldInteractionBlock.itemHasRod(stack) ? 0 : 1);
        });
    }

    @SubscribeEvent public static void worldMachineWater(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, world, pos, index) -> switch (index) {
                    case 0 -> world != null && pos != null ? net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(world,pos) : 0x3f76e4;
                    case 1 -> WORLD_MACHINE_TRIM;
                    default -> -1;
                },
                com.appliedmoremachines.ModBlocks.AE_WORLD_INTERACTION_MACHINE.get());
    }
    @SubscribeEvent public static void worldMachineItemWater(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack,index) -> index == 0 ? 0x3f76e4 : index == 1 ? WORLD_MACHINE_TRIM : -1,
                com.appliedmoremachines.ModBlocks.AE_WORLD_INTERACTION_MACHINE_ITEM.get());
    }

    @SubscribeEvent
    public static void bindProtectionClient(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) {
        com.appliedmoremachines.protection.ProtectionNetwork.bindClient(
                ContainerProtectionClient::state, ContainerProtectionClient::reply);
        com.appliedmoremachines.occultism.MysticMaterialBookmarks.bindClient(ResearchJeiBridge::bookmark);
        com.appliedmoremachines.world.WorldModulationPacket.bindClient(WorldModulationClient::receive);
    }

    @SubscribeEvent
    public static void registerGeometryLoaders(ModelEvent.RegisterGeometryLoaders event) {
        event.register(ResourceLocation.fromNamespaceAndPath(AppliedMoreMachines.MOD_ID, "factory_casing"),
                FactoryCasingModel.LOADER);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.AE_MULTIBLOCK_DISPLAY.get(), MultiblockDisplayRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.AE_WORLD_INTERACTION_MACHINE.get(), WorldInteractionRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.AE_ADAPTIVE_COMPACT_FACTORY.get(), AdaptiveCompactFactoryRenderer::new);
        if (ModBlockEntities.AE_ATOMIC_RECONSTRUCTOR != null)
            event.registerBlockEntityRenderer(ModBlockEntities.AE_ATOMIC_RECONSTRUCTOR.get(), ReconstructorRenderer::new);
        if (ModBlockEntities.AE_EMPOWERER != null)
            event.registerBlockEntityRenderer(ModBlockEntities.AE_EMPOWERER.get(), EmpowererRenderer::new);
        if (ModBlockEntities.AE_PARTICLE_COLLIDER != null)
            event.registerBlockEntityRenderer(ModBlockEntities.AE_PARTICLE_COLLIDER.get(),ParticleColliderRenderer::new);
        if (ModBlockEntities.AE_WORLD_MODULATION != null)
            event.registerBlockEntityRenderer(ModBlockEntities.AE_WORLD_MODULATION.get(), WorldModulationRenderer::new);
        if (ModBlockEntities.AE_SIEVE != null)
            event.registerBlockEntityRenderer(ModBlockEntities.AE_SIEVE.get(), SieveRenderer::new);
        if (ModBlockEntities.AE_BEE_GENE_BANK != null)
            event.registerBlockEntityRenderer(ModBlockEntities.AE_BEE_GENE_BANK.get(), BeeGeneBankRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.INSCRIBER_X8.get(), appeng.client.render.tesr.InscriberTESR::new);
        event.registerBlockEntityRenderer(ModBlockEntities.INSCRIBER_X64.get(), appeng.client.render.tesr.InscriberTESR::new);
        event.registerBlockEntityRenderer(ModBlockEntities.AE_ENCHANTING_TABLE.get(), AEEnchantingTableRenderer::new);
        if (ModBlockEntities.AE_ENERGIZING_ORB != null) event.registerBlockEntityRenderer(ModBlockEntities.AE_ENERGIZING_ORB.get(), AEEnergizingRenderer::new);
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.AE_IMMERSIVE_TOWER.get(), ImmersiveTowerScreen::new);
        event.register(ModMenus.AE_MULTIBLOCK_DISPLAY.get(), MultiblockDisplayScreen::new);
        event.register(ModMenus.AE_ENERGY_HUB_CONTROLLER.get(), EnergyHubScreen::new);
        event.register(ModMenus.AE_ENERGY_HUB_UPGRADE.get(), EnergyHubScreen::new);
        event.register(ModMenus.AE_ENERGY_HUB_CARDS.get(), EnergyHubCardScreen::new);
        event.register(ModMenus.AE_MYSTIC_PROJECTION_PATTERN.get(), FactoryPatternScreen::new);
        event.register(ModMenus.AE_MYSTIC_PROJECTION_CONTROLLER.get(), MysticProjectionScreen::new);
        event.register(ModMenus.AE_MYSTIC_PROJECTION_SLOT.get(), MysticProjectionScreen::new);
        event.register(ModMenus.AE_CONTAINER_PROTECTION.get(), AEContainerProtectionScreen::new);
        event.register(ModMenus.AE_ADAPTIVE_COMPACT_FACTORY.get(), AdaptiveCompactFactoryScreen::new);
        if (ModMenus.AE_INFUSION_PEDESTA != null)
            event.register(ModMenus.AE_INFUSION_PEDESTA.get(), InfusionPedestaScreen::new);
        if (ModMenus.AE_CRAFTING_CORE != null)
            event.register(ModMenus.AE_CRAFTING_CORE.get(), CraftingCoreScreen::new);
        if (ModMenus.AE_ADAPTIVE_FUSION != null)
            event.register(ModMenus.AE_ADAPTIVE_FUSION.get(), CraftingCoreScreen::new);
        event.register(ModMenus.AE_ENCHANTING_TABLE.get(), AEEnchantingTableScreen::new);
        event.register(ModMenus.AE_FISH.get(), AEFishScreen::new);
        event.register(ModMenus.AE_BREWING.get(), AEBrewingScreen::new);
        if (ModMenus.AE_ENERGIZING_ORB != null) event.register(ModMenus.AE_ENERGIZING_ORB.get(), AEEnergizingScreen::new);
        if (ModMenus.AE_HIDDEN_BACKUP_POWER != null) event.register(ModMenus.AE_HIDDEN_BACKUP_POWER.get(), AEHiddenBackupPowerScreen::new);
        if (ModMenus.AE_FLUID_LASER_BASE != null)
            event.register(ModMenus.AE_FLUID_LASER_BASE.get(), FluidLaserBaseScreen::new);
        if (ModMenus.AE_SALVAGING_TABLE != null)
            event.register(ModMenus.AE_SALVAGING_TABLE.get(), SalvagingTableScreen::new);
        if (ModMenus.AE_TIME_CRYSTAL_GROWER != null)
            event.register(ModMenus.AE_TIME_CRYSTAL_GROWER.get(), TimeCrystalGrowerScreen::new);
        if (ModMenus.AE_ATOMIC_RECONSTRUCTOR != null)
            event.register(ModMenus.AE_ATOMIC_RECONSTRUCTOR.get(), ReconstructorScreen::new);
        if (ModMenus.AE_HAMMER != null)
            event.register(ModMenus.AE_HAMMER.get(), SieveScreen::new);
        if (ModMenus.AE_PARTICLE_COLLIDER != null)
            event.register(ModMenus.AE_PARTICLE_COLLIDER.get(),ParticleColliderScreen::new);
        if (ModMenus.AE_QUESTS_DETECTOR != null)
            event.register(ModMenus.AE_QUESTS_DETECTOR.get(), QuestDetectorScreen::new);
        if (ModMenus.AE_WORLD_MODULATION != null)
            event.register(ModMenus.AE_WORLD_MODULATION.get(), WorldModulationScreen::new);
        if (ModMenus.AE_SIEVE != null)
            event.register(ModMenus.AE_SIEVE.get(), SieveScreen::new);
        if (ModMenus.AE_BEE_NEST != null)
            event.register(ModMenus.AE_BEE_NEST.get(), BeeNestScreen::new);
        if (ModMenus.AE_BEE_GENE_BANK != null)
            event.register(ModMenus.AE_BEE_GENE_BANK.get(), BeeGeneBankScreen::new);
        if (ModMenus.AE_EMPOWERER != null)
            event.register(ModMenus.AE_EMPOWERER.get(), EmpowererScreen::new);
        if (ModMenus.AE_WORLD_INTERACTION_MACHINE != null)
            event.register(ModMenus.AE_WORLD_INTERACTION_MACHINE.get(), WorldInteractionScreen::new);
        if (ModMenus.AE_DISSOLUTION_CHAMBER_FRONT != null)
            event.register(ModMenus.AE_DISSOLUTION_CHAMBER_FRONT.get(), DissolutionChamberScreen::new);
        if (ModMenus.AE_LATEX_EXTRACTION_PROCESSOR != null)
            event.register(ModMenus.AE_LATEX_EXTRACTION_PROCESSOR.get(), LatexExtractionProcessorScreen::new);
        if (ModMenus.AE_FACTORY_PATTERN != null)
            event.register(ModMenus.AE_FACTORY_PATTERN.get(), FactoryPatternScreen::new);
        if (ModMenus.AE_FACTORY_CONTROLLER != null)
            event.register(ModMenus.AE_FACTORY_CONTROLLER.get(), FactoryControllerScreen::new);
        if (ModMenus.AE_REACTORS_CONTROLLER != null) {
            event.register(ModMenus.AE_REACTORS_CONTROLLER.get(), ReactorControllerScreen::new);
            event.register(ModMenus.AE_REACTORS_PATTERN.get(), ReactorPatternScreen::new);
        }
    }
}
