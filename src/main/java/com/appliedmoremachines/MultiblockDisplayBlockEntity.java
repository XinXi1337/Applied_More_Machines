package com.appliedmoremachines;
import com.appliedmoremachines.production.MachineUpgradeRules;

import appeng.api.config.Actionable;
import appeng.api.stacks.AEKey;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IManagedGridNode;
import appeng.api.storage.IStorageProvider;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.util.AECableType;
import appeng.helpers.patternprovider.PatternContainer;
import appeng.me.helpers.BlockEntityNodeListener;
import appeng.me.helpers.IGridConnectedBlockEntity;
import com.appliedmoremachines.processing.MachineTime;
import com.appliedmoremachines.occultism.MysticProcessor;
import com.appliedmoremachines.factory.FactoryUpgradeOrders;
import com.appliedmoremachines.occultism.PentacleRequirements;
import com.appliedmoremachines.structure.MysticProjectionFormation;
import com.appliedmoremachines.tower.TowerProcessor;
import com.appliedmoremachines.tower.TowerOrders;
import com.appliedmoremachines.structure.StructureUnlocks;
import com.appliedmoremachines.structure.StructureUnlocks.Structure;
import com.appliedmoremachines.structure.ImmersiveTowerFormation;
import com.appliedmoremachines.structure.EnergyHubFormation;
import com.appliedmoremachines.structure.MysticProjectionStructure;
import com.appliedmoremachines.structure.MysticRitualAnimation;
import com.appliedmoremachines.structure.StructureCheckClock;
import com.appliedmoremachines.power.EnergyHubData;
import com.appliedmoremachines.power.EnergyHubStorage;
import com.appliedmoremachines.power.EnergyHubUpgrades;
import com.appliedmoremachines.power.EnergyHubGeneration;
import com.appliedmoremachines.power.EnergyHubGenerators;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.Nameable;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class MultiblockDisplayBlockEntity extends BlockEntity
        implements IGridConnectedBlockEntity, MenuProvider, Nameable, PatternContainer, MachineTime.Target, MaterialOrderHost {
    public enum Role { NONE, CONTROLLER, PATTERN, PROJECTION_SLOT, ENERGY_HUB_CONTROLLER, ENERGY_HUB_UPGRADE,
        IMMERSIVE_TOWER_CONTROLLER, IMMERSIVE_TOWER_PATTERN }
    public static final boolean RITUAL_TECH_TEST = false;

    private static final int SLOTS = FactoryPatternMenu.PATTERN_SLOT_COUNT;
    private final StructureCheckClock check = new StructureCheckClock();
    private final MachineTime.State machineTime = new MachineTime.State();
    private final MysticProcessor mystic = new MysticProcessor(this);
    private final FactoryUpgradeOrders materialOrders = new FactoryUpgradeOrders(this, this::materialOrderGrid,
            () -> getMainNode().getNode(), this::canOrderMaterials, true, this::insertOrderedMaterials);
    private java.util.UUID materialOrderPlayer;
    private final EnergyHubStorage energyStorage = new EnergyHubStorage(this::activeEnergyData);
    private final ICraftingProvider displayCrafting = TowerProcessor.provider(this);
    private SimpleContainer immersiveTowerCards;
    private IManagedGridNode mainNode = newNode();
    private Role role = Role.NONE;
    private MysticProjectionFormation formation;
    private EnergyHubFormation energyHub;
    private ImmersiveTowerFormation immersiveTower;
    private net.minecraft.world.level.block.Rotation towerViewRotation;
    private long energyAnimationStart;
    private java.util.UUID placedBy;
    private java.util.UUID hubOwner;
    private java.util.UUID energySelectionPlayer;
    private boolean formed;
    private boolean towerAssignable;
    private boolean assignable;
    private boolean selected;
    private boolean energyHubSelected;
    private boolean immersiveTowerSelected;
    private java.util.UUID projectionPlayer;
    private boolean projection;
    private boolean effectsDisabled;
    private Direction displayWallFront;
    private long ritualAnimationStart;
    private BlockPos ritualLight;
    private SimpleContainer projectionItems;
    private SimpleContainer energyUpgradeItems;
    private final java.util.Set<Player> energyOrderFromCards = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private int energyAssemblies;
    private long lastEnergyPush = Long.MIN_VALUE;
    private boolean energyMountRefresh;
    private long energyBalance;
    private long energyGeneration;
    private final EnergyHubGeneration generation = new EnergyHubGeneration(this);
    private boolean energyConnected;
    private final java.util.ArrayList<ItemStack> installedEnergyCards = new java.util.ArrayList<>();
    private int[] energyStats = {10, 10, 10};
    private final NonNullList<ItemStack> patterns = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private int usedPatterns;
    private long mysticIllegalSlots;
    private ResourceLocation clientRitual;
    private long clientRitualStart, clientRitualEnd;
    private List<ItemStack> clientMissing = List.of(), materialPatternMissing = List.of();
    private int clientParallel = 1, clientDuration = 160;
    private boolean clientConnected;
    private int dismantleClicks;
    private long dismantleAt;
    private java.util.UUID dismantlePlayer;

    private final Container patternInventory = new Container() {
        @Override public int getContainerSize() { return SLOTS; }
        @Override public int getMaxStackSize() { return 1; }
        @Override public boolean isEmpty() { return usedPatterns == 0; }
        @Override public ItemStack getItem(int slot) { return patterns.get(slot); }
        @Override public ItemStack removeItem(int slot, int count) {
            var removed = ContainerHelper.removeItem(patterns, slot, count);
            if (!removed.isEmpty()) patternsChanged();
            return removed;
        }
        @Override public ItemStack removeItemNoUpdate(int slot) {
            var removed = ContainerHelper.takeItem(patterns, slot);
            if (!removed.isEmpty()) patternsChanged();
            return removed;
        }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) {
            return isPatternScreen() && slot >= 0 && slot < SLOTS && FactoryPatternBlockEntity.acceptsPattern(stack);
        }
        @Override public void setItem(int slot, ItemStack stack) {
            if (!isPatternScreen() || slot < 0 || slot >= SLOTS || !stack.isEmpty() && !canPlaceItem(slot, stack)) return;
            patterns.set(slot, stack.copyWithCount(1));
            patternsChanged();
        }
        @Override public void setChanged() { patternsChanged(); }
        @Override public boolean stillValid(Player player) { return isPatternScreen() && canAccess(player); }
        @Override public void clearContent() {
            patterns.clear();
            patternsChanged();
        }
    };
    private final InternalInventory terminalPatterns = new InternalInventory() {
        @Override public int size() { return SLOTS; }
        @Override public int getSlotLimit(int slot) { return 1; }
        @Override public ItemStack getStackInSlot(int slot) { return patternInventory.getItem(slot); }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return isVisibleInTerminal() && patternInventory.canPlaceItem(slot, stack); }
        @Override public void setItemDirect(int slot, ItemStack stack) { patternInventory.setItem(slot, stack); }
        @Override public void sendChangeNotification(int slot) { patternsChanged(); }
    };

    public MultiblockDisplayBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AE_MULTIBLOCK_DISPLAY.get(), pos, state);
    }

    private IManagedGridNode newNode() {
        return GridHelper.createManagedNode(this, BlockEntityNodeListener.INSTANCE)
                .setInWorldNode(true).setExposedOnSides(EnumSet.allOf(Direction.class))
                .setFlags(GridFlags.REQUIRE_CHANNEL).setTagName("MainNode").setIdlePowerUsage(0)
                .setVisualRepresentation(ModBlocks.AE_MULTIBLOCK_DISPLAY_ITEM.get())
                .addService(ICraftingProvider.class, displayCrafting)
                .addService(ICraftingRequester.class, materialOrders)
                .addService(IStorageProvider.class, mounts -> {
                    if (EnergyHubStorage.available() && activeEnergyData() != null) mounts.mount(energyStorage, Integer.MIN_VALUE);
                });
    }

    @Override public IManagedGridNode getMainNode() { return mainNode; }
    @Override public AECableType getCableConnectionType(Direction side) { return AECableType.SMART; }
    @Override public void saveChanges() { setChanged(); }
    @Override public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        if (role == Role.ENERGY_HUB_CONTROLLER) energyMountRefresh = true;
    }
    @Override public MachineTime.State machineTime() { return machineTime; }
    @Override public boolean acceptsMachineTime() { return role == Role.IMMERSIVE_TOWER_CONTROLLER; }
    @Override public IGrid getGrid() { return mainNode.getGrid(); }
    @Override public boolean isVisibleInTerminal() { return isPatternScreen() && formed && mainNode.isActive(); }
    @Override public InternalInventory getTerminalPatternInventory() {
        return isPatternScreen() ? terminalPatterns : InternalInventory.empty();
    }
    @Override public long getTerminalSortOrder() { return worldPosition.asLong(); }
    @Override public PatternContainerGroup getTerminalGroup() {
        return new PatternContainerGroup(AEItemKey.of(ModBlocks.AE_MULTIBLOCK_DISPLAY.get()), getDisplayName(), List.of());
    }

    public Role role() { return role; }
    public boolean formed() { return formed; }
    public int usedPatterns() { return usedPatterns; }
    public boolean canOpenSetup() { return !formed && role == Role.NONE; }
    public boolean hasMenu() { return role != Role.NONE || canOpenSetup(); }
    private boolean isPatternScreen() { return role == Role.PATTERN || role == Role.IMMERSIVE_TOWER_PATTERN; }
    boolean isImmersiveTowerMember() {
        return immersiveTower != null || role == Role.IMMERSIVE_TOWER_CONTROLLER || role == Role.IMMERSIVE_TOWER_PATTERN;
    }
    public boolean canBecomeMysticPattern() { return canBecomePattern() && !towerAssignable; }
    public boolean isPatternAssembly() { return isPatternScreen(); }
    public boolean effectsDisabled() { return effectsDisabled; }
    public Direction displayWallFront() { return displayWallFront; }
    public long ritualAnimationStart() { return ritualAnimationStart; }
    public boolean canBecomePattern() { return role == Role.NONE && formed && assignable; }
    public boolean projectionEnabled() {
        if (!projection) return false;
        Structure structure = role == Role.IMMERSIVE_TOWER_CONTROLLER || immersiveTowerSelected ? Structure.TOWER
                : role == Role.ENERGY_HUB_CONTROLLER || energyHubSelected ? Structure.ENERGY : Structure.MYSTIC;
        if (level instanceof ServerLevel server && !StructureUnlocks.allowed(server, projectionPlayer, structure)) return false;
        return role == Role.CONTROLLER || role == Role.ENERGY_HUB_CONTROLLER || role == Role.IMMERSIVE_TOWER_CONTROLLER
                || canOpenSetup() && (energyHubSelected ? !(level instanceof ServerLevel) || EnergyHubOperations.maySelect(this, energySelectionPlayer)
                        : immersiveTowerSelected || com.appliedmoremachines.occultism.OccultismRecipes.loaded());
    }

    java.util.UUID formationOwner() { return energyOwner(); }
    boolean mayUseStructure(Player player, Structure structure) {
        return level instanceof ServerLevel server && StructureUnlocks.allowed(server, player.getUUID(), structure)
                && (formationOwner() == null || StructureUnlocks.allowed(server, formationOwner(), structure));
    }

    public IGrid immersiveTowerGrid() {
        if (!mainNode.isActive() || !mainNode.isOnline()) return null;
        var grid=mainNode.getGrid();
        if (grid!=null) for (var node:grid.getNodes()) {
            if (!(node.getOwner() instanceof MultiblockDisplayBlockEntity screen)
                    || immersiveTower==null && screen!=this || immersiveTower!=null && !immersiveTower.equals(screen.immersiveTower)) return grid;
        }
        return null;
    }

    public TowerProcessor towerProcessor() {
        return role == Role.IMMERSIVE_TOWER_CONTROLLER && level instanceof ServerLevel server
                ? TowerOrders.get(server.getServer()).at(server, worldPosition) : null;
    }

    public boolean confirmImmersiveTowerWork() { return ImmersiveTowerOperations.confirmWork(this); }
    public List<MultiblockDisplayBlockEntity> immersiveTowerAssemblies() {
        if (!formed || immersiveTower == null || role != Role.IMMERSIVE_TOWER_CONTROLLER) return List.of();
        var assemblies = new java.util.ArrayList<MultiblockDisplayBlockEntity>();
        for (int i = 0; i < ImmersiveTowerFormation.SCREENS.size(); i++) {
            var pos = immersiveTower.screen(i);
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof MultiblockDisplayBlockEntity screen
                    && screen.role == Role.IMMERSIVE_TOWER_PATTERN && immersiveTower.equals(screen.immersiveTower)) {
                assemblies.add(screen);
            }
        }
        return assemblies;
    }

    private void invalidateTowerPatterns() {
        if (immersiveTower != null && level instanceof ServerLevel server && level.hasChunkAt(immersiveTower.anchor())
                && level.getBlockEntity(immersiveTower.anchor()) instanceof MultiblockDisplayBlockEntity controller) {
            var processor = controller.towerProcessor();
            if (processor != null) processor.invalidate();
        }
    }

    SimpleContainer towerCards() {
        if (immersiveTowerCards != null) return immersiveTowerCards;
        immersiveTowerCards = new SimpleContainer(ImmersiveTowerMenu.UPGRADES) {
            @Override public int getMaxStackSize() { return 1; }
            @Override public boolean canPlaceItem(int slot, ItemStack stack) { return ImmersiveTowerMenu.speedType(stack) > 0
                    && MachineUpgradeRules.allowed(level, MachineUpgradeRules.TOWER, stack); }
            @Override public void setItem(int slot, ItemStack stack) {
                if (stack.isEmpty() || canPlaceItem(slot, stack)) super.setItem(slot, stack.copyWithCount(1));
            }
            @Override public void setChanged() { super.setChanged(); MultiblockDisplayBlockEntity.this.sync(); }
        };
        return immersiveTowerCards;
    }

    private int towerCards(int tier) {
        if (immersiveTowerCards == null) return 0;
        int count = 0;
        for (var stack : immersiveTowerCards.getItems()) if (ImmersiveTowerMenu.speedType(stack) == tier) count++;
        return count;
    }
    public int towerParallel() { return 8 + 8 * towerCards(1) + 16 * towerCards(2); }
    public int towerDuration() { return Math.max(1, 160 - 16 * towerCards(1) - 40 * towerCards(2)); }

    @Override public void setOwner(Player player) {
        mainNode.setOwningPlayer(player);
        placedBy = player.getUUID();
        setChanged();
    }

    java.util.UUID energyOwner() {
        if (hubOwner != null) return hubOwner;
        if (placedBy != null) return placedBy;
        var node = mainNode.getNode();
        return node == null ? null : node.getOwningPlayerProfileId();
    }

    void bindEnergyOwner(java.util.UUID player) { hubOwner = player; setChanged(); }
    boolean mayManageEnergy(Player player) { return player.getUUID().equals(energyOwner()); }
    boolean hasEnergySelection(Player player) { return player.getUUID().equals(energySelectionPlayer); }
    public boolean energyHubSelected() { return energyHubSelected; }
    public boolean immersiveTowerSelected() { return immersiveTowerSelected; }
    public MysticProjectionFormation knownFormation() { return formation; }
    public MysticProcessor mystic() { return mystic; }
    public long mysticIllegalSlots() { return mysticIllegalSlots; }
    public ResourceLocation clientRitual() { return clientRitual; }
    public boolean clientRitualTakesPriority() { return clientRitual != null && clientRitualEnd == 0; }
    public long clientRitualStart() { return clientRitualStart; }
    public long clientRitualEnd() { return clientRitualEnd; }
    public List<ItemStack> clientMissing() { return clientMissing; }
    public List<ItemStack> materialPatternMissing() { return materialPatternMissing; }
    public int clientParallel() { return clientParallel; }
    public int clientDuration() { return clientDuration; }
    public boolean clientConnected() { return clientConnected; }
    boolean selected() { return selected; }
    MysticProjectionFormation formation() { return formation; }
    EnergyHubFormation energyHub() { return energyHub; }
    ImmersiveTowerFormation immersiveTower() { return immersiveTower; }
    net.minecraft.world.level.block.Rotation towerViewRotation() { return towerViewRotation; }
    public long energyAnimationStart() { return energyAnimationStart; }
    boolean checkDue(long now) { return check.due(now); }
    void checked(long now) { check.checked(now); }

    void updateFormation(MysticProjectionFormation next, int index, boolean active, long now) {
        if (energyHub != null || role == Role.ENERGY_HUB_CONTROLLER || role == Role.ENERGY_HUB_UPGRADE
                || isImmersiveTowerMember()) return;
        formation = next;
        check.checked(now);
        Role before = role;
        if (active && index == MysticProjectionFormation.RIGHT_CONTROLLER && (role == Role.NONE || role == Role.CONTROLLER)) {
            role = Role.PROJECTION_SLOT;
        } else if (active && role == Role.NONE) {
            if (index == MysticProjectionFormation.BUILD_ANCHOR) {
                role = Role.CONTROLLER;
            } else if (index == MysticProjectionFormation.DEFAULT_PATTERN) {
                role = Role.PATTERN;
            }
        }
        boolean eligible = active && MysticProjectionFormation.optional(index);
        Direction wallFront = active && index == MysticProjectionFormation.BUILD_ANCHOR && role == Role.CONTROLLER
                ? next.rotation().rotate(Direction.WEST) : null;
        boolean formedNow = active && !formed;
        boolean changed = formed != active || assignable != eligible || before != role || displayWallFront != wallFront
                || active && selected;
        if (wallFront != null && displayWallFront != wallFront) ritualAnimationStart = now;
        displayWallFront = wallFront;
        if (wallFront == null) clearRitualLight(true);
        formed = active;
        assignable = eligible;
        if (active) {
            if (formedNow || before != role) projection = false;
            selected = false;
            energyHubSelected = immersiveTowerSelected = false;
        }
        if (!active && role == Role.PATTERN) setMysticIllegalSlots(0);
        if (changed) { mystic.invalidate(); sync(); }
    }

    boolean assignPattern() {
        if (!canBecomePattern()) return false;
        role = towerAssignable ? Role.IMMERSIVE_TOWER_PATTERN : Role.PATTERN;
        if (towerAssignable) invalidateTowerPatterns(); else invalidateMystic();
        assignable = towerAssignable = false;
        sync();
        return true;
    }

    boolean canJoinImmersiveTower(ImmersiveTowerFormation candidate, int index) {
        if (formed && !candidate.equals(immersiveTower)) return false;
        return switch (role) {
            case NONE -> true;
            case IMMERSIVE_TOWER_CONTROLLER -> index == ImmersiveTowerFormation.CONTROLLER;
            case IMMERSIVE_TOWER_PATTERN -> ImmersiveTowerFormation.defaultPattern(index) || ImmersiveTowerFormation.optionalPattern(index);
            default -> false;
        };
    }

    void updateImmersiveTower(ImmersiveTowerFormation next, int index, boolean active, long now) {
        var before = role;
        if (active) {
            if (index == ImmersiveTowerFormation.CONTROLLER) role = Role.IMMERSIVE_TOWER_CONTROLLER;
            else if (ImmersiveTowerFormation.defaultPattern(index)) role = Role.IMMERSIVE_TOWER_PATTERN;
            formation = null;
        }
        boolean eligible = active && role == Role.NONE && ImmersiveTowerFormation.optionalPattern(index);
        boolean changed = formed != active || role != before || assignable != eligible || active && selected;
        immersiveTower = active ? next : null;
        towerViewRotation = active && index == ImmersiveTowerFormation.CONTROLLER ? next.rotation() : null;
        if (!active && role == Role.IMMERSIVE_TOWER_PATTERN && mysticIllegalSlots != 0) {
            mysticIllegalSlots = 0;
            changed = true;
        }
        check.checked(now);
        formed = active;
        assignable = towerAssignable = eligible;
        if (active) {
            if (changed) projection = false;
            selected = energyHubSelected = immersiveTowerSelected = false;
            energySelectionPlayer = null;
        }
        if (changed) {
            var processor = towerProcessor();
            if (processor != null) processor.invalidate();
            sync();
        }
    }

    boolean canJoinEnergyHub(EnergyHubFormation candidate, BlockPos offset) {
        return (role == Role.NONE || offset.equals(EnergyHubFormation.ANCHOR) && role == Role.ENERGY_HUB_CONTROLLER
                || offset.equals(EnergyHubFormation.UPGRADE) && role == Role.ENERGY_HUB_UPGRADE)
                && (!formed || candidate.equals(energyHub));
    }

    void updateEnergyHub(EnergyHubFormation next, BlockPos offset, boolean active, long now) {
        boolean anchor = offset.equals(EnergyHubFormation.ANCHOR);
        var previousRole = role;
        boolean changed = formed != active || active && selected;
        if (anchor && active && (!formed || previousRole != Role.ENERGY_HUB_CONTROLLER)) energyAnimationStart = now;
        energyHub = active ? next : null;
        if (active) {
            if (anchor) role = Role.ENERGY_HUB_CONTROLLER;
            else if (offset.equals(EnergyHubFormation.UPGRADE)) role = Role.ENERGY_HUB_UPGRADE;
            formation = null;
            selected = energyHubSelected = immersiveTowerSelected = false;
            if (changed || previousRole != role) projection = false;
        }
        check.checked(now);
        formed = active;
        if (changed || previousRole != role) {
            if (anchor) {
                energyMountRefresh = true;
                updateEnergyBalance();
            }
            sync();
        }
    }

    void toggleSelected() { toggleSelected(false); }

    boolean toggleSelected(boolean energyHub) { return toggleSelected(energyHub, null); }

    boolean toggleSelected(boolean energyHub, java.util.UUID player) {
        if (!energyHub && !com.appliedmoremachines.occultism.OccultismRecipes.loaded()) return false;
        if (energyHub && !EnergyHubOperations.maySelect(this, player)) return false;
        if (!selected || immersiveTowerSelected || energyHubSelected != energyHub
                || energyHub && !java.util.Objects.equals(player, energySelectionPlayer)) {
            selected = true;
            energyHubSelected = energyHub;
            energySelectionPlayer = energyHub ? player : null;
        } else selected = energyHubSelected = false;
        immersiveTowerSelected = false;
        projection = false;
        sync();
        return true;
    }

    void toggleImmersiveTowerSelected() {
        selected = immersiveTowerSelected = !selected || !immersiveTowerSelected;
        energyHubSelected = projection = false;
        energySelectionPlayer = null;
        sync();
    }

    void toggleProjection() { toggleProjection(formationOwner()); }

    void toggleProjection(java.util.UUID player) {
        projection = !projection;
        projectionPlayer = projection ? player : null;
        sync();
    }

    void toggleEffects() {
        if (role != Role.CONTROLLER) return;
        effectsDisabled = !effectsDisabled;
        if (effectsDisabled) clearRitualLight(true);
        if (!effectsDisabled && level != null) ritualAnimationStart = level.getGameTime();
        sync();
    }

    public void syncMysticDisplay() { sync(); }
    public void setMysticIllegalSlots(long slots) {
        if (mysticIllegalSlots != slots) { mysticIllegalSlots = slots; sync(); }
    }
    public int mysticParallel() { return projectionMetrics().parallel(); }
    public int mysticDuration() { return projectionMetrics().durationTicks(); }
    public boolean confirmMysticWork() { return MysticProjectionOperations.confirmWork(this); }

    public MultiblockDisplayBlockEntity leftMysticController() {
        return formation == null ? null : member(MysticProjectionFormation.BUILD_ANCHOR, Role.CONTROLLER);
    }
    private MultiblockDisplayBlockEntity member(int index, Role expected) {
        if (formation == null || level == null) return null;
        var pos = formation.screen(index);
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof MultiblockDisplayBlockEntity other
                && other.role == expected && formation.equals(other.formation) ? other : null;
    }
    public Container mysticSupplies() {
        var right = member(MysticProjectionFormation.RIGHT_CONTROLLER, Role.PROJECTION_SLOT);
        return right == null ? null : right.projectionItems();
    }
    public List<MultiblockDisplayBlockEntity> mysticAssemblies() {
        var result = new java.util.ArrayList<MultiblockDisplayBlockEntity>(3);
        for (int i : new int[]{0, 2, 4}) {
            var assembly = member(i, Role.PATTERN);
            if (assembly != null) result.add(assembly);
        }
        return result;
    }

    private boolean canOrderMaterials() { return formed && (role == Role.CONTROLLER && displayWallFront != null
            || role == Role.ENERGY_HUB_CONTROLLER && ownedEnergyData() != null); }

    private IGrid materialOrderGrid() {
        return canOrderMaterials() && getMainNode().isActive() ? getMainNode().getGrid() : null;
    }

    boolean requestMysticMaterials(Player player) {
        var grid = materialOrderGrid();
        if (grid == null || materialOrders.busy() || !(player instanceof ServerPlayer server) || !canConfirmMaterialOrder(player)) return false;
        var shortages = new java.util.LinkedHashMap<AEItemKey, Long>();
        for (var item : mystic.missing()) shortages.merge(AEItemKey.of(item), (long)item.getCount(), Math::max);
        if (shortages.isEmpty()) return false;
        var missingPatterns = FactoryUpgradeOrders.missingPatterns(grid.getCraftingService(), shortages.keySet());
        setMaterialPatternMissing(missingPatterns.stream().map(key -> ((AEItemKey)key).toStack(1)).toList());
        return EnergyHubCrafting.open(this, server, shortages);
    }

    long insertOrderedMaterials(AEKey key, long amount, Actionable mode) {
        if (!(key instanceof AEItemKey item) || amount <= 0 || role != Role.CONTROLLER || !canOrderMaterials()) return 0;
        var inventory = mysticSupplies();
        if (inventory == null) return 0;
        var sample = item.getReadOnlyStack();
        boolean singleSlot = PentacleRequirements.center(sample) || PentacleRequirements.bowl(sample);
        int capacity = PentacleRequirements.center(sample) ? 1 : Math.min(64, inventory.getMaxStackSize(sample));
        long remaining = amount;
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            for (int slot = 0; slot < MysticProjectionMenu.MATERIAL_SLOTS && remaining > 0; slot++) {
                var current = inventory.getItem(slot);
                if (current.isEmpty() != (pass == 1)
                        || !current.isEmpty() && !ItemStack.isSameItemSameComponents(current, sample)
                        || !inventory.canPlaceItem(slot, sample)) continue;
                int inserted = (int)Math.min(remaining, Math.max(0, capacity - current.getCount()));
                if (inserted == 0) continue;
                if (!mode.isSimulate()) inventory.setItem(slot, item.toStack(current.getCount() + inserted));
                remaining -= inserted;
                if (singleSlot) return amount - remaining;
            }
        }
        return amount - remaining;
    }

    private void reportMaterialOrder(ServerLevel server) {
        var missing = materialOrders.takeMissingAmounts();
        if (materialOrderPlayer != null && !missing.isEmpty()) {
            var player = server.getServer().getPlayerList().getPlayer(materialOrderPlayer);
            if (player != null) player.displayClientMessage(materialOrderMessage(missing), false);
        }
        if (materialOrderPlayer != null && !materialOrders.busy()) {
            materialOrderPlayer = null;
            setChanged();
        }
    }

    static Component materialOrderMessage(java.util.Map<AEKey, Long> missing) {
        var message = Component.translatable("gui.ae2mm.mystic_projection.order_missing_ingredients");
        missing.forEach((key, amount) -> message.append("\n").append(Component.translatable(
                "gui.ae2mm.mystic_projection.material_amount", key.getDisplayName().copy().withStyle(net.minecraft.ChatFormatting.RED), amount)));
        return message.withStyle(net.minecraft.ChatFormatting.RED);
    }

    private void setMaterialPatternMissing(List<ItemStack> items) {
        if (ItemStack.listMatches(materialPatternMissing, items)) return;
        materialPatternMissing = items;
        sync();
    }

    private void refreshMaterialPatternMissing() {
        if (materialPatternMissing.isEmpty()) return;
        var grid = materialOrderGrid();
        var needed = mystic.missing();
        setMaterialPatternMissing(materialPatternMissing.stream().filter(stack -> needed.stream().anyMatch(item -> item.is(stack.getItem())))
                .filter(stack -> grid == null || !grid.getCraftingService().isCraftable(AEItemKey.of(stack))).toList());
    }
    private void invalidateMystic() {
        var controller = leftMysticController();
        if (controller != null) controller.mystic.invalidate();
    }

    int dismantleClicks() { return dismantleClicks; }
    void recordMysticDismantle(Player player) {
        recordDismantle(player, false);
    }

    void recordDismantle(Player player, boolean energy) {
        if (!(level instanceof ServerLevel server) || !formed) return;
        long now = server.getGameTime();
        if (!player.getUUID().equals(dismantlePlayer) || now - dismantleAt > 20) dismantleClicks = 0;
        dismantlePlayer = player.getUUID(); dismantleAt = now;
        if (++dismantleClicks >= 8) {
            dismantleClicks = 0;
            if (energy) EnergyHubOperations.dismantle(this, player);
            else MysticProjectionOperations.dismantle(this, player);
        }
    }

    void recordTowerDismantle(Player player) {
        if (!(level instanceof ServerLevel server) || !formed) return;
        long now = server.getGameTime();
        if (!player.getUUID().equals(dismantlePlayer) || now - dismantleAt > 20) dismantleClicks = 0;
        dismantlePlayer = player.getUUID(); dismantleAt = now;
        if (++dismantleClicks >= 8) { dismantleClicks = 0; ImmersiveTowerOperations.dismantle(this, player); }
    }

    public long energyBalance() { return energyBalance; }
    public long energyGeneration() { return energyGeneration; }
    public boolean energyConnected() { return energyConnected; }
    int energyStat(int index) { return energyStats[index]; }
    boolean energyStacksEnabled() { return EnergyHubUpgrades.STACK.installedCount(installedEnergyCards) == EnergyHubUpgrades.STACK.limit(); }
    int energyAssemblies() { return energyAssemblies; }
    boolean installEnergyAssembly(EnergyHubGenerators family) {
        int bit = 1 << family.ordinal();
        if (role != Role.ENERGY_HUB_UPGRADE || !family.assembled() || (energyAssemblies & bit) != 0
                || !energyUpgradeItems().getItem(family.ordinal()).isEmpty()) return false;
        energyAssemblies |= bit;
        setChanged();
        return true;
    }
    long energyCapacity() { return EnergyHubData.CAPACITY * energyStats[2] / 10; }
    java.util.List<ItemStack> installedEnergyCards() { return java.util.Collections.unmodifiableList(installedEnergyCards); }
    IGrid energyOrderGrid() { return role == Role.ENERGY_HUB_CONTROLLER ? materialOrderGrid() : null; }
    FactoryUpgradeOrders energyOrders() { return materialOrders; }

    @Override public appeng.api.networking.IGridNode getActionableNode() {
        if (role != Role.ENERGY_HUB_UPGRADE) return IGridConnectedBlockEntity.super.getActionableNode();
        var controller = energyController();
        return controller == null || controller.energyOrderGrid() == null ? null : controller.getMainNode().getNode();
    }

    public boolean canConfirmEnergyOrder(Player player) {
        return role == Role.ENERGY_HUB_UPGRADE && canAccess(player) && player.getAbilities().mayBuild
                && level.mayInteract(player, worldPosition) && getActionableNode() != null;
    }

    @Override public boolean canConfirmMaterialOrder(Player player) {
        if (role != Role.CONTROLLER) return canConfirmEnergyOrder(player);
        if (level != player.level() || isRemoved() || player.isSpectator() || !player.getAbilities().mayBuild
                || level.getBlockEntity(worldPosition) != this || !level.mayInteract(player, worldPosition)
                || materialOrderGrid() == null || formation == null) return false;
        var orderScreen = formation.screen(MysticProjectionFormation.ORDER_SCREEN);
        return canAccess(player) || level.mayInteract(player, orderScreen) && player.canInteractWithBlock(orderScreen, 4);
    }

    @Override public ICraftingRequester materialOrderRequester() { return role == Role.CONTROLLER ? materialOrders : null; }

    @Override public void trackMaterialOrder(appeng.api.networking.crafting.ICraftingLink link) {
        if (role == Role.CONTROLLER) materialOrders.trackConfirmed(link);
    }

    void rememberEnergyOrderPage(Player player, boolean fromCards) {
        if (fromCards) energyOrderFromCards.add(player);
        else energyOrderFromCards.remove(player);
    }

    @Override public void returnToMainMenu(Player player, appeng.menu.ISubMenu menu) {
        if (role == Role.CONTROLLER) {
            if (canAccess(player)) player.openMenu(this);
            else player.closeContainer();
            return;
        }
        boolean cards = energyOrderFromCards.remove(player);
        if (!canConfirmEnergyOrder(player)) return;
        if (cards) player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (id, inventory, ignored) -> new EnergyHubCardMenu(id, inventory, this), getDisplayName()));
        else player.openMenu(this);
    }

    @Override public ItemStack getMainMenuIcon() { return new ItemStack(getBlockState().getBlock()); }
    EnergyHubGeneration generator() { return generation; }
    EnergyHubData energyWallet() { return ownedEnergyData(); }

    private MultiblockDisplayBlockEntity energyUpgradeScreen() {
        if (!formed || energyHub == null || !(level instanceof ServerLevel server)) return null;
        var pos = energyHub.position(EnergyHubFormation.UPGRADE);
        return server.hasChunkAt(pos) && server.getBlockEntity(pos) instanceof MultiblockDisplayBlockEntity upgrade
                && upgrade.role == Role.ENERGY_HUB_UPGRADE && energyHub.equals(upgrade.energyHub) ? upgrade : null;
    }

    MultiblockDisplayBlockEntity energyController() {
        if (role != Role.ENERGY_HUB_UPGRADE || !(level instanceof ServerLevel server)) return null;
        var anchor = energyHub == null ? worldPosition.relative(getBlockState().getValue(MultiblockDisplayBlock.FACING).getClockWise())
                : energyHub.anchor();
        return server.hasChunkAt(anchor) && server.getBlockEntity(anchor) instanceof MultiblockDisplayBlockEntity controller
                && controller.ownedEnergyData() != null ? controller : null;
    }

    void addEnergyCards(java.util.List<ItemStack> stacks) {
        for (var stack : stacks) {
            var existing = installedEnergyCards.stream().filter(s -> ItemStack.isSameItemSameComponents(s, stack)
                    && s.getCount() + stack.getCount() <= s.getMaxStackSize()).findFirst();
            if (existing.isPresent()) existing.get().grow(stack.getCount());
            else installedEnergyCards.add(stack.copy());
        }
        energyStats = EnergyHubUpgrades.stats(installedEnergyCards);
        setChanged();
    }

    ItemStack takeEnergyCard(EnergyHubUpgrades family, boolean half) {
        for (var it = installedEnergyCards.iterator(); it.hasNext();) {
            var stack = it.next();
            if (family.tier(stack) == null) continue;
            int count = half ? Math.ceilDiv(stack.getCount(), 2) : stack.getCount();
            var taken = stack.split(count);
            if (stack.isEmpty()) it.remove();
            energyStats = EnergyHubUpgrades.stats(installedEnergyCards);
            setChanged();
            return taken;
        }
        return ItemStack.EMPTY;
    }

    private EnergyHubData ownedEnergyData() {
        if (role != Role.ENERGY_HUB_CONTROLLER || !(level instanceof ServerLevel server)) return null;
        var owner = energyOwner();
        if (owner == null) return null;
        var data = EnergyHubData.get(server, owner);
        if (!data.owns(server, worldPosition)) data.migrateLegacy(server, worldPosition);
        return data.owns(server, worldPosition) ? data : null;
    }

    private EnergyHubData activeEnergyData() {
        return formed && !isRemoved() && mainNode.isActive() ? ownedEnergyData() : null;
    }

    private boolean updateEnergyBalance() {
        var data = ownedEnergyData();
        long balance = data == null ? 0 : data.stored();
        if (energyBalance == balance) return false;
        energyBalance = balance;
        return true;
    }

    private void tickEnergyHub() {
        if (energyMountRefresh && mainNode.isReady()) {
            energyMountRefresh = false;
            IStorageProvider.requestUpdate(mainNode);
        }
        materialOrders.tick();
        var upgrade = energyUpgradeScreen();
        var wallet = ownedEnergyData();
        if (upgrade != null && wallet != null && level instanceof ServerLevel server)
            generation.tick(server, worldPosition, upgrade.energyUpgradeItems(), energyOrderGrid(), materialOrders,
                    wallet, energyCapacity(), energyStats[0], energyStats[1], energyStacksEnabled(), upgrade.energyAssemblies());
        if (upgrade != null && wallet != null && wallet.stored() > 0 && EnergyHubStorage.available() && mainNode.isActive()) {
            var grid = mainNode.getGrid();
            long now = level.getGameTime();
            if (grid != null && energyPushDue(lastEnergyPush, now, generation.runningCycle(), generation.completedCycle(),
                    EnergyHubGeneration.duration(energyStats[0]))) {
                lastEnergyPush = now;
                energyStorage.push(grid.getStorageService().getInventory(), IActionSource.ofMachine(this));
            }
        }
        long nextGeneration = upgrade == null ? 0 : generation.current();
        boolean connected = mainNode.isActive();
        boolean changed = energyConnected != connected || energyGeneration != nextGeneration;
        energyGeneration = nextGeneration;
        energyConnected = connected;
        if (updateEnergyBalance() || changed) sync();
    }
    public void ejectDisabledStructureUpgrades() {
        if (role == Role.IMMERSIVE_TOWER_CONTROLLER) {
            if (immersiveTowerCards != null) MachineUpgradeRules.eject(this, immersiveTowerCards, 0,
                    immersiveTowerCards.getContainerSize(), MachineUpgradeRules.TOWER);
        } else if (role == Role.PROJECTION_SLOT) {
            if (projectionItems != null) MachineUpgradeRules.eject(this, projectionItems,
                    MysticProjectionMenu.MATERIAL_SLOTS, MysticProjectionMenu.SLOT_COUNT, MachineUpgradeRules.MYSTIC);
        } else if (role == Role.ENERGY_HUB_CONTROLLER) {
            if (installedEnergyCards.removeIf(stack -> {
                if (MachineUpgradeRules.allowed(level, MachineUpgradeRules.ENERGY, stack)) return false;
                MachineUpgradeRules.refund(this, stack);
                return true;
            })) energyStats = EnergyHubUpgrades.stats(installedEnergyCards);
        }
    }

    static boolean energyPushDue(long last, long now, int running, int completed, int nextDuration) {
        if (last == now) return false;
        if (completed > 0 && completed < 20) return true;
        if (running > 0 && running < 20) return false;
        int period = running >= 20 || completed >= 20 ? 20 : Math.min(20, nextDuration);
        return last == Long.MIN_VALUE || now < last || now - last >= period;
    }

    SimpleContainer energyUpgradeItems() {
        if (energyUpgradeItems == null) energyUpgradeItems = generatorInventory(this::setChanged);
        return energyUpgradeItems;
    }

    static SimpleContainer generatorInventory(Runnable dirty) {
        return new SimpleContainer(MysticProjectionMenu.MATERIAL_SLOTS) {
            @Override public int getMaxStackSize(ItemStack stack) { return EnergyHubGenerators.installedStackCapacity(stack); }
            @Override public void setChanged() {
                super.setChanged();
                dirty.run();
            }
        };
    }

    record ProjectionMetrics(int parallel, int durationTicks) {}

    ProjectionMetrics projectionMetrics() {
        int parallel = MysticProjectionMenu.BASE_PARALLEL;
        int duration = MysticProjectionMenu.BASE_TICKS;
        if (formed && formation != null && worldPosition.equals(formation.screen(MysticProjectionFormation.BUILD_ANCHOR))) {
            var pos = formation.screen(MysticProjectionFormation.RIGHT_CONTROLLER);
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof MultiblockDisplayBlockEntity right
                    && right.role == Role.PROJECTION_SLOT && right.formed && formation.equals(right.formation)
                    && right.projectionItems != null) {
                for (int i = MysticProjectionMenu.MATERIAL_SLOTS; i < MysticProjectionMenu.SLOT_COUNT; i++) {
                    var stack = right.projectionItems.getItem(i);
                    if (!MachineUpgradeRules.allowed(level, MachineUpgradeRules.MYSTIC, stack)) continue;
                    var kind = FactoryUpgradeCards.type(stack);
                    if (kind == FactoryUpgradeCards.Kind.AE_SPEED) {
                        parallel *= 2;
                        duration -= MysticProjectionMenu.BASE_TICKS / 10;
                    } else if (kind == FactoryUpgradeCards.Kind.OVERLOAD) {
                        parallel *= 4;
                        duration -= MysticProjectionMenu.BASE_TICKS / 5;
                    }
                }
            }
        }
        return new ProjectionMetrics(parallel, duration);
    }

    SimpleContainer projectionItems() {
        if (projectionItems == null) projectionItems = new SimpleContainer(MysticProjectionMenu.SLOT_COUNT) {
            @Override public boolean canPlaceItem(int index, ItemStack stack) {
                return role == Role.PROJECTION_SLOT && index >= 0 && index < getContainerSize()
                        && (index < MysticProjectionMenu.MATERIAL_SLOTS ? PentacleRequirements.accepts(this, index, stack)
                        : MysticProjectionMenu.isUpgrade(stack) && MachineUpgradeRules.allowed(level, MachineUpgradeRules.MYSTIC, stack));
            }
            @Override public void setItem(int index, ItemStack stack) {
                if (!stack.isEmpty() && !canPlaceItem(index, stack)) return;
                super.setItem(index, index >= MysticProjectionMenu.MATERIAL_SLOTS || PentacleRequirements.center(stack)
                        ? stack.copyWithCount(1) : stack);
            }
            @Override public void setChanged() {
                super.setChanged();
                MultiblockDisplayBlockEntity.this.setChanged();
                invalidateMystic();
            }
        };
        return projectionItems;
    }

    boolean canAccess(Player player) {
        return !isRemoved() && level == player.level() && !player.isSpectator()
                && player.canInteractWithBlock(worldPosition, 4) && level.getBlockEntity(worldPosition) == this;
    }

    void serverTick() {
        if (MachineTime.enter(this) && level instanceof ServerLevel server) {
            long now = server.getGameTime();
            if (energyHubSelected && !EnergyHubOperations.maySelect(this, energySelectionPlayer)) {
                selected = energyHubSelected = projection = false;
                sync();
            }
            if (role == Role.ENERGY_HUB_CONTROLLER && projection && !EnergyHubOperations.mayForm(this)) {
                projection = false;
                sync();
            }
            if (checkDue(now)) {
                if (isImmersiveTowerMember()) {
                    checked(now);
                    if (role == Role.IMMERSIVE_TOWER_CONTROLLER) ImmersiveTowerOperations.refresh(server, this);
                } else if (role == Role.ENERGY_HUB_CONTROLLER || energyHub != null) {
                    checked(now);
                    if (role == Role.ENERGY_HUB_CONTROLLER) EnergyHubOperations.refresh(server, this);
                } else if (role != Role.NONE || formed || !(ImmersiveTowerOperations.refresh(server, this)
                        || EnergyHubOperations.refresh(server, this))) {
                    MysticProjectionOperations.refresh(server, this);
                }
            }
            if (formed) notifyStructureGuide(server, formationOwner());
            if (role == Role.ENERGY_HUB_CONTROLLER) {
                if (dismantleClicks > 0 && now - dismantleAt > 20) dismantleClicks = 0;
                tickEnergyHub();
            }
            if (role == Role.CONTROLLER) {
                if (dismantleClicks > 0 && server.getGameTime() - dismantleAt > 20) dismantleClicks = 0;
                mystic.tick(server);
                materialOrders.tick();
                reportMaterialOrder(server);
                if (server.getGameTime() % 10 == 0) {
                    updateMysticTelemetry();
                    refreshMaterialPatternMissing();
                }
            }
            if (role == Role.IMMERSIVE_TOWER_CONTROLLER) {
                if (dismantleClicks > 0 && now - dismantleAt > 20) dismantleClicks = 0;
                towerProcessor().tick(this, server);
                if (now % 10 == 0) {
                    boolean connected = immersiveTowerGrid() != null;
                    if (clientConnected != connected) { clientConnected = connected; sync(); }
                }
            }
            if (projection && !projectionEnabled()) { projection = false; sync(); }
            tickRitualLight(server);
        }
    }
    void notifyStructureGuide(ServerLevel server, java.util.UUID player) {
        var page = switch (role) {
            case CONTROLLER -> "ae_mystic_projection_platform";
            case ENERGY_HUB_CONTROLLER -> "ae_energy_hub";
            case IMMERSIVE_TOWER_CONTROLLER -> "ae_immersive_tower";
            default -> null;
        };
        if (formed && page != null) com.appliedmoremachines.structure.FirstStructureGuide.formed(server, player, page);
    }

    void tickRitualLight(ServerLevel server) {
        if (displayWallFront == null || effectsDisabled || formation == null || !MysticRitualAnimation.available()) {
            clearRitualLight(true);
            return;
        }
        var frame = RITUAL_TECH_TEST ? MysticRitualAnimation.at(server.getGameTime() - ritualAnimationStart, 1)
                : MysticRitualAnimation.work(server.getGameTime(), mystic.visual(), mystic.visualStart(), mystic.visualEnd(), 1);
        if (!frame.visible()) {
            clearRitualLight(true);
            return;
        }
        var marks = MysticProjectionStructure.definition().markers();
        var center = frame.center(Vec3.atCenterOf(formation.at(marks.magma())), Vec3.atCenterOf(formation.at(marks.whiteWool())));
        ritualLight = ModBlocks.MYSTIC_RITUAL_LIGHT.get().move(server, ritualLight, BlockPos.containing(center));
    }

    private void clearRitualLight(boolean restoreNow) {
        if (ritualLight == null) return;
        if (level instanceof ServerLevel server) ModBlocks.MYSTIC_RITUAL_LIGHT.get().release(server, ritualLight, restoreNow);
        ritualLight = null;
    }

    void dropContents() {
        if (!(level instanceof ServerLevel server)) return;
        if (materialOrders.busy()) materialOrders.cancel();
        if (role == Role.ENERGY_HUB_CONTROLLER) {
            for (var card : installedEnergyCards) Containers.dropItemStack(level, worldPosition.getX() + .5,
                    worldPosition.getY() + .5, worldPosition.getZ() + .5, card);
            installedEnergyCards.clear();
        }
        if (mystic.hasWork()) mystic.drainOnBreak(server);
        if (role == Role.IMMERSIVE_TOWER_CONTROLLER && immersiveTowerCards != null) {
            Containers.dropContents(level, worldPosition, immersiveTowerCards);
            immersiveTowerCards.clearContent();
        }
        if (isPatternScreen()) {
            Containers.dropContents(level, worldPosition, patterns);
            patterns.clear();
            usedPatterns = 0;
        } else if (role == Role.PROJECTION_SLOT && projectionItems != null) {
            Containers.dropContents(level, worldPosition, projectionItems.getItems());
            projectionItems.clearContent();
        } else if (role == Role.ENERGY_HUB_UPGRADE && energyUpgradeItems != null) {
            for (var slot : energyUpgradeItems.getItems()) {
                var stack = slot.copy();
                while (!stack.isEmpty()) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                        stack.split(stack.getMaxStackSize()));
            }
            energyUpgradeItems.clearContent();
        }
    }

    private void patternsChanged() {
        if (role == Role.IMMERSIVE_TOWER_PATTERN) invalidateTowerPatterns(); else invalidateMystic();
        int before = usedPatterns;
        recountPatterns();
        if (before != usedPatterns) sync();
        else setChanged();
    }

    private void recountPatterns() {
        usedPatterns = 0;
        for (var pattern : patterns) if (!pattern.isEmpty()) usedPatterns++;
    }

    private void sync() {
        setChanged();
        if (level instanceof ServerLevel) {
            var state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override public void clearRemoved() {
        super.clearRemoved();
        if (level instanceof ServerLevel server) {
            GridHelper.onFirstTick(this, display -> {
                if (!display.isRemoved() && display.level == server && !display.mainNode.isReady()) {
                    display.mainNode.create(server, display.worldPosition);
                }
            });
        }
    }

    @Override public void setRemoved() {
        clearRitualLight(true);
        detachNode();
        super.setRemoved();
    }

    @Override public void onChunkUnloaded() {
        clearRitualLight(false);
        detachNode();
        super.onChunkUnloaded();
    }

    private void detachNode() {
        materialOrders.resetCalculation();
        if (!mainNode.isReady()) return;
        var saved = new CompoundTag();
        mainNode.saveToNBT(saved);
        mainNode.destroy();
        mainNode = newNode();
        mainNode.loadFromNBT(saved);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        mainNode.saveToNBT(tag);
        tag.putString("DisplayRole", role.name());
        tag.putBoolean("PlatformSelected", selected);
        if (energyHubSelected) tag.putBoolean("EnergyHubSelected", true);
        if (immersiveTowerSelected) tag.putBoolean("ImmersiveTowerSelected", true);
        if (placedBy != null) tag.putUUID("PlacedBy", placedBy);
        if (hubOwner != null) tag.putUUID("EnergyHubOwner", hubOwner);
        if (energySelectionPlayer != null && energyHubSelected) tag.putUUID("EnergySelectionPlayer", energySelectionPlayer);
        if (projection && projectionPlayer != null) tag.putUUID("ProjectionPlayer", projectionPlayer);
        tag.putBoolean("PlatformProjection", projection);
        if (effectsDisabled) tag.putBoolean("PlatformEffectsDisabled", true);
        if (mystic.hasWork()) tag.put("MysticWork", mystic.save());
        if (role == Role.CONTROLLER || role == Role.ENERGY_HUB_CONTROLLER) {
            var orders = new CompoundTag();
            materialOrders.save(orders, registries);
            if (materialOrders.busy() && materialOrderPlayer != null) orders.putUUID("Player", materialOrderPlayer);
            if (!orders.isEmpty()) tag.put("MysticMaterialOrders", orders);
        }
        if (!installedEnergyCards.isEmpty()) {
            var cards = new ListTag();
            for (var card : installedEnergyCards) cards.add(card.save(registries));
            tag.put("EnergyHubInstalledCards", cards);
        }
        if (role == Role.ENERGY_HUB_CONTROLLER) tag.put("EnergyHubGeneration", generation.save(registries));
        if (role == Role.IMMERSIVE_TOWER_CONTROLLER && immersiveTowerCards != null) {
            var cards = new CompoundTag();
            ContainerHelper.saveAllItems(cards, immersiveTowerCards.getItems(), registries);
            tag.put("ImmersiveTowerCards", cards);
        }
        if (isPatternScreen()) ContainerHelper.saveAllItems(tag, patterns, registries);
        if (role == Role.PROJECTION_SLOT && projectionItems != null) {
            var contents = new CompoundTag();
            ContainerHelper.saveAllItems(contents, projectionItems.getItems(), registries);
            tag.put("ProjectionInventory", contents);
        }
        if (role == Role.ENERGY_HUB_UPGRADE && energyUpgradeItems != null) {
            var items = new CompoundTag();
            ContainerHelper.saveAllItems(items, energyUpgradeItems.getItems(), registries);
            tag.put("EnergyUpgradeInventory", items);
        }
        if (role == Role.ENERGY_HUB_UPGRADE && energyAssemblies != 0) tag.putInt("EnergyAssemblies", energyAssemblies);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        mainNode.loadFromNBT(tag);
        role = readRole(tag);
        selected = role == Role.NONE && tag.getBoolean("PlatformSelected");
        energyHubSelected = selected && tag.getBoolean("EnergyHubSelected");
        immersiveTowerSelected = selected && !energyHubSelected && tag.getBoolean("ImmersiveTowerSelected");
        placedBy = tag.hasUUID("PlacedBy") ? tag.getUUID("PlacedBy") : null;
        hubOwner = tag.hasUUID("EnergyHubOwner") ? tag.getUUID("EnergyHubOwner") : null;
        energySelectionPlayer = tag.hasUUID("EnergySelectionPlayer") ? tag.getUUID("EnergySelectionPlayer") : null;
        projection = (selected || role == Role.CONTROLLER || role == Role.ENERGY_HUB_CONTROLLER || role == Role.IMMERSIVE_TOWER_CONTROLLER)
                && tag.getBoolean("PlatformProjection");
        projectionPlayer = tag.hasUUID("ProjectionPlayer") ? tag.getUUID("ProjectionPlayer") : null;
        immersiveTowerCards = null;
        if (role == Role.IMMERSIVE_TOWER_CONTROLLER && tag.contains("ImmersiveTowerCards"))
            ContainerHelper.loadAllItems(tag.getCompound("ImmersiveTowerCards"), towerCards().getItems(), registries);
        mystic.load(tag.getList("MysticWork", Tag.TAG_COMPOUND));
        if (level == null || !level.isClientSide) {
            var orders = tag.getCompound("MysticMaterialOrders");
            materialOrders.load(orders, registries, role == Role.ENERGY_HUB_CONTROLLER);
            materialOrderPlayer = orders.hasUUID("Player") ? orders.getUUID("Player") : null;
        }
        effectsDisabled = tag.getBoolean("PlatformEffectsDisabled");
        formed = false;
        displayWallFront = null;
        assignable = false;
        formation = null;
        energyHub = null;
        immersiveTower = null;
        towerAssignable = false;
        check.reset();
        installedEnergyCards.clear();
        if (role == Role.ENERGY_HUB_CONTROLLER) for (var card : tag.getList("EnergyHubInstalledCards", Tag.TAG_COMPOUND))
            ItemStack.parse(registries, card).ifPresent(installedEnergyCards::add);
        energyStats = EnergyHubUpgrades.stats(installedEnergyCards);
        generation.load(tag.getCompound("EnergyHubGeneration"), registries);
        patterns.clear();
        if (isPatternScreen()) ContainerHelper.loadAllItems(tag, patterns, registries);
        projectionItems = null;
        if (role == Role.PROJECTION_SLOT && tag.contains("ProjectionInventory")) {
            ContainerHelper.loadAllItems(tag.getCompound("ProjectionInventory"), projectionItems().getItems(), registries);
        }
        energyUpgradeItems = null;
        energyAssemblies = role == Role.ENERGY_HUB_UPGRADE ? tag.getInt("EnergyAssemblies") : 0;
        if (role == Role.ENERGY_HUB_UPGRADE && tag.contains("EnergyUpgradeInventory"))
            ContainerHelper.loadAllItems(tag.getCompound("EnergyUpgradeInventory"), energyUpgradeItems().getItems(), registries);
        recountPatterns();
    }

    private static Role readRole(CompoundTag tag) {
        return switch (tag.getString("DisplayRole")) {
            case "CONTROLLER" -> Role.CONTROLLER;
            case "PATTERN" -> Role.PATTERN;
            case "PROJECTION_SLOT" -> Role.PROJECTION_SLOT;
            case "ENERGY_HUB_CONTROLLER" -> Role.ENERGY_HUB_CONTROLLER;
            case "ENERGY_HUB_UPGRADE" -> Role.ENERGY_HUB_UPGRADE;
            case "IMMERSIVE_TOWER_CONTROLLER" -> Role.IMMERSIVE_TOWER_CONTROLLER;
            case "IMMERSIVE_TOWER_PATTERN" -> Role.IMMERSIVE_TOWER_PATTERN;
            default -> Role.NONE;
        };
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putString("DisplayRole", role.name());
        tag.putBoolean("PlatformFormed", formed);
        tag.putBoolean("PlatformAssignable", assignable);
        if (towerAssignable) tag.putBoolean("ImmersiveTowerAssignable", true);
        if (role == Role.IMMERSIVE_TOWER_CONTROLLER) {
            tag.putBoolean("ImmersiveTowerConnected", clientConnected);
            tag.putInt("ImmersiveTowerParallel", towerParallel());
            tag.putInt("ImmersiveTowerDuration", towerDuration());
            if (towerViewRotation != null) tag.putString("ImmersiveTowerRotation", towerViewRotation.name());
        }
        tag.putBoolean("PlatformProjection", projectionEnabled());
        if (energyHubSelected) tag.putBoolean("EnergyHubSelected", true);
        if (immersiveTowerSelected) tag.putBoolean("ImmersiveTowerSelected", true);
        if (role == Role.ENERGY_HUB_CONTROLLER) {
            tag.putLong("EnergyHubBalance", energyBalance);
            tag.putLong("EnergyHubGenerationRate", energyGeneration);
            tag.putBoolean("EnergyHubConnected", energyConnected);
            if (formed) tag.putLong("EnergyHubAnimationStart", energyAnimationStart);
        }
        if (displayWallFront != null) tag.putString("PlatformWallFront", displayWallFront.getSerializedName());
        if (displayWallFront != null) tag.putLong("PlatformRitualStart", ritualAnimationStart);
        tag.putBoolean("PlatformEffectsDisabled", effectsDisabled);
        tag.putInt("UsedPatterns", usedPatterns);
        tag.putLong("MysticIllegal", mysticIllegalSlots);
        if (role == Role.CONTROLLER) {
            if (mystic.visual() != null) tag.putString("MysticRitual", mystic.visual().toString());
            tag.putLong("MysticVisualStart", mystic.visualStart());
            tag.putLong("MysticVisualEnd", mystic.visualEnd());
            tag.putInt("MysticParallel", clientParallel);
            tag.putInt("MysticDuration", clientDuration);
            tag.putBoolean("MysticConnected", clientConnected);
            tag.put("MysticMissing", saveIcons(mystic.missing()));
            tag.put("MysticPatternMissing", saveIcons(materialPatternMissing));
        }
        return tag;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet,
            HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }

    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        role = readRole(tag);
        formed = tag.getBoolean("PlatformFormed");
        var front = Direction.byName(tag.getString("PlatformWallFront"));
        displayWallFront = formed && role == Role.CONTROLLER && front != null && front.getAxis().isHorizontal() ? front : null;
        ritualAnimationStart = tag.getLong("PlatformRitualStart");
        effectsDisabled = tag.getBoolean("PlatformEffectsDisabled");
        assignable = tag.getBoolean("PlatformAssignable");
        projection = tag.getBoolean("PlatformProjection");
        immersiveTowerSelected = tag.getBoolean("ImmersiveTowerSelected");
        towerAssignable = tag.getBoolean("ImmersiveTowerAssignable");
        towerViewRotation = null;
        var rotationName = tag.getString("ImmersiveTowerRotation");
        for (var rotation : net.minecraft.world.level.block.Rotation.values()) if (rotation.name().equals(rotationName)) towerViewRotation = rotation;
        energyHubSelected = tag.getBoolean("EnergyHubSelected");
        energyBalance = Math.clamp(tag.getLong("EnergyHubBalance"), 0, EnergyHubUpgrades.MAX_CAPACITY);
        energyGeneration = Math.max(0, tag.getLong("EnergyHubGenerationRate"));
        energyConnected = tag.getBoolean("EnergyHubConnected");
        energyAnimationStart = tag.getLong("EnergyHubAnimationStart");
        usedPatterns = Math.clamp(tag.getInt("UsedPatterns"), 0, SLOTS);
        mysticIllegalSlots = tag.getLong("MysticIllegal");
        clientRitual = tag.contains("MysticRitual") ? ResourceLocation.tryParse(tag.getString("MysticRitual")) : null;
        clientRitualStart = tag.getLong("MysticVisualStart");
        clientRitualEnd = tag.getLong("MysticVisualEnd");
        clientParallel = Math.max(1, tag.getInt(role == Role.IMMERSIVE_TOWER_CONTROLLER ? "ImmersiveTowerParallel" : "MysticParallel"));
        clientDuration = Math.max(1, tag.getInt(role == Role.IMMERSIVE_TOWER_CONTROLLER ? "ImmersiveTowerDuration" : "MysticDuration"));
        clientConnected = tag.getBoolean(role == Role.IMMERSIVE_TOWER_CONTROLLER ? "ImmersiveTowerConnected" : "MysticConnected");
        clientMissing = loadIcons(tag.getList("MysticMissing", Tag.TAG_COMPOUND));
        materialPatternMissing = loadIcons(tag.getList("MysticPatternMissing", Tag.TAG_COMPOUND));
    }

    private void updateMysticTelemetry() {
        var stats = projectionMetrics();
        int ticks = mystic.activeDuration() > 0 ? mystic.activeDuration() : stats.durationTicks();
        boolean connected = mainNode.isActive();
        if (clientParallel == stats.parallel() && clientDuration == ticks && clientConnected == connected) return;
        clientParallel = stats.parallel(); clientDuration = ticks; clientConnected = connected;
        sync();
    }

    private static ListTag saveIcons(List<ItemStack> stacks) {
        var tag = new ListTag();
        for (var stack : stacks) {
            var row = new CompoundTag();
            row.putString("Item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            row.putInt("Count", stack.getCount());
            tag.add(row);
        }
        return tag;
    }

    private static List<ItemStack> loadIcons(ListTag tag) {
        var stacks = new java.util.ArrayList<ItemStack>();
        for (var entry : tag) {
            var row = (CompoundTag)entry;
            var id = ResourceLocation.tryParse(row.getString("Item"));
            if (id != null) BuiltInRegistries.ITEM.getOptional(id).ifPresent(item -> stacks.add(new ItemStack(item, row.getInt("Count"))));
        }
        return List.copyOf(stacks);
    }

    @Override public Component getCustomName() {
        return switch (role) {
            case CONTROLLER -> Component.translatable("block.ae2mm.mystic_projection_controller");
            case PATTERN -> Component.translatable("block.ae2mm.mystic_projection_pattern");
            case PROJECTION_SLOT -> Component.translatable("gui.ae2mm.mystic_projection.screen_slot");
            case ENERGY_HUB_CONTROLLER -> Component.translatable("gui.ae2mm.energy_hub.title");
            case ENERGY_HUB_UPGRADE -> Component.translatable("gui.ae2mm.energy_hub.upgrade");
            case IMMERSIVE_TOWER_CONTROLLER -> Component.translatable("block.ae2mm.immersive_tower_controller");
            case IMMERSIVE_TOWER_PATTERN -> Component.translatable("block.ae2mm.immersive_tower_pattern");
            case NONE -> null;
        };
    }

    @Override public Component getName() {
        var custom = getCustomName();
        return custom == null ? Component.translatable(getBlockState().getBlock().getDescriptionId()) : custom;
    }

    @Override public Component getDisplayName() { return getName(); }

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        if (!canAccess(player)) return null;
        if (role == Role.ENERGY_HUB_CONTROLLER || role == Role.ENERGY_HUB_UPGRADE)
            return new EnergyHubMenu(id, inventory, role == Role.ENERGY_HUB_UPGRADE, this);
        if (role == Role.IMMERSIVE_TOWER_CONTROLLER) return new ImmersiveTowerMenu(id, inventory, this);
        if (isPatternScreen()) return new FactoryPatternMenu(ModMenus.AE_MYSTIC_PROJECTION_PATTERN.get(), id, inventory, patternInventory, this::mysticIllegalSlots);
        if (role == Role.CONTROLLER || role == Role.PROJECTION_SLOT) {
            return new MysticProjectionMenu(id, inventory, role == Role.PROJECTION_SLOT, this);
        }
        return canOpenSetup() ? new MultiblockDisplayMenu(id, inventory, this) : null;
    }
}
