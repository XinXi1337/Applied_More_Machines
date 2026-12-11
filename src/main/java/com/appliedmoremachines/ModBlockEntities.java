package com.appliedmoremachines;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, AppliedMoreMachines.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InfusionPedestaBlockEntity>>
            AE_INFUSION_PEDESTA = ModBlocks.AE_INFUSION_PEDESTA == null ? null : BLOCK_ENTITIES.register("ae_infusion_pedesta", () ->
                    BlockEntityType.Builder.of(
                            InfusionPedestaBlockEntity::new, ModBlocks.AE_INFUSION_PEDESTA.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CraftingCoreBlockEntity>>
            AE_CRAFTING_CORE = ModBlocks.AE_CRAFTING_CORE == null ? null : BLOCK_ENTITIES.register("ae_crafting_core", () ->
                    BlockEntityType.Builder.of(
                            CraftingCoreBlockEntity::new, ModBlocks.AE_CRAFTING_CORE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AEEnchantingTableBlockEntity>>
            AE_ENCHANTING_TABLE = BLOCK_ENTITIES.register("ae_enchanting_table", () ->
                    BlockEntityType.Builder.of(
                            AEEnchantingTableBlockEntity::new, ModBlocks.AE_ENCHANTING_TABLE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AEFishBlockEntity>> AE_FISH =
            BLOCK_ENTITIES.register("ae_fish", () -> BlockEntityType.Builder.of(AEFishBlockEntity::new, ModBlocks.AE_FISH.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FactoryControllerBlockEntity>> AE_FACTORY_CONTROLLER =
            ModBlocks.AE_FACTORY_CONTROLLER == null ? null : BLOCK_ENTITIES.register("ae_factory_controller", () -> BlockEntityType.Builder.of(
                    FactoryControllerBlockEntity::new, ModBlocks.AE_FACTORY_CONTROLLER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FactoryPatternBlockEntity>> AE_FACTORY_PATTERN =
            ModBlocks.AE_FACTORY_PATTERN == null ? null : BLOCK_ENTITIES.register("ae_factory_pattern", () -> BlockEntityType.Builder.of(
                    FactoryPatternBlockEntity::new, ModBlocks.AE_FACTORY_PATTERN.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LatexExtractionProcessorBlockEntity>>
            AE_LATEX_EXTRACTION_PROCESSOR = ModBlocks.AE_LATEX_EXTRACTION_PROCESSOR == null ? null : BLOCK_ENTITIES.register("ae_latex_extraction_processor", () ->
                    BlockEntityType.Builder.of(LatexExtractionProcessorBlockEntity::new,
                            ModBlocks.AE_LATEX_EXTRACTION_PROCESSOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DissolutionChamberBlockEntity>>
            AE_DISSOLUTION_CHAMBER_FRONT = ModBlocks.AE_DISSOLUTION_CHAMBER_FRONT == null ? null : BLOCK_ENTITIES.register("ae_dissolution_chamber_front", () ->
                    BlockEntityType.Builder.of(DissolutionChamberBlockEntity::new,
                            ModBlocks.AE_DISSOLUTION_CHAMBER_FRONT.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidLaserBaseBlockEntity>>
            AE_FLUID_LASER_BASE = ModBlocks.AE_FLUID_LASER_BASE == null ? null : BLOCK_ENTITIES.register("ae_fluid_laser_base", () ->
                    BlockEntityType.Builder.of(FluidLaserBaseBlockEntity::new,
                            ModBlocks.AE_FLUID_LASER_BASE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SalvagingTableBlockEntity>> AE_SALVAGING_TABLE =
            ModBlocks.AE_SALVAGING_TABLE == null ? null : BLOCK_ENTITIES.register(
                    SalvagingTableBlock.ID, () -> BlockEntityType.Builder.of(
                            SalvagingTableBlockEntity::new, ModBlocks.AE_SALVAGING_TABLE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TimeCrystalGrowerBlockEntity>> AE_TIME_CRYSTAL_GROWER =
            ModBlocks.AE_TIME_CRYSTAL_GROWER == null ? null : BLOCK_ENTITIES.register(
                    com.appliedmoremachines.grower.TimeCrystalGrowerItems.ID, () -> BlockEntityType.Builder.of(
                            TimeCrystalGrowerBlockEntity::new, ModBlocks.AE_TIME_CRYSTAL_GROWER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReconstructorBlockEntity>> AE_ATOMIC_RECONSTRUCTOR =
            ModBlocks.AE_ATOMIC_RECONSTRUCTOR == null ? null : BLOCK_ENTITIES.register(ReconstructorBlockEntity.ID,
                    () -> BlockEntityType.Builder.of(ReconstructorBlockEntity::new, ModBlocks.AE_ATOMIC_RECONSTRUCTOR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HammerBlockEntity>> AE_HAMMER =
            ModBlocks.AE_HAMMER == null ? null : BLOCK_ENTITIES.register(HammerBlockEntity.ID,
                    () -> BlockEntityType.Builder.of(HammerBlockEntity::new, ModBlocks.AE_HAMMER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ParticleColliderBlockEntity>> AE_PARTICLE_COLLIDER =
            ModBlocks.AE_PARTICLE_COLLIDER == null ? null : BLOCK_ENTITIES.register(ParticleColliderBlock.ID,
                    () -> BlockEntityType.Builder.of(ParticleColliderBlockEntity::new,ModBlocks.AE_PARTICLE_COLLIDER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SieveBlockEntity>> AE_SIEVE =
            ModBlocks.AE_SIEVE == null ? null : BLOCK_ENTITIES.register(SieveBlockEntity.ID,
                    () -> BlockEntityType.Builder.of(SieveBlockEntity::new, ModBlocks.AE_SIEVE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<QuestDetectorBlockEntity>> AE_QUESTS_DETECTOR =
            ModBlocks.AE_QUESTS_DETECTOR == null ? null : BLOCK_ENTITIES.register(QuestDetectorBlock.ID,
                    () -> BlockEntityType.Builder.of(QuestDetectorBlockEntity::new, ModBlocks.AE_QUESTS_DETECTOR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WorldModulationBlockEntity>> AE_WORLD_MODULATION =
            ModBlocks.AE_WORLD_MODULATION == null ? null : BLOCK_ENTITIES.register(WorldModulationBlock.ID,
                    () -> BlockEntityType.Builder.of(WorldModulationBlockEntity::new, ModBlocks.AE_WORLD_MODULATION.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BeeNestBlockEntity>> AE_BEE_NEST =
            ModBlocks.AE_BEE_NEST == null ? null : BLOCK_ENTITIES.register(BeeNestBlockEntity.ID,
                    () -> BlockEntityType.Builder.of(BeeNestBlockEntity::new, ModBlocks.AE_BEE_NEST.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BeeGeneBankBlockEntity>> AE_BEE_GENE_BANK =
            ModBlocks.AE_BEE_GENE_BANK == null ? null : BLOCK_ENTITIES.register(BeeGeneBankBlockEntity.ID,
                    () -> BlockEntityType.Builder.of(BeeGeneBankBlockEntity::new, ModBlocks.AE_BEE_GENE_BANK.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EmpowererBlockEntity>> AE_EMPOWERER =
            ModBlocks.AE_EMPOWERER == null ? null : BLOCK_ENTITIES.register(EmpowererBlockEntity.ID,
                    () -> BlockEntityType.Builder.of(EmpowererBlockEntity::new, ModBlocks.AE_EMPOWERER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WorldInteractionBlockEntity>> AE_WORLD_INTERACTION_MACHINE =
            ModBlocks.AE_WORLD_INTERACTION_MACHINE == null ? null : BLOCK_ENTITIES.register(
                    com.appliedmoremachines.world.WorldInteractionItems.ID, () -> BlockEntityType.Builder.of(
                            WorldInteractionBlockEntity::new, ModBlocks.AE_WORLD_INTERACTION_MACHINE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReactorControllerBlockEntity>> AE_REACTORS_CONTROLLER =
            ModBlocks.AE_REACTORS_CONTROLLER == null ? null : BLOCK_ENTITIES.register("ae_reactors_controller", () ->
                    BlockEntityType.Builder.of(ReactorControllerBlockEntity::new, ModBlocks.AE_REACTORS_CONTROLLER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReactorPatternBlockEntity>> AE_REACTORS_PATTERN =
            ModBlocks.AE_REACTORS_PATTERN == null ? null : BLOCK_ENTITIES.register("ae_reactors_pattern", () ->
                    BlockEntityType.Builder.of(ReactorPatternBlockEntity::new, ModBlocks.AE_REACTORS_PATTERN.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AEBrewingBlockEntity>> AE_BREWING =
            BLOCK_ENTITIES.register("ae_brewing", () -> BlockEntityType.Builder.of(
                    AEBrewingBlockEntity::new, ModBlocks.AE_BREWING.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AEEnergizingBlockEntity>> AE_ENERGIZING_ORB =
            ModBlocks.AE_ENERGIZING_ORB == null ? null : BLOCK_ENTITIES.register("ae_energizing_orb", () -> BlockEntityType.Builder.of(
                    AEEnergizingBlockEntity::new, ModBlocks.AE_ENERGIZING_ORB.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<appeng.blockentity.misc.InscriberBlockEntity>> INSCRIBER_X8 =
            BLOCK_ENTITIES.register("inscriber_x8", () -> createInscriber(ModBlocks.INSCRIBER_X8.get(), 8));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<appeng.blockentity.misc.InscriberBlockEntity>> INSCRIBER_X64 =
            BLOCK_ENTITIES.register("inscriber_x64", () -> createInscriber(ModBlocks.INSCRIBER_X64.get(), 64));

    private static BlockEntityType<appeng.blockentity.misc.InscriberBlockEntity> createInscriber(
            appeng.block.misc.InscriberBlock block, int parallel) {
        var holder = new java.util.concurrent.atomic.AtomicReference<BlockEntityType<appeng.blockentity.misc.InscriberBlockEntity>>();
        BlockEntityType<appeng.blockentity.misc.InscriberBlockEntity> type = BlockEntityType.Builder
                .<appeng.blockentity.misc.InscriberBlockEntity>of((pos, state) ->
                        new ParallelInscriberBlockEntity(holder.get(), pos, state, parallel), block).build(null);
        holder.set(type);
        block.setBlockEntity(appeng.blockentity.misc.InscriberBlockEntity.class, type, null, null);
        appeng.blockentity.AEBaseBlockEntity.registerBlockEntityItem(type, block.asItem());
        return type;
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AEHiddenBackupPowerBlockEntity>> AE_HIDDEN_BACKUP_POWER =
            ModBlocks.AE_HIDDEN_BACKUP_POWER == null ? null : BLOCK_ENTITIES.register("ae_hidden_backup_power", () ->
                    BlockEntityType.Builder.of(AEHiddenBackupPowerBlockEntity::new, ModBlocks.AE_HIDDEN_BACKUP_POWER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AdaptiveCompactFactoryBlockEntity>> AE_ADAPTIVE_COMPACT_FACTORY =
            BLOCK_ENTITIES.register("ae_adaptive_compact_factory", () -> BlockEntityType.Builder.of(
                    AdaptiveCompactFactoryBlockEntity::new, ModBlocks.AE_ADAPTIVE_COMPACT_FACTORY.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AEContainerProtectionBlockEntity>> AE_CONTAINER_PROTECTION =
            BLOCK_ENTITIES.register("ae_container_protection", () -> BlockEntityType.Builder.of(
                    AEContainerProtectionBlockEntity::new, ModBlocks.AE_CONTAINER_PROTECTION.get()).build(null));

    private ModBlockEntities() {}

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MultiblockDisplayBlockEntity>> AE_MULTIBLOCK_DISPLAY =
            BLOCK_ENTITIES.register(MultiblockDisplayBlock.ID, () -> BlockEntityType.Builder.of(
                    MultiblockDisplayBlockEntity::new, ModBlocks.AE_MULTIBLOCK_DISPLAY.get()).build(null));

    public static void register(IEventBus modEventBus) {
        BLOCK_ENTITIES.register(modEventBus);
    }
}
