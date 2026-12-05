package com.appliedmoremachines;

import appeng.api.networking.security.IActionSource;
import com.appliedmoremachines.factory.FactoryUpgrades;
import com.appliedmoremachines.structure.StructureUnlocks;
import com.appliedmoremachines.structure.StructureUnlocks.Structure;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;

public final class MultiblockDisplayMenu extends AbstractContainerMenu {
    public static final int SELECT_PLATFORM = 0;
    public static final int TOGGLE_PROJECTION = 1;
    public static final int PLACE_PLATFORM = 2;
    public static final int SELECT_ENERGY_HUB = 3;
    public static final int TOGGLE_ENERGY_PROJECTION = 4;
    public static final int PLACE_ENERGY_HUB = 5;

    public static final int SELECT_IMMERSIVE_TOWER = 6;
    public static final int TOGGLE_IMMERSIVE_TOWER_PROJECTION = 7;
    public static final int PLACE_IMMERSIVE_TOWER = 8;

    public static final int UNLOCK_PLATFORM = 9, UNLOCK_ENERGY_HUB = 10, UNLOCK_IMMERSIVE_TOWER = 11;

    private final MultiblockDisplayBlockEntity display;
    private final Player viewer;
    private final DataSlot flags = DataSlot.standalone();

    public MultiblockDisplayMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public MultiblockDisplayMenu(int id, Inventory inventory, MultiblockDisplayBlockEntity display) {
        super(ModMenus.AE_MULTIBLOCK_DISPLAY.get(), id);
        this.display = display;
        viewer = inventory.player;
        addDataSlot(flags);
        updateFlags();
    }

    @Override public boolean stillValid(Player player) {
        return display == null ? player.level().isClientSide
                : display.canOpenSetup() && display.canAccess(player);
    }

    public boolean selected() { return (flags.get() & 1) != 0; }
    public boolean projectionEnabled() { return (flags.get() & 2) != 0; }
    public boolean energyHubSelected() { return (flags.get() & 4) != 0; }
    public boolean immersiveTowerSelected() { return (flags.get() & 64) != 0; }
    public boolean platformAvailable() { return (flags.get() & 16) != 0; }
    public boolean setupReady() { return (flags.get() & 32) != 0; }
    public boolean energyHubLocked() { return (flags.get() & 8) != 0; }

    public boolean requiresUnlock(Structure structure) { return (flags.get() & (128 << structure.ordinal())) != 0; }
    public boolean ownerLocked(Structure structure) { return (flags.get() & (1024 << structure.ordinal())) != 0; }

    private boolean unlock(Player player, Structure structure) {
        if (!(player.level() instanceof ServerLevel level) || !player.getAbilities().mayBuild
                || StructureUnlocks.allowed(level, player.getUUID(), structure)) return false;
        var grid = display.immersiveTowerGrid();
        var storage = grid == null ? null : grid.getStorageService().getInventory();
        var source = IActionSource.ofPlayer(player);
        var required = StructureUnlocks.price(level, structure);
        if (required.isEmpty()) return false;
        var funding = new FactoryUpgrades.MaterialSources(storage, storage == null ? player.getInventory() : null, source).fund(required);
        if (!funding.missing().isEmpty()) {
            player.displayClientMessage(StructureUnlocks.missing(funding.missing()),false);
            return false;
        }
        boolean paid = FactoryOperations.placeFunded(player,storage,source,funding,
                () -> StructureUnlocks.grant(level,player.getUUID(),structure));
        if (paid) player.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.ae2mm.structure_unlock.success")
                .withStyle(net.minecraft.ChatFormatting.GREEN),false);
        else player.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.ae2mm.structure_unlock.failed")
                .withStyle(net.minecraft.ChatFormatting.RED),false);
        return paid;
    }

    private void updateFlags() {
        if (display == null || !(viewer.level() instanceof ServerLevel level)) return;
        int gates = 0;
        for (var structure : Structure.values()) {
            if (!StructureUnlocks.allowed(level, viewer.getUUID(), structure)) gates |= 128 << structure.ordinal();
            else if (display.formationOwner() != null && !StructureUnlocks.allowed(level, display.formationOwner(), structure))
                gates |= 1024 << structure.ordinal();
        }
        boolean locked = !EnergyHubOperations.maySelect(display, viewer.getUUID());
        boolean platform = com.appliedmoremachines.occultism.OccultismRecipes.loaded();
        boolean selected = display.selected() && (display.energyHubSelected() ? !locked && display.hasEnergySelection(viewer)
                : display.immersiveTowerSelected() || platform);
        flags.set((selected ? 1 : 0) | (display.projectionEnabled() ? 2 : 0)
                | (selected && display.energyHubSelected() ? 4 : 0) | (locked ? 8 : 0) | (platform ? 16 : 0) | 32
                | (selected && display.immersiveTowerSelected() ? 64 : 0) | gates);
    }

    @Override public void broadcastChanges() {
        updateFlags();
        super.broadcastChanges();
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (display == null || player.level().isClientSide || player.containerMenu != this || !stillValid(player)
                || !player.level().mayInteract(player, display.getBlockPos())) return false;
        if (button >= UNLOCK_PLATFORM && button <= UNLOCK_IMMERSIVE_TOWER) {
            if (button == UNLOCK_PLATFORM && !platformAvailable()) return false;
            boolean paid = unlock(player, switch (button) { case UNLOCK_PLATFORM -> Structure.MYSTIC;
                case UNLOCK_ENERGY_HUB -> Structure.ENERGY; default -> Structure.TOWER; });
            broadcastChanges();
            return paid;
        }
        Structure structure = button >= SELECT_IMMERSIVE_TOWER ? Structure.TOWER
                : button >= SELECT_ENERGY_HUB ? Structure.ENERGY : Structure.MYSTIC;
        if (!display.mayUseStructure(player, structure)) return false;
        if (button >= SELECT_PLATFORM && button <= PLACE_PLATFORM && !platformAvailable()) return false;
        if (button >= SELECT_ENERGY_HUB && button <= PLACE_ENERGY_HUB && !EnergyHubOperations.maySelect(display, player.getUUID())) return false;
        if (button == SELECT_IMMERSIVE_TOWER) {
            display.toggleImmersiveTowerSelected();
        } else if (button == SELECT_PLATFORM || button == SELECT_ENERGY_HUB) {
            if (!display.toggleSelected(button == SELECT_ENERGY_HUB, player.getUUID())) return false;
        } else {
            if (!display.selected() || display.energyHubSelected() && !display.hasEnergySelection(player)) return false;
            int selectedAction = display.immersiveTowerSelected() ? SELECT_IMMERSIVE_TOWER
                    : display.energyHubSelected() ? SELECT_ENERGY_HUB : SELECT_PLATFORM;
            if (button == selectedAction + 1) {
                display.toggleProjection(player.getUUID());
            } else if (button == selectedAction + 2) {
                try {
                    switch (selectedAction) {
                        case SELECT_IMMERSIVE_TOWER -> ImmersiveTowerOperations.place(display, player);
                        case SELECT_ENERGY_HUB -> EnergyHubOperations.place(display, player);
                        default -> MysticProjectionOperations.place(display, player);
                    }
                } finally {
                    player.closeContainer();
                }
                return true;
            } else return false;
        }
        broadcastChanges();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
