package com.appliedmoremachines;

import com.appliedmoremachines.production.*;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import com.appliedmoremachines.factory.FactoryStructure;
import com.appliedmoremachines.factory.FactoryStructures;
import com.appliedmoremachines.factory.FactoryUpgradeFeedback;
import com.appliedmoremachines.factory.FactoryUpgradeOrders;
import com.appliedmoremachines.factory.FactoryUpgrades;
import com.appliedmoremachines.processing.AltarTransfers;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Local upgrade slots and actions shared by the structure. */
public final class FactoryControllerMenu extends AbstractContainerMenu {
    public static final int IMAGE_WIDTH = 176;
    public static final int BASE_HEIGHT = 119;
    public static final int IMAGE_HEIGHT = 204;
    public static final int UPGRADE_X = IMAGE_WIDTH + 4;
    public static final int UPGRADE_Y = 8;
    public static final int SLOT_SPACING = 18;
    public static final int UPGRADE_PANEL_WIDTH = 24;
    public static final int UPGRADE_PANEL_HEIGHT = 44;
    public static final int PLAYER_X = 8;
    public static final int PLAYER_Y = 126;
    public static final int HOTBAR_Y = 184;
    public static final int PLAYER_START = FactoryControllerBlockEntity.CREATIVE_SLOT;
    public static final int PLAYER_END = PLAYER_START + 36;
    public static final int EXTRA_UPGRADE_COUNT = 25;
    public static final int DATA_COUNT = EXTRA_UPGRADE_COUNT + 2;
    public static final int TOGGLE_PROJECTION = 201;
    public static final int PLACE_STRUCTURE = 202;
    public static final int DISMANTLE_STRUCTURE = 203;
    public static final int SELECT_UPGRADE = 210, INSTALL_UPGRADES = 215, ORDER_UPGRADES = 216, CANCEL_UPGRADE_ORDER = 217;

    private final Container controllerInventory;
    private final ContainerData data;
    private final FactoryControllerBlockEntity controller;
    private final Inventory playerInventory;
    private final ContainerData upgradeData = new SimpleContainerData(5);
    private final boolean upgradeController;
    private final Slot creativeSlot;
    private final Slot generalSlot;
    private final List<Slot> sharedUpgradeSlots;
    private final List<Slot> upgradeSidebarSlots;
    private int selection;
    private long lastUpgradeRefresh = Long.MIN_VALUE;
    private List<AEKey> missingUpgradePatterns = List.of();
    private FactoryUpgradeOrders.Attempt upgradeAttempt;
    private FactoryUpgradeFeedback upgradeFeedback;

    public FactoryControllerMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainer(FactoryControllerBlockEntity.UPGRADE_COUNT),
                new SimpleContainerData(DATA_COUNT), null);
    }

    public FactoryControllerMenu(int containerId, Inventory inventory, FactoryControllerBlockEntity controller) {
        this(containerId, inventory, controller, controller.getMenuData(), controller);
    }

    private FactoryControllerMenu(int containerId, Inventory inventory, Container controllerInventory,
            ContainerData data, FactoryControllerBlockEntity controller) {
        super(ModMenus.AE_FACTORY_CONTROLLER.get(), containerId);
        checkContainerSize(controllerInventory, FactoryControllerBlockEntity.UPGRADE_COUNT);
        checkContainerDataCount(data, DATA_COUNT);
        this.controllerInventory = controllerInventory;
        this.data = data;
        this.controller = controller;
        this.playerInventory = inventory;
        upgradeController = controller != null && controller.isUpgradeController();
        for (int index = 0; index < EXTRA_UPGRADE_COUNT; index++) addDataSlot(DataSlot.forContainer(data, index));
        addDataSlots(upgradeData);
        for (int index = EXTRA_UPGRADE_COUNT; index < DATA_COUNT; index++) addDataSlot(DataSlot.forContainer(data, index));
        upgradeData.set(0, upgradeController ? 1 : 0);
        controllerInventory.startOpen(inventory.player);

        for (int slot = 0; slot < PLAYER_START; slot++) addSlot(new SharedUpgradeSlot(slot, slot));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9,
                        PLAYER_X + column * SLOT_SPACING, PLAYER_Y + row * SLOT_SPACING));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, PLAYER_X + column * SLOT_SPACING, HOTBAR_Y));
        }
        if (MultiplicationUpgrade.enabled()) addSlot(new MultiplicationSlot(controllerInventory, 180, 44, () -> !upgradePage(), inventory.player.level(), "ae2mm:ae_factory_controller"));
        creativeSlot = addSlot(new Slot(controllerInventory, FactoryControllerBlockEntity.CREATIVE_SLOT,
                UPGRADE_X, UPGRADE_Y + (PLAYER_START + 1) * SLOT_SPACING) {
            private boolean enabled() {
                return controller == null ? upgradePage() && isFormed() && FactoryUpgradeCards.creativeAvailable(inventory.player.level())
                        : controller.upgradeSlotEnabled(getContainerSlot());
            }
            @Override public boolean isActive() { return enabled() || hasItem(); }
            @Override public boolean mayPickup(Player player) { return isActive(); }
            @Override public boolean mayPlace(ItemStack stack) { return enabled() && FactoryUpgradeCards.isCreativeCard(stack); }
            @Override public int getMaxStackSize() { return 1; }
            @Override public int getMaxStackSize(ItemStack stack) { return 1; }
        });
        generalSlot = addSlot(new SharedUpgradeSlot(FactoryControllerBlockEntity.GENERAL_SLOT, PLAYER_START));
        var ordered = new ArrayList<>(slots.subList(0, PLAYER_START));
        ordered.add(generalSlot);
        sharedUpgradeSlots = List.copyOf(ordered);
        for (Slot slot : slots.subList(PLAYER_END, slots.size())) {
            if (slot instanceof MultiplicationSlot) ordered.add(slot);
        }
        ordered.add(creativeSlot);
        upgradeSidebarSlots = List.copyOf(ordered);
    }

    private final class SharedUpgradeSlot extends Slot {
        SharedUpgradeSlot(int slot, int row) {
            super(controllerInventory, slot, UPGRADE_X, UPGRADE_Y + row * SLOT_SPACING);
        }
        @Override public boolean isActive() { return standardUpgradeSlotEnabled(getContainerSlot()) || hasItem(); }
        @Override public boolean mayPickup(Player player) { return isActive(); }
        @Override public boolean mayPlace(ItemStack stack) {
            return standardUpgradeSlotEnabled(getContainerSlot()) && FactoryUpgradeCards.type(stack) != null
                    && MachineUpgradeRules.allowed(playerInventory.player.level(), MachineUpgradeRules.FACTORY, stack)
                    && (getItem().isEmpty() || ItemStack.isSameItemSameComponents(getItem(), stack))
                    && (controller == null || controller.canPlaceItem(getContainerSlot(), stack));
        }
        @Override public int getMaxStackSize(ItemStack stack) {
            var kind = FactoryUpgradeCards.type(stack);
            return kind == null ? 0 : kind.limit();
        }
    }

    public boolean standardUpgradeSlotEnabled(int slot) {
        return FactoryUpgradeCards.standardSlot(playerInventory.player.level(), upgradePage(), slot);
    }

    public Slot creativeSlot() { return creativeSlot; }
    public Slot generalSlot() { return generalSlot; }
    public boolean isSharedUpgradeSlot(Slot slot) { return slot instanceof SharedUpgradeSlot; }
    public List<Slot> upgradeSidebarSlots() { return upgradeSidebarSlots; }
    public static int selectUpgradeButton(int ordinal) { return ordinal < 5 ? SELECT_UPGRADE + ordinal : 218 + ordinal - 5; }
    public boolean creativeMode() { return data.get(24) != 0; }
    public boolean isFormed() { return data.get(0) != 0; }
    public int parallel() { return data.get(1); }
    public int durationTicks() { return data.get(2); }
    public boolean isAeConnected() { return data.get(3) != 0; }
    public boolean projectionEnabled() { return data.get(4) != 0; }
    public int dismantleClicks() { return data.get(5); }
    public int actionStatus() { return data.get(6); }
    public int actionAmount() { return data.get(7); }
    static int upgradeCountIndex(FactoryUpgradeCards.Kind kind) {
        return switch (kind) {
            case AE_SPEED, OVERLOAD, MEKANISM_SPEED, MEKANISM_STACK -> 8 + kind.ordinal();
            case EMPOWERED_SPEED -> EXTRA_UPGRADE_COUNT;
            case BATCH -> EXTRA_UPGRADE_COUNT + 1;
        };
    }
    public int combinedCount(FactoryUpgradeCards.Kind kind) { return data.get(upgradeCountIndex(kind)); }
    public int progress() { return data.get(12); }
    public int processingState() { return data.get(13); }
    public int illegalPatterns() { return data.get(14); }
    public int queuedTasks() { return (data.get(15) & 0xFFFF) | ((data.get(22) & 0xFFFF) << 16); }
    public int activeTasks() { return (data.get(16) & 0xFFFF) | ((data.get(23) & 0xFFFF) << 16); }
    public int chemicalPaused() { return data.get(17); }
    public boolean upgradePage() { return upgradeData.get(0) != 0; }
    public int selectedUpgrades() { return upgradeData.get(1); }
    void restoreUpgradeSelection(int value) { selection = value & FactoryUpgrades.availableMask(); refreshUpgrades(); }
    public int installedUpgrades() { return upgradeData.get(2); }
    public int readyUpgrades() { return upgradeData.get(3); }
    public boolean canInstallUpgrades() { return (upgradeData.get(4) & 1) != 0; }
    public boolean canOrderUpgrades() { return (upgradeData.get(4) & 2) != 0; }
    public boolean upgradeOrderBusy() { return (upgradeData.get(4) & 4) != 0; }
    public boolean upgradeOrderFailed() { return (upgradeData.get(4) & 8) != 0; }
    public FactoryUpgradeFeedback upgradeFeedback() { return upgradeFeedback; }

    public void receiveUpgradeFeedback(FactoryUpgradeFeedback feedback) { upgradeFeedback = feedback; }

    private void clearUpgradeFeedback() {
        missingUpgradePatterns = List.of();
        upgradeAttempt = null;
    }

    private void syncUpgradeFeedback() {
        boolean missingPatterns = !missingUpgradePatterns.isEmpty();
        List<AEKey> materials = missingPatterns ? missingUpgradePatterns
                : upgradeAttempt == null ? List.of() : upgradeAttempt.missingIngredients();
        if (upgradeFeedback == null && materials.isEmpty()) return;
        var next = new FactoryUpgradeFeedback(containerId, missingPatterns, materials);
        if (!next.equals(upgradeFeedback) && playerInventory.player instanceof ServerPlayer server && server.containerMenu == this) {
            upgradeFeedback = next;
            PacketDistributor.sendToPlayer(server, next);
        }
    }

    private void refreshUpgrades() {
        var orders = controller.upgradeOrders();
        int flags = (orders.busy() ? 4 : 0) | (orders.failed() ? 8 : 0);
        int installed = 0, ready = 0;
        if (controller.isUpgradeController()) {
            var view = FactoryStructures.view(controller.getLevel());
            var formation = controller.formation();
            installed = FactoryStructure.definition().installedUpgrades(view, formation);
            if ((selection & installed) != 0) clearUpgradeFeedback();
            selection &= ~installed;
            if (selection != 0) {
                boolean creative = playerInventory.player.getAbilities().instabuild;
                var grid = creative ? null : controller.upgradeGrid();
                var sources = creative ? null : new FactoryUpgrades.MaterialSources(
                        grid == null ? null : grid.getStorageService().getInventory(), playerInventory,
                        IActionSource.ofPlayer(playerInventory.player, controller));
                for (var upgrade : FactoryStructure.Upgrade.values()) if ((selection & upgrade.bit()) != 0) {
                    var part = FactoryUpgrades.plan(view, formation, upgrade.bit());
                    if (part != null && (creative || sources.fund(part).missing().isEmpty())) ready |= upgrade.bit();
                }
                var plan = FactoryUpgrades.plan(view, formation, selection);
                if (plan != null) {
                    if (creative || sources.fund(plan).missing().isEmpty()) flags |= 1;
                    else if (grid != null && !orders.busy()) flags |= 2;
                }
            }
        }
        upgradeData.set(1, selection);
        upgradeData.set(2, installed);
        upgradeData.set(3, ready);
        upgradeData.set(4, flags);
    }

    @Override public void broadcastChanges() {
        if (upgradeController) {
            long now = playerInventory.player.level().getGameTime();
            if (lastUpgradeRefresh == Long.MIN_VALUE || now - lastUpgradeRefresh >= 5) {
                lastUpgradeRefresh = now;
                refreshUpgrades();
            }
        }
        super.broadcastChanges();
        if (upgradeController) syncUpgradeFeedback();
    }
    public java.util.List<appeng.api.stacks.GenericStack> taskDisplay() {
        if (controller != null) return controller.taskDisplay();
        var entity = playerInventory.player.level().getBlockEntity(controllerPosition());
        return entity instanceof FactoryControllerBlockEntity factory ? factory.taskDisplay() : java.util.List.of();
    }
    public net.minecraft.core.BlockPos controllerPosition() {
        if (controller != null) return controller.getBlockPos();
        long position = 0;
        for (int index = 0; index < 4; index++) position |= ((long) data.get(18 + index) & 65535) << (index * 16);
        return net.minecraft.core.BlockPos.of(position);
    }

    @Override public boolean stillValid(Player player) {
        return controller == null || controller.stillValid(player);
    }

    @Override public boolean clickMenuButton(Player player, int buttonId) {
        if (player.level().isClientSide || controller == null || player.isSpectator()
                || player.containerMenu != this || !stillValid(player)) {
            return false;
        }
        if (upgradeController) {
            if (!getCarried().isEmpty() || !player.level().mayInteract(player, controller.getBlockPos())) return false;
            if (buttonId == CANCEL_UPGRADE_ORDER && controller.upgradeOrders().busy()) {
                controller.upgradeOrders().cancel();
                clearUpgradeFeedback();
            } else {
                if (!controller.isUpgradeController()) return false;
                refreshUpgrades();
                int upgradeIndex = buttonId >= 218 ? buttonId - 218 + 5 : buttonId >= SELECT_UPGRADE && buttonId < INSTALL_UPGRADES ? buttonId - SELECT_UPGRADE : -1;
                if (upgradeIndex >= 0 && upgradeIndex < FactoryStructure.Upgrade.values().length) {
                    var upgrade = FactoryStructure.Upgrade.values()[upgradeIndex];
                    if ((installedUpgrades() & upgrade.bit()) != 0 || !FactoryStructure.definition().upgradeAvailable(upgrade)) return false;
                    selection ^= upgrade.bit();
                    clearUpgradeFeedback();
                } else if (buttonId == INSTALL_UPGRADES && canInstallUpgrades()) {
                    if (FactoryOperations.installUpgrades(controller, player, selection)) {
                        selection = 0;
                        clearUpgradeFeedback();
                    }
                } else if (buttonId == ORDER_UPGRADES && canOrderUpgrades()) {
                    var grid = controller.upgradeGrid();
                    var plan = FactoryUpgrades.plan(FactoryStructures.view(player.level()), controller.formation(), selection);
                    if (grid == null || plan == null) return false;
                    var source = IActionSource.ofPlayer(player, controller);
                    var shortage = new FactoryUpgrades.MaterialSources(grid.getStorageService().getInventory(), playerInventory, source)
                            .fund(plan).missing();
                    if (shortage.isEmpty()) return false;
                    clearUpgradeFeedback();
                    if (!(player instanceof ServerPlayer server)) return false;
                    if (EnergyHubCrafting.open(controller, server, shortage)) {
                        controller.rememberUpgradeSelection(player, selection);
                        return true;
                    }
                } else return false;
            }
            refreshUpgrades();
        } else if (buttonId == TOGGLE_PROJECTION) {
            controller.toggleProjection();
        } else if (buttonId == PLACE_STRUCTURE) {
            FactoryOperations.place(controller, player);
        } else if (buttonId == DISMANTLE_STRUCTURE) {
            controller.recordDismantleClick(player);
        } else {
            return false;
        }
        broadcastChanges();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        ItemStack multiplicationMove = upgradePage() ? null : MultiplicationMenus.quickMove(this, player, index);
        if (multiplicationMove != null) return multiplicationMove;
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < PLAYER_START || slot == creativeSlot || slot == generalSlot) {
            if (!moveItemStackTo(stack, PLAYER_START, PLAYER_END, true)) return ItemStack.EMPTY;
        } else if (FactoryUpgradeCards.isCreativeCard(stack)
                && moveItemStackTo(stack, creativeSlot.index, creativeSlot.index + 1, false)) {
            // Leave any excess in the player's slot.
        } else if (FactoryUpgradeCards.type(stack) != null
                && AltarTransfers.move(stack, sharedUpgradeSlots)) {
            // The remainder stays in the player inventory.
        } else if (index < PLAYER_END - 9) {
            if (!moveItemStackTo(stack, PLAYER_END - 9, PLAYER_END, false)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, PLAYER_START, PLAYER_END - 9, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }

    /** Vanilla skips mayPlace for occupied slots, which would bypass controller-wide type limits. */
    @Override
    protected boolean moveItemStackTo(ItemStack stack, int start, int end, boolean reverse) {
        int before = stack.getCount();
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int step = 0; step < end - start && !stack.isEmpty(); step++) {
                Slot target = slots.get(reverse ? end - 1 - step : start + step);
                if (!target.mayPlace(stack)) continue;
                ItemStack existing = target.getItem();
                if (pass == 0 && (existing.isEmpty()
                        || !ItemStack.isSameItemSameComponents(existing, stack))) continue;
                if (pass == 1 && !existing.isEmpty()) continue;
                int count = Math.max(0, Math.min(stack.getCount(),
                        target.getMaxStackSize(stack) - existing.getCount()));
                if (count <= 0) continue;
                target.setByPlayer(stack.copyWithCount(existing.getCount() + count));
                stack.shrink(count);
            }
        }
        return before != stack.getCount();
    }

    @Override public void removed(Player player) {
        super.removed(player);
        controllerInventory.stopOpen(player);
    }
}
