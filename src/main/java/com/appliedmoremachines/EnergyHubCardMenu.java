package com.appliedmoremachines;

import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import com.appliedmoremachines.factory.FactoryUpgradeOrders;
import com.appliedmoremachines.factory.FactoryUpgrades;
import com.appliedmoremachines.power.EnergyHubCardFeedback;
import com.appliedmoremachines.power.EnergyHubUpgrades;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

public final class EnergyHubCardMenu extends AbstractContainerMenu {
    public static final int VIEW = 0, ORDER = 1, BACK = 2, SELECT = 16, INSTALL = 32;
    public static final int TAKE_ALL = 64, TAKE_HALF = 80;
    public static final int PLACE_STACK = 3, PLACE_ONE = 4;
    private static final int FAMILIES = EnergyHubUpgrades.ALL.size();
    private final MultiblockDisplayBlockEntity display;
    private final Player viewer;
    private final int[] data = new int[3 + 4 * FAMILIES];
    private final java.util.ArrayDeque<Integer> selectionHistory = new java.util.ArrayDeque<>();
    private FactoryUpgradeOrders.Attempt attempt;
    private List<Component> feedback = List.of();
    private long successUntil;

    public EnergyHubCardMenu(int id, Inventory inventory, MultiblockDisplayBlockEntity display) {
        super(ModMenus.AE_ENERGY_HUB_CARDS.get(), id);
        this.display = display;
        viewer = inventory.player;
        addDataSlots(new ContainerData() {
            @Override public int get(int i) { return data[i]; }
            @Override public void set(int i, int value) { data[i] = value; }
            @Override public int getCount() { return data.length; }
        });
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, 9 + i, 8 + i % 9 * 18, 100 + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, 8 + i * 18, 157));
        syncState();
    }

    public boolean viewing() { return data[0] != 0; }
    public boolean selected(EnergyHubUpgrades family) { return (data[1] & (1 << family.ordinal())) != 0; }
    public int latest() { return data[2] - 1; }
    public int level(EnergyHubUpgrades family) { return data[3 + family.ordinal()]; }
    public int installed(EnergyHubUpgrades family) { return data[3 + FAMILIES + family.ordinal()]; }
    public ItemStack displayedCard(EnergyHubUpgrades family) {
        int count = installed(family);
        if (count > 0) {
            int index = 3 + 2 * FAMILIES + 2 * family.ordinal();
            int itemId = (data[index] & 65535) | (data[index + 1] & 65535) << 16;
            var item = BuiltInRegistries.ITEM.byId(itemId);
            return item == null ? ItemStack.EMPTY : new ItemStack(item, count);
        }
        var tiers = family.available();
        return !viewing() || tiers.isEmpty() ? ItemStack.EMPTY : new ItemStack(tiers.getLast().items().getFirst());
    }
    public void receive(List<Component> lines, boolean success) {
        feedback = List.copyOf(lines);
        successUntil = success ? System.nanoTime() + 1_000_000_000L : 0;
    }

    public List<Component> feedback() {
        return successUntil != 0 && System.nanoTime() - successUntil >= 0 ? List.of() : feedback;
    }

    private void send(Player player, List<Component> lines, boolean success) {
        if (player instanceof ServerPlayer serverPlayer)
            PacketDistributor.sendToPlayer(serverPlayer, new EnergyHubCardFeedback(containerId, lines, success));
        else receive(lines, success);
    }

    private void status(Player player, String key, Object... args) {
        send(player, List.of(Component.translatable("gui.ae2mm.energy_hub.cards." + key, args)), false);
    }

    private MultiblockDisplayBlockEntity controller() { return display == null ? null : display.energyController(); }

    private void syncState() {
        if (display == null) return;
        var controller = controller();
        var cards = controller == null ? List.<ItemStack>of() : controller.installedEnergyCards();
        for (var family : EnergyHubUpgrades.ALL) {
            var locked = family.installedTier(cards);
            int index = 3 + family.ordinal();
            data[index] = locked == null ? 0 : locked.level();
            data[index + FAMILIES] = family.installedCount(cards);
            int itemIndex = 3 + 2 * FAMILIES + 2 * family.ordinal();
            int itemId = cards.stream().filter(stack -> family.tier(stack) == locked && locked != null)
                    .findFirst().map(stack -> BuiltInRegistries.ITEM.getId(stack.getItem())).orElse(0);
            data[itemIndex] = itemId & 65535;
            data[itemIndex + 1] = itemId >>> 16;
        }
    }

    @Override public void broadcastChanges() {
        syncState();
        if (attempt != null) {
            if (attempt.submitted()) {
                send(viewer, List.of(Component.translatable("gui.ae2mm.energy_hub.cards.success")), true);
                attempt = null;
            } else if (attempt.done()) {
                if (attempt.missingAmounts().isEmpty()) status(viewer, "failed");
                else send(viewer, attempt.missingAmounts().entrySet().stream().limit(128)
                        .map(e -> (Component)Component.translatable("gui.ae2mm.energy_hub.cards.missing",
                                e.getKey().getDisplayName(), e.getValue())).toList(), false);
                attempt = null;
            }
        }
        super.broadcastChanges();
    }

    @Override public boolean stillValid(Player player) {
        return display == null ? player.level().isClientSide : display.canAccess(player)
                && display.role() == MultiblockDisplayBlockEntity.Role.ENERGY_HUB_UPGRADE;
    }

    @Override public boolean clickMenuButton(Player player, int action) {
        if (display == null || player.containerMenu != this || !(player.level() instanceof ServerLevel level)
                || !stillValid(player) || !level.mayInteract(player, display.getBlockPos())) return false;
        if (action == PLACE_STACK || action == PLACE_ONE) {
            if (viewing() || !player.getAbilities().mayBuild || !installCarried(action == PLACE_ONE)) return false;
            broadcastChanges();
            return true;
        }
        if (!getCarried().isEmpty()) return false;
        if (action == BACK) {
            player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new EnergyHubMenu(id, inventory, true, display), display.getDisplayName()));
            return true;
        }
        if (action == VIEW) {
            data[0] ^= 1;
            if (!viewing()) {
                selectionHistory.clear();
                data[1] = data[2] = 0;
            }
            send(player, List.of(), false);
        }
        else if (!viewing()) {
            int family = action >= TAKE_HALF ? action - TAKE_HALF : action - TAKE_ALL;
            if (family < 0 || family >= FAMILIES || !player.getAbilities().mayBuild) return false;
            var hub = controller();
            if (hub == null) return false;
            var stack = hub.takeEnergyCard(EnergyHubUpgrades.ALL.get(family), action >= TAKE_HALF);
            if (stack.isEmpty()) return false;
            setCarried(stack);
        }
        else if (action == ORDER) order(player);
        else if (action >= SELECT && action < SELECT + FAMILIES) {
            int index = action - SELECT;
            if (EnergyHubUpgrades.ALL.get(index).available().isEmpty()) return false;
            data[1] ^= 1 << index;
            if ((data[1] & (1 << index)) != 0) selectionHistory.addLast(index);
            else selectionHistory.removeLastOccurrence(index);
            data[2] = selectionHistory.isEmpty() ? 0 : selectionHistory.getLast() + 1;
            send(player, List.of(), false);
        } else if (action >= INSTALL && action < INSTALL + FAMILIES) {
            if (!player.getAbilities().mayBuild) return false;
            install(player, EnergyHubUpgrades.ALL.get(action - INSTALL));
        } else return false;
        broadcastChanges();
        return true;
    }

    private boolean installCarried(boolean single) {
        var stack = getCarried();
        int installed = installHeld(stack, single);
        if (installed == 0) return false;
        setCarried(stack.copyWithCount(stack.getCount() - installed));
        return true;
    }

    private int installHeld(ItemStack stack, boolean single) {
        var family = EnergyHubUpgrades.ALL.stream().filter(f -> f.tier(stack) != null).findFirst().orElse(null);
        var hub = controller();
        if (hub == null || family == null) return 0;
        var cards = hub.installedEnergyCards();
        var locked = family.installedTier(cards);
        if (locked != null && locked != family.tier(stack)) return 0;
        int room = family.limit() - family.installedCount(cards);
        int installed = Math.min(room, single ? 1 : stack.getCount());
        if (installed > 0) hub.addEnergyCards(List.of(stack.copyWithCount(installed)));
        return installed;
    }

    private void install(Player player, EnergyHubUpgrades family) {
        var hub = controller();
        if (hub == null || !hub.formed()) { status(player, "inactive"); return; }
        var locked = family.installedTier(hub.installedEnergyCards());
        int room = family.limit() - family.installedCount(hub.installedEnergyCards());
        if (room <= 0) return;
        var grid = hub.energyOrderGrid();
        var storage = grid == null ? null : grid.getStorageService().getInventory();
        var source = IActionSource.ofPlayer(player);
        var sources = new FactoryUpgrades.MaterialSources(storage, player.getInventory(), source);
        for (var tier : eligibleTiers(family, locked)) for (var item : tier.items()) {
            var key = AEItemKey.of(item);
            var funding = sources.fund(Map.of(key, (long)room));
            if (funding.missing().getOrDefault(key, 0L) >= room) continue;
            var paid = new ArrayList<ItemStack>();
            funding.network().forEach((k, n) -> {
                for (long left = n; left > 0;) {
                    int count = (int)Math.min(left, k.getReadOnlyStack().getMaxStackSize());
                    paid.add(k.toStack(count));
                    left -= count;
                }
            });
            funding.player().forEach(take -> paid.add(take.stack()));
            if (FactoryOperations.placeFunded(player, storage, source, funding, () -> {
                if (controller() != hub || family.installedTier(hub.installedEnergyCards()) != locked
                        || family.limit() - family.installedCount(hub.installedEnergyCards()) != room) return false;
                hub.addEnergyCards(paid);
                return true;
            })) send(player, List.of(), false);
            else status(player, "failed");
            return;
        }
        status(player, "no_cards");
    }

    private static List<EnergyHubUpgrades.Tier> eligibleTiers(EnergyHubUpgrades family, EnergyHubUpgrades.Tier locked) {
        return locked == null ? family.available().reversed() : List.of(locked);
    }

    private void order(Player player) {
        var hub = controller();
        var grid = hub == null ? null : hub.energyOrderGrid();
        if (hub == null || grid == null) { status(player, "inactive"); return; }
        if (hub.energyOrders().busy()) { status(player, "busy"); return; }
        if (data[1] == 0 || !player.getAbilities().mayBuild) return;
        var storage = grid.getStorageService().getInventory();
        var source = IActionSource.ofPlayer(player, hub.energyOrders());
        var sources = new FactoryUpgrades.MaterialSources(storage, player.getInventory(), source);
        var required = new LinkedHashMap<AEItemKey, Long>();
        var missing = new ArrayList<AEItemKey>();
        var crafting = grid.getCraftingService();
        for (var family : EnergyHubUpgrades.ALL) {
            if (!selected(family)) continue;
            var cards = hub.installedEnergyCards();
            int remaining = family.limit() - family.installedCount(cards);
            if (remaining <= 0) continue;
            AEItemKey unresolved = null;
            boolean resolved = false;
            for (var tier : eligibleTiers(family, family.installedTier(cards))) {
                var keys = tier.items().stream().map(AEItemKey::of).toList();
                if (keys.isEmpty()) continue;
                if (unresolved == null) unresolved = keys.getFirst();
                var shortages = new LinkedHashMap<AEItemKey, Long>();
                for (var key : keys)
                    shortages.put(key, sources.fund(Map.of(key, (long)remaining)).missing().getOrDefault(key, 0L));
                if (shortages.containsValue(0L)) { resolved = true; break; }
                var choice = shortages.entrySet().stream().filter(e -> crafting.isCraftable(e.getKey()))
                        .min(Map.Entry.comparingByValue()).orElse(null);
                if (choice != null) {
                    required.put(choice.getKey(), choice.getValue());
                    resolved = true;
                    break;
                }
            }
            if (!resolved && unresolved != null) missing.add(unresolved);
        }
        if (!missing.isEmpty()) {
            send(player, missing.stream().map(key -> (Component)Component.translatable("gui.ae2mm.energy_hub.cards.pattern", key.getDisplayName())).toList(), false);
            return;
        }
        if (required.isEmpty()) { status(player, "enough"); return; }
        var next = new FactoryUpgradeOrders.Attempt(true);
        if (hub.energyOrders().start(grid, required, source, next)) {
            attempt = next;
            status(player, "planning");
        } else status(player, "failed");
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = getSlot(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var before = stack.copy();
        if (!viewing() && EnergyHubUpgrades.ALL.stream().anyMatch(family -> family.tier(stack) != null)) {
            if (display == null || player.containerMenu != this || !stillValid(player) || !player.getAbilities().mayBuild
                    || !getCarried().isEmpty() || !player.level().mayInteract(player, display.getBlockPos())) return ItemStack.EMPTY;
            int installed = installHeld(stack, false);
            if (installed == 0) return ItemStack.EMPTY;
            var remainder = stack.copyWithCount(stack.getCount() - installed);
            slot.setByPlayer(remainder);
            broadcastChanges();
            // Returning empty prevents vanilla from repeat-calling quickMoveStack in this click.
            return ItemStack.EMPTY;
        }
        if (!(index < 27 ? moveItemStackTo(stack, 27, 36, false) : moveItemStackTo(stack, 0, 27, false))) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        slot.onTake(player, stack);
        return before;
    }
}
