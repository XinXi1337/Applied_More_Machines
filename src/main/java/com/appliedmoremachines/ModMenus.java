package com.appliedmoremachines;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, AppliedMoreMachines.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<InfusionPedestaMenu>> AE_INFUSION_PEDESTA =
            ModBlocks.AE_INFUSION_PEDESTA == null ? null : MENUS.register("ae_infusion_pedesta", () ->
                    new MenuType<>(InfusionPedestaMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<CraftingCoreMenu>> AE_CRAFTING_CORE =
            ModBlocks.AE_CRAFTING_CORE == null ? null : MENUS.register("ae_crafting_core", () ->
                    new MenuType<>(CraftingCoreMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<CraftingCoreMenu>> AE_ADAPTIVE_FUSION =
            AE_CRAFTING_CORE == null ? null : MENUS.register("ae_adaptive_fusion", () ->
                    new MenuType<>(CraftingCoreMenu::adaptiveClient, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<AEEnchantingTableMenu>> AE_ENCHANTING_TABLE =
            MENUS.register("ae_enchanting_table", () ->
                    new MenuType<>(AEEnchantingTableMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<AEFishMenu>> AE_FISH =
            MENUS.register("ae_fish", () -> new MenuType<>(AEFishMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<FactoryPatternMenu>> AE_FACTORY_PATTERN =
            ModBlocks.AE_FACTORY_PATTERN == null ? null : MENUS.register("ae_factory_pattern", () -> new MenuType<>(FactoryPatternMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<FactoryControllerMenu>> AE_FACTORY_CONTROLLER =
            ModBlocks.AE_FACTORY_CONTROLLER == null ? null : MENUS.register("ae_factory_controller", () ->
                    new MenuType<>(FactoryControllerMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<LatexExtractionProcessorMenu>> AE_LATEX_EXTRACTION_PROCESSOR =
            ModBlocks.AE_LATEX_EXTRACTION_PROCESSOR == null ? null : MENUS.register("ae_latex_extraction_processor", () ->
                    new MenuType<>(LatexExtractionProcessorMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<AdaptiveCompactFactoryMenu>> AE_ADAPTIVE_COMPACT_FACTORY =
            MENUS.register("ae_adaptive_compact_factory", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(
                (id, inventory, buffer) -> new AdaptiveCompactFactoryMenu(id, inventory,
                    (AdaptiveCompactFactoryBlockEntity) inventory.player.level().getBlockEntity(buffer.readBlockPos()))));

    public static final DeferredHolder<MenuType<?>, MenuType<DissolutionChamberMenu>> AE_DISSOLUTION_CHAMBER_FRONT =
            ModBlocks.AE_DISSOLUTION_CHAMBER_FRONT == null ? null : MENUS.register("ae_dissolution_chamber_front", () ->
                    new MenuType<>(DissolutionChamberMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<FluidLaserBaseMenu>> AE_FLUID_LASER_BASE =
            ModBlocks.AE_FLUID_LASER_BASE == null ? null : MENUS.register("ae_fluid_laser_base", () ->
                    new MenuType<>(FluidLaserBaseMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<SalvagingTableMenu>> AE_SALVAGING_TABLE =
            ModBlocks.AE_SALVAGING_TABLE == null ? null : MENUS.register(
                    SalvagingTableBlock.ID,
                    () -> new MenuType<>(SalvagingTableMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<TimeCrystalGrowerMenu>> AE_TIME_CRYSTAL_GROWER =
            ModBlocks.AE_TIME_CRYSTAL_GROWER == null ? null : MENUS.register(
                    com.appliedmoremachines.grower.TimeCrystalGrowerItems.ID,
                    () -> new MenuType<>(TimeCrystalGrowerMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<ReconstructorMenu>> AE_ATOMIC_RECONSTRUCTOR =
            ModBlocks.AE_ATOMIC_RECONSTRUCTOR == null ? null : MENUS.register(ReconstructorBlockEntity.ID,
                    () -> new MenuType<>(ReconstructorMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<SieveMenu>> AE_HAMMER =
            ModBlocks.AE_HAMMER == null ? null : MENUS.register(HammerBlockEntity.ID,
                    () -> new MenuType<>(SieveMenu::hammerMenu, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<ParticleColliderMenu>> AE_PARTICLE_COLLIDER =
            ModBlocks.AE_PARTICLE_COLLIDER == null ? null : MENUS.register(ParticleColliderBlock.ID,
                    () -> new MenuType<>(ParticleColliderMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<QuestDetectorMenu>> AE_QUESTS_DETECTOR =
            ModBlocks.AE_QUESTS_DETECTOR == null ? null : MENUS.register(QuestDetectorBlock.ID,
                    () -> new MenuType<>(QuestDetectorMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<WorldModulationMenu>> AE_WORLD_MODULATION =
            ModBlocks.AE_WORLD_MODULATION == null ? null : MENUS.register(WorldModulationBlock.ID,
                    () -> new MenuType<>(WorldModulationMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<SieveMenu>> AE_SIEVE =
            ModBlocks.AE_SIEVE == null ? null : MENUS.register(SieveBlockEntity.ID,
                    () -> new MenuType<>(SieveMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<BeeNestMenu>> AE_BEE_NEST =
            ModBlocks.AE_BEE_NEST == null ? null : MENUS.register(BeeNestBlockEntity.ID,
                    () -> new MenuType<>(BeeNestMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<BeeGeneBankMenu>> AE_BEE_GENE_BANK =
            ModBlocks.AE_BEE_GENE_BANK == null ? null : MENUS.register(BeeGeneBankBlockEntity.ID,
                    () -> new MenuType<>(BeeGeneBankMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<EmpowererMenu>> AE_EMPOWERER =
            ModBlocks.AE_EMPOWERER == null ? null : MENUS.register(EmpowererBlockEntity.ID,
                    () -> new MenuType<>(EmpowererMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<WorldInteractionMenu>> AE_WORLD_INTERACTION_MACHINE =
            ModBlocks.AE_WORLD_INTERACTION_MACHINE == null ? null : MENUS.register(
                    com.appliedmoremachines.world.WorldInteractionItems.ID,
                    () -> new MenuType<>(WorldInteractionMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<ReactorControllerMenu>> AE_REACTORS_CONTROLLER =
            ModBlocks.AE_REACTORS_CONTROLLER == null ? null : MENUS.register("ae_reactors_controller", () ->
                    new MenuType<>(ReactorControllerMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<ReactorPatternMenu>> AE_REACTORS_PATTERN =
            ModBlocks.AE_REACTORS_PATTERN == null ? null : MENUS.register("ae_reactors_pattern", () ->
                    new MenuType<>(ReactorPatternMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<AEBrewingMenu>> AE_BREWING =
            MENUS.register("ae_brewing", () -> new MenuType<>(AEBrewingMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<AEEnergizingMenu>> AE_ENERGIZING_ORB = ModBlocks.AE_ENERGIZING_ORB == null ? null :
            MENUS.register("ae_energizing_orb", () -> new MenuType<>(AEEnergizingMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<AEHiddenBackupPowerMenu>> AE_HIDDEN_BACKUP_POWER =
            ModBlocks.AE_HIDDEN_BACKUP_POWER == null ? null : MENUS.register("ae_hidden_backup_power", () ->
                    new MenuType<>(AEHiddenBackupPowerMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<AEContainerProtectionMenu>> AE_CONTAINER_PROTECTION =
            MENUS.register("ae_container_protection", () -> new MenuType<>(AEContainerProtectionMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<MultiblockDisplayMenu>> AE_MULTIBLOCK_DISPLAY =
            MENUS.register(MultiblockDisplayBlock.ID, () -> new MenuType<>(MultiblockDisplayMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<ImmersiveTowerMenu>> AE_IMMERSIVE_TOWER =
            MENUS.register("ae_immersive_tower_controller", () -> new MenuType<>(ImmersiveTowerMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<FactoryPatternMenu>> AE_MYSTIC_PROJECTION_PATTERN =
            MENUS.register("ae_mystic_projection_pattern", () -> new MenuType<>((id, inventory) ->
                    new FactoryPatternMenu(ModMenus.mysticPatternMenuType(), id, inventory,
                            new net.minecraft.world.SimpleContainer(FactoryPatternMenu.PATTERN_SLOT_COUNT)), FeatureFlags.DEFAULT_FLAGS));

    private static MenuType<FactoryPatternMenu> mysticPatternMenuType() { return AE_MYSTIC_PROJECTION_PATTERN.get(); }

    public static final DeferredHolder<MenuType<?>, MenuType<MysticProjectionMenu>> AE_MYSTIC_PROJECTION_CONTROLLER =
            MENUS.register("ae_mystic_projection_controller", () -> new MenuType<>((id, inventory) ->
                    new MysticProjectionMenu(id, inventory, false, null), FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<MysticProjectionMenu>> AE_MYSTIC_PROJECTION_SLOT =
            MENUS.register("ae_mystic_projection_slot", () -> new MenuType<>((id, inventory) ->
                    new MysticProjectionMenu(id, inventory, true, null), FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<EnergyHubMenu>> AE_ENERGY_HUB_CONTROLLER =
            MENUS.register("ae_energy_hub_controller", () -> new MenuType<>((id, inventory) ->
                    new EnergyHubMenu(id, inventory, false, null), FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<EnergyHubMenu>> AE_ENERGY_HUB_UPGRADE =
            MENUS.register("ae_energy_hub_upgrade", () -> new MenuType<>((id, inventory) ->
                    new EnergyHubMenu(id, inventory, true, null), FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<EnergyHubCardMenu>> AE_ENERGY_HUB_CARDS =
            MENUS.register("ae_energy_hub_cards", () -> new MenuType<>((id, inventory) ->
                    new EnergyHubCardMenu(id, inventory, null), FeatureFlags.DEFAULT_FLAGS));

    private ModMenus() {}

    public static void register(IEventBus modEventBus) {
        MENUS.register(modEventBus);
    }
}
