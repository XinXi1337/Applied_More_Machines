package com.appliedmoremachines;

import com.appliedmoremachines.processing.AltarTransfers;
import com.appliedmoremachines.sieve.SieveChoicesPacket;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import static com.appliedmoremachines.SieveBlockEntity.*;

public final class SieveMenu extends AbstractContainerMenu {
    public static final int PLAYER_START = TOOL + 1, HOTBAR_START = PLAYER_START + 27, UPGRADE_START = HOTBAR_START + 9;
    public static final int DATA_COUNT = 7, MAIN_PAGE = 100, CONFIG_PAGE = 101, SELECT = 102, DIRECT = 103, COMPACT = 104, CHOICE = 256;
    private final boolean hammer;
    private final Container machine;
    private final Inventory inventory;
    private final ContainerData data;
    private boolean configurationOpen, selectorOpen, waitingForChoices;
    private List<ItemStack> choices = List.of();
    private ItemStack selected = ItemStack.EMPTY;

    public SieveMenu(int id, Inventory inventory) { this(id, inventory, new SimpleContainer(SIZE), false); }
    public SieveMenu(int id, Inventory inventory, Container machine) { this(id, inventory, machine, false); }
    public static SieveMenu hammerMenu(int id, Inventory inventory) { return new SieveMenu(id, inventory, new SimpleContainer(SIZE), true); }
    public SieveMenu(int id, Inventory inventory, Container machine, boolean hammer) {
        super((hammer ? ModMenus.AE_HAMMER : ModMenus.AE_SIEVE).get(), id);
        this.hammer = hammer;
        this.machine = machine;
        this.inventory = inventory;
        data = machine instanceof SieveBlockEntity sieve ? sieve.settings() : new SimpleContainerData(DATA_COUNT);
        checkContainerSize(machine, SIZE);
        addDataSlots(data);
        for (int i = 0; i < INPUTS; i++) addSlot(new PageSlot(machine, i, 8 + i % 3 * 18, 17 + i / 3 * 18));
        for (int i = 0; i < 16; i++) addSlot(new PageSlot(machine, OUTPUT + i, 98 + i % 4 * 18, 8 + i / 4 * 18));
        addSlot(new PageSlot(machine, TOOL, 8, 78));
        for (int i = 0; i < 27; i++) addSlot(new PageSlot(inventory, i + 9, 8 + i % 9 * 18, 100 + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new PageSlot(inventory, i, 8 + i * 18, 158));
        for (int i = 0; i < 4; i++) addSlot(new PageSlot(machine, UPGRADE + i, 180, 5 + i * 18));
        machine.startOpen(inventory.player);
    }
    private class PageSlot extends Slot {
        PageSlot(Container container, int i, int x, int y) { super(container, i, x, y); }
        @Override public boolean isActive() { return !configurationOpen && !selectorOpen
                && (container != machine || getContainerSlot() < UPGRADE
                || com.appliedmoremachines.production.MachineUpgradeRules.speedAvailable(inventory.player.level(), upgradeTarget())); }
        @Override public boolean mayPlace(ItemStack stack) {
            return isActive() && (container != machine || (getContainerSlot() < UPGRADE
                    || com.appliedmoremachines.production.MachineUpgradeRules.allowed(inventory.player.level(), upgradeTarget(), stack))
                    && validItem(inventory.player.level(), getContainerSlot(), stack, hammer));
        }
        @Override public boolean mayPickup(Player player) { return isActive(); }
        @Override public int getMaxStackSize() { return container == machine && getContainerSlot() >= TOOL ? 1 : 64; }
    }
    public boolean isHammer() { return hammer; }
    public boolean autoExport() { return data.get(0) != 0; }
    public boolean isOutputSideEnabled(InfusionOutputSide side) { return (data.get(1) & side.mask()) != 0; }
    public float progress() { return data.get(3) > 0 ? Math.clamp((float) data.get(2) / data.get(3), 0F, 1F) : 0F; }
    public boolean compact() { return !hammer && data.get(6) != 0; }
    public boolean direct() { return data.get(4) != 0; }
    public boolean passive() { return data.get(5) != 0; }
    public boolean selectorOpen() { return selectorOpen; }
    public String upgradeTarget() { return hammer ? "ae2mm:ae_hammer" : "ae2mm:ae_sieve"; }
    public List<ItemStack> choices() { return choices; }
    public boolean selected(ItemStack stack) { return ItemStack.isSameItemSameComponents(selected, stack); }
    public void setConfigurationOpen(boolean open) { configurationOpen = open; }
    public void requestSelector() { waitingForChoices = true; }
    public void closeSelector() { selectorOpen = waitingForChoices = false; choices = List.of(); }
    public void receiveChoices(SieveChoicesPacket packet) {
        if (machine instanceof SieveBlockEntity || !waitingForChoices && !selectorOpen) return;
        if (waitingForChoices) choices = List.copyOf(packet.choices());
        waitingForChoices = false;
        selected = packet.selected();
        selectorOpen = true;
    }
    @Override public boolean stillValid(Player player) { return machine.stillValid(player); }
    @Override public void broadcastChanges() {
        if (!autoExport()) configurationOpen = false;
        super.broadcastChanges();
    }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer server) || player.isSpectator() || player.containerMenu != this
                || !stillValid(player) || !(machine instanceof SieveBlockEntity sieve)) return false;
        if (id == MAIN_PAGE) {
            closeSelector(); configurationOpen = false;
        } else if (selectorOpen) {
            int index = id - CHOICE;
            if (id < CHOICE || index >= choices.size() || !getCarried().isEmpty() || !sieve.select(choices.get(index))) return false;
            PacketDistributor.sendToPlayer(server, new SieveChoicesPacket(containerId, List.of(), sieve.passiveChoice()));
        } else if (id == CONFIG_PAGE) {
            if (!autoExport()) return false;
            configurationOpen = true;
        } else if (configurationOpen) {
            var side = InfusionOutputSide.fromButtonId(id);
            if (side == null || !autoExport()) return false;
            data.set(1, data.get(1) ^ side.mask());
        } else if (id == 0) data.set(0, autoExport() ? 0 : 1);
        else if (id == DIRECT) data.set(4, direct() ? 0 : 1);
        else if (id == COMPACT && !hammer) data.set(6, compact() ? 0 : 1);
        else if (id == SELECT && getCarried().isEmpty()) {
            var available = sieve.availableChoices();
            choices = List.copyOf(available.subList(0, Math.min(available.size(), SieveChoicesPacket.MAX_CHOICES)));
            selectorOpen = true;
            PacketDistributor.sendToPlayer(server, new SieveChoicesPacket(containerId, choices, sieve.passiveChoice()));
        } else return false;
        broadcastChanges();
        return true;
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (configurationOpen || selectorOpen || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var original = stack.copy();
        boolean moved;
        if (index < PLAYER_START || index >= UPGRADE_START)
            moved = AltarTransfers.move(stack, slots.subList(PLAYER_START, UPGRADE_START).reversed());
        else if (validTool(hammer, stack)) moved = AltarTransfers.move(stack, slots.subList(TOOL, TOOL + 1));
        else if (com.appliedmoremachines.grower.TimeCrystalGrowerItems.speedSteps(stack) != 0)
            moved = AltarTransfers.move(stack, slots.subList(UPGRADE_START, slots.size()));
        else {
            moved = AltarTransfers.move(stack, slots.subList(0, INPUTS));
            if (!moved) moved = AltarTransfers.move(stack, index < HOTBAR_START
                    ? slots.subList(HOTBAR_START, UPGRADE_START) : slots.subList(PLAYER_START, HOTBAR_START));
        }
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }
    @Override public void clicked(int index, int button, ClickType type, Player player) {
        if (!configurationOpen && !selectorOpen) super.clicked(index, button, type, player);
    }
    @Override public boolean canDragTo(Slot slot) { return slot.isActive() && super.canDragTo(slot); }
    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) { return slot.isActive() && super.canTakeItemForPickAll(stack, slot); }
    @Override public void removed(Player player) { super.removed(player); machine.stopOpen(player); }
}
