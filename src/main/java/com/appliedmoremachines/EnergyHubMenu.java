package com.appliedmoremachines;

import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import com.appliedmoremachines.factory.FactoryUpgrades;
import com.appliedmoremachines.power.EnergyHubCardFeedback;
import com.appliedmoremachines.power.EnergyHubDyson;
import com.appliedmoremachines.power.EnergyHubGenerators;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

public final class EnergyHubMenu extends AbstractContainerMenu {
    public static final int PROJECT = 0, PLACE = 1, DISMANTLE = 2;
    public static final int CARDS = 3;
    public static final int VIEW = 4, ORDER = 5, PASSIVE = 6, SELECT_GENERATOR = 16, INSTALL_GENERATOR = 32;
    public static final int NORMAL = 0, CATALOG = 1, FEEDING = 2;
    private static final int GENERATOR_COUNT = EnergyHubGenerators.ALL.size();
    private static final int OLD_GENERATOR_COUNT = 16;
    private static final int SELECT_DYSON = 48, INSTALL_DYSON = 50;
    private static final int SELECT_ASSEMBLY = 52, INSTALL_ASSEMBLY = 55;
    private static final int UPPER_SELECTION = 3 + GENERATOR_COUNT;
    private static final int DYSON_DATA = UPPER_SELECTION + 1;
    private final boolean upgrade;
    private final MultiblockDisplayBlockEntity display;
    private final DataSlot flags = DataSlot.standalone();
    private final DataSlot dismantle = DataSlot.standalone();
    private final int[] energy = new int[11];
    private final int[] generators = new int[DYSON_DATA + 10];
    private final int[] generatorSlots = new int[GENERATOR_COUNT];
    private final ArrayDeque<Integer> selection = new ArrayDeque<>();
    private final Player viewer;
    private List<Component> messages = List.of();
    private long expires, highlightedUntil;
    private int highlighted = -1;
    private List<Component> shownFuel = List.of();

    public EnergyHubMenu(int id, Inventory inventory, boolean upgrade, MultiblockDisplayBlockEntity display) {
        super(upgrade ? ModMenus.AE_ENERGY_HUB_UPGRADE.get() : ModMenus.AE_ENERGY_HUB_CONTROLLER.get(), id);
        this.upgrade = upgrade;
        this.display = display;
        viewer = inventory.player;
        addDataSlot(flags);
        addDataSlot(dismantle);
        if (!upgrade) addDataSlots(new ContainerData() {
            @Override public int get(int i) { return energy[i]; }
            @Override public void set(int i, int value) { energy[i] = value; }
            @Override public int getCount() { return energy.length; }
        });
        if (upgrade) {
            addDataSlots(new ContainerData() {
                @Override public int get(int i) { return generators[i]; }
                @Override public void set(int i, int value) { generators[i] = value; }
                @Override public int getCount() { return generators.length; }
            });
            var storage = display == null ? MultiblockDisplayBlockEntity.generatorInventory(() -> {}) : display.energyUpgradeItems();
            var order = new java.util.ArrayList<Integer>();
            for (var family : EnergyHubGenerators.ALL) if (!family.available().isEmpty()) order.add(family.ordinal());
            for (var family : EnergyHubGenerators.ALL) if (family.available().isEmpty()) order.add(family.ordinal());
            for (int i = GENERATOR_COUNT; i < MysticProjectionMenu.MATERIAL_SLOTS; i++) order.add(i);
            for (int i = 0; i < MysticProjectionMenu.MATERIAL_SLOTS; i++) {
                int familyIndex = order.get(i);
                if (familyIndex < GENERATOR_COUNT) generatorSlots[familyIndex] = i;
                addSlot(new Slot(storage, familyIndex, MysticProjectionMenu.MATERIAL_X + i % 9 * 18,
                        MysticProjectionMenu.MATERIAL_Y + i / 9 * 18) {
                    @Override public boolean isActive() { return mode() == NORMAL; }
                    @Override public boolean mayPickup(Player p) { return isActive(); }
                    @Override public boolean mayPlace(ItemStack stack) {
                        if (!isActive()) return false;
                        if (familyIndex >= GENERATOR_COUNT) return false;
                        return acceptsGenerator(familyIndex, getItem(), stack);
                    }
                    @Override public int getMaxStackSize() {
                        return familyIndex < GENERATOR_COUNT ? machineLimit(familyIndex) : super.getMaxStackSize();
                    }
                    @Override public int getMaxStackSize(ItemStack stack) {
                        return familyIndex < GENERATOR_COUNT && acceptsGenerator(familyIndex, getItem(), stack)
                                ? machineLimit(familyIndex) : super.getMaxStackSize(stack);
                    }
                    @Override public java.util.Optional<ItemStack> tryRemove(int amount, int maximum, Player player) {
                        if (!mayPickup(player) || !hasItem()) return java.util.Optional.empty();
                        int count = Math.min(Math.min(amount, maximum), getItem().getMaxStackSize());
                        return count <= 0 ? java.util.Optional.empty() : java.util.Optional.ofNullable(remove(count)).filter(stack -> !stack.isEmpty());
                    }
                    @Override public ItemStack safeInsert(ItemStack stack, int amount) {
                        if (!mayPlace(stack) || getItem().getCount() >= getMaxStackSize(stack)) return stack;
                        return super.safeInsert(stack, amount);
                    }
                    @Override public void setChanged() {
                        super.setChanged();
                        if (display != null && familyIndex < GENERATOR_COUNT && getItem().isEmpty()) {
                            var hub = display.energyController();
                            if (hub != null) hub.generator().clearFeeding(familyIndex);
                        }
                    }
                });
            }
        }
        int playerY = upgrade ? MysticProjectionMenu.RIGHT_PLAYER_Y : FactoryControllerMenu.PLAYER_Y;
        int hotbarY = upgrade ? MysticProjectionMenu.RIGHT_HOTBAR_Y : FactoryControllerMenu.HOTBAR_Y;
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, 9 + i, 8 + i % 9 * 18, playerY + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, 8 + i * 18, hotbarY));
        syncFlags();
    }

    public boolean upgrade() { return upgrade; }
    public int mode() { return generators[0]; }
    private static int selectionWord(int index) { return index < OLD_GENERATOR_COUNT ? 1 : UPPER_SELECTION; }
    public boolean selected(int index) { return (generators[selectionWord(index)] & 1 << (index % 16)) != 0; }
    public static int generatorAction(int index, boolean install) {
        if (index < OLD_GENERATOR_COUNT) return (install ? INSTALL_GENERATOR : SELECT_GENERATOR) + index;
        if (index < 18) return (install ? INSTALL_DYSON : SELECT_DYSON) + index - OLD_GENERATOR_COUNT;
        return (install ? INSTALL_ASSEMBLY : SELECT_ASSEMBLY) + index - 18;
    }

    private static int generatorIndex(int action, boolean install) {
        int base = install ? INSTALL_GENERATOR : SELECT_GENERATOR;
        int added = install ? INSTALL_DYSON : SELECT_DYSON;
        if (action >= base && action < base + OLD_GENERATOR_COUNT) return action - base;
        if (action >= added && action < added + 2) return OLD_GENERATOR_COUNT + action - added;
        int assembly = install ? INSTALL_ASSEMBLY : SELECT_ASSEMBLY;
        return action >= assembly && action < assembly + GENERATOR_COUNT - 18 ? 18 + action - assembly : -1;
    }

    private long dysonValue(int offset, int words) {
        long value = 0;
        for (int i = 0; i < words; i++) value |= (generators[DYSON_DATA + offset + i] & 65535L) << (16 * i);
        return value;
    }

    public long dysonSails() { return dysonValue(0, 2); }
    public long dysonMaximum() { return dysonValue(2, 2); }
    public long dysonRate() { return dysonValue(4, 4); }
    public int dysonLaunchBatches() { return (int) dysonValue(8, 2); }

    private void syncDysonValue(int offset, int words, long value) {
        for (int i = 0; i < words; i++) generators[DYSON_DATA + offset + i] = (int)(value >>> (16 * i)) & 65535;
    }
    public int latest() { return generators[2] - 1; }
    public int fuelStatus(int index) { return (generators[3 + index] & 7); }
    public boolean assemblyInstalled(int index) { return (generators[3 + index] & 8) != 0; }
    public int machineLimit(int index) {
        var hub = display == null ? null : display.energyController();
        return EnergyHubGenerators.ALL.get(index).limit(display == null ? (flags.get() & 4) != 0 : hub != null && hub.energyStacksEnabled());
    }
    public Slot generatorSlot(int index) { return getSlot(generatorSlots[index]); }
    public ItemStack generatorStack(int index) { return generatorSlot(index).getItem(); }
    public List<Component> messages() { return expires != 0 && System.nanoTime() - expires >= 0 ? List.of() : messages; }
    public void receive(List<Component> lines, boolean timed) {
        messages = List.copyOf(lines);
        expires = timed ? System.nanoTime() + 1_000_000_000L : 0;
    }

    static boolean acceptsGenerator(int index, ItemStack current, ItemStack incoming) {
        var family = EnergyHubGenerators.ALL.get(index);
        return !family.assembled() && family.match(incoming) != null
                && (current.isEmpty() || ItemStack.isSameItemSameComponents(current, incoming));
    }
    public boolean formed() { return (flags.get() & 1) != 0; }
    public boolean projecting() { return (flags.get() & 2) != 0; }
    public int dismantleClicks() { return dismantle.get(); }
    public int stat(int index) { return energy[8 + index] & 65535; }
    public long stored() { return unpack(0); }
    public long capacity() { return unpack(4); }

    private long unpack(int offset) {
        long value = 0;
        for (int i = 0; i < 4; i++) value |= (energy[offset + i] & 65535L) << (16 * i);
        return value;
    }

    private void syncFlags() {
        if (display == null) return;
        flags.set((display.formed() ? 1 : 0) | (display.projectionEnabled() ? 2 : 0));
        dismantle.set(display.dismantleClicks());
        if (upgrade) {
            var hub = display.energyController();
            if (hub != null && hub.energyStacksEnabled()) flags.set(flags.get() | 4);
            for (var family : EnergyHubGenerators.ALL) {
                int index = family.ordinal();
                int status = hub == null ? 0 : hub.generator().status(family);
                if (mode() != FEEDING && status == 2) status = 0;
                if (mode() == FEEDING && index == highlighted && display.getLevel().getGameTime() < highlightedUntil) status = 2;
                generators[3 + index] = status | ((display.energyAssemblies() & 1 << index) != 0 ? 8 : 0);
            }
            if (EnergyHubGenerators.DYSON_RECEIVER.match(generatorStack(EnergyHubGenerators.DYSON_RECEIVER.ordinal())) != null
                    || !EnergyHubGenerators.DYSON_RECEIVER.available().isEmpty()) {
                var limits = EnergyHubDyson.limits();
                var wallet = hub == null ? null : hub.energyWallet();
                syncDysonValue(0, 2, wallet == null ? 0 : wallet.dyson().sails(limits));
                syncDysonValue(2, 2, limits.maxSails());
                syncDysonValue(4, 4, wallet == null ? 0 : wallet.dyson().output(limits));
                syncDysonValue(8, 2, wallet == null ? 0 : wallet.dyson().lastLaunchBatches());
            }
        } else {
            for (int i = 0; i < 4; i++) {
                energy[i] = (int)(display.energyBalance() >>> (16 * i)) & 65535;
                energy[4 + i] = (int)(display.energyCapacity() >>> (16 * i)) & 65535;
            }
            for (int i = 0; i < 3; i++) energy[8 + i] = display.energyStat(i);
        }
    }

    @Override public void broadcastChanges() {
        syncFlags();
        if (upgrade && display != null && mode() == FEEDING && latest() >= 0) {
            var hub = display.energyController();
            if (hub != null) {
                var next = hub.generator().notices(EnergyHubGenerators.ALL.get(latest()));
                if (!next.equals(shownFuel)) { shownFuel = next; send(next, false); }
            }
        }
        super.broadcastChanges();
    }

    private static net.minecraft.network.chat.MutableComponent text(String key, Object... args) {
        return Component.translatable("gui.ae2mm.energy_hub.cards." + key, args);
    }

    private void send(List<Component> lines, boolean timed) {
        if (viewer instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new EnergyHubCardFeedback(containerId, lines, timed));
        else receive(lines, timed);
    }

    @Override public boolean stillValid(Player player) {
        if (display == null) return player.level().isClientSide;
        return display.canAccess(player) && (upgrade ? display.role() == MultiblockDisplayBlockEntity.Role.ENERGY_HUB_UPGRADE
                : display.role() == MultiblockDisplayBlockEntity.Role.ENERGY_HUB_CONTROLLER && display.mayManageEnergy(player)
                        && EnergyHubOperations.mayForm(display));
    }

    @Override public boolean clickMenuButton(Player player, int action) {
        if (display == null || player.containerMenu != this || !(player.level() instanceof ServerLevel level)
                || !stillValid(player) || !getCarried().isEmpty() || !level.mayInteract(player, display.getBlockPos())) return false;
        if (upgrade) {
            int selectedGenerator = generatorIndex(action, false);
            int installedGenerator = generatorIndex(action, true);
            if (action == CARDS) {
                player.openMenu(new SimpleMenuProvider((id, inv, p) -> new EnergyHubCardMenu(id, inv, display), display.getDisplayName()));
                return true;
            }
            if (action == VIEW || action == PASSIVE) {
                int next = action == VIEW ? CATALOG : FEEDING;
                generators[0] = mode() == next ? NORMAL : next;
                selection.clear();
                shownFuel = List.of();
                highlighted = -1;
                generators[1] = generators[2] = generators[UPPER_SELECTION] = 0;
                send(List.of(), false);
            } else if (action == ORDER && mode() == CATALOG) orderMachines(player);
            else if (selectedGenerator >= 0 && mode() != NORMAL) {
                var family = EnergyHubGenerators.ALL.get(selectedGenerator);
                if (family.available().isEmpty()) return false;
                int index = family.ordinal();
                if (mode() == FEEDING) {
                    if (!player.getAbilities().mayBuild || family.available().stream().noneMatch(EnergyHubGenerators.Model::usesFuel)) return false;
                    var hub = display.energyController();
                    if (hub == null || !hub.formed()) return false;
                    if (index == highlighted) highlighted = -1;
                    if (latest() == index && !hub.generator().feeding(family)) {
                        shownFuel = List.of();
                        generators[2] = 0;
                        send(List.of(), false);
                        broadcastChanges();
                        return true;
                    }
                    var lines = hub.generator().toggle(family, display.energyUpgradeItems(), hub.energyOrderGrid(), hub.energyOrders(),
                            hub.energyWallet(), hub.energyStacksEnabled(), display.energyAssemblies());
                    if (!lines.isEmpty()) {
                        highlighted = index;
                        highlightedUntil = level.getGameTime() + 20;
                    }
                    send(lines, false);
                    shownFuel = lines;
                    generators[2] = hub.generator().feeding(family) || !lines.isEmpty() ? index + 1 : 0;
                } else {
                    generators[selectionWord(index)] ^= 1 << (index % 16);
                    if (selected(index)) selection.addLast(index); else selection.removeLastOccurrence(index);
                    generators[2] = selection.isEmpty() ? 0 : selection.getLast() + 1;
                    send(List.of(), false);
                }
            } else if (installedGenerator >= 0 && mode() == CATALOG && player.getAbilities().mayBuild)
                installMachine(player, EnergyHubGenerators.ALL.get(installedGenerator));
            else return false;
            if (player.containerMenu == this) broadcastChanges();
            return true;
        }
        if (action == PROJECT) display.toggleProjection(player.getUUID());
        else if (action == PLACE && !display.formed() && player.getAbilities().mayBuild) EnergyHubOperations.place(display, player);
        else if (action == DISMANTLE && display.formed() && player.getAbilities().mayBuild) display.recordDismantle(player, true);
        else return false;
        broadcastChanges();
        return true;
    }

    private List<EnergyHubGenerators.Model> eligible(EnergyHubGenerators family, ItemStack current) {
        if (current.isEmpty()) return family.available().reversed();
        var locked = family.match(current);
        return locked == null ? List.of() : List.of(locked);
    }

    private void installMachine(Player player, EnergyHubGenerators family) {
        var slot = generatorSlot(family.ordinal());
        var current = slot.getItem().copy();
        int room = machineLimit(family.ordinal()) - current.getCount();
        if (room <= 0) return;
        var hub = display.energyController();
        var grid = hub == null ? null : hub.energyOrderGrid();
        var storage = grid == null ? null : grid.getStorageService().getInventory();
        var source = IActionSource.ofPlayer(player);
        var materials = new FactoryUpgrades.MaterialSources(storage, player.getInventory(), source);
        if (family.assembled()) {
            var bill = family.assemblyBill();
            if (assemblyInstalled(family.ordinal()) || bill.isEmpty() || !current.isEmpty()) return;
            var funding = materials.fund(bill);
            if (!funding.missing().isEmpty()) {
                send(funding.missing().entrySet().stream().map(e -> (Component)text("missing",
                        e.getKey().getDisplayName(), e.getValue())).toList(), false);
                return;
            }
            boolean installed = FactoryOperations.placeFunded(player, storage, source, funding, () -> display.installEnergyAssembly(family));
            send(installed ? List.of() : List.of(text("failed")), false);
            return;
        }
        for (var model : eligible(family, current)) {
            var key = AEItemKey.of(model.item());
            var quote = materials.fund(Map.of(key, (long)room));
            var network = new LinkedHashMap<AEItemKey, Long>();
            var personal = new java.util.ArrayList<FactoryUpgrades.PlayerTake>();
            ItemStack sample = current;
            for (var entry : quote.network().entrySet()) {
                var stack = entry.getKey().getReadOnlyStack();
                if (!sample.isEmpty() && !ItemStack.isSameItemSameComponents(sample, stack)) continue;
                if (sample.isEmpty()) sample = stack.copyWithCount(1);
                network.put(entry.getKey(), entry.getValue());
            }
            for (var take : quote.player()) {
                if (!sample.isEmpty() && !ItemStack.isSameItemSameComponents(sample, take.stack())) continue;
                if (sample.isEmpty()) sample = take.stack().copyWithCount(1);
                personal.add(take);
            }
            long paid = network.values().stream().mapToLong(Long::longValue).sum()
                    + personal.stream().mapToLong(take -> take.stack().getCount()).sum();
            if (paid == 0) continue;
            var stack = sample.copyWithCount(current.getCount() + (int)paid);
            var funding = new FactoryUpgrades.Funding(network, personal, Map.of());
            boolean installed = FactoryOperations.placeFunded(player, storage, source, funding, () -> {
                if (!ItemStack.matches(current, slot.getItem())) return false;
                slot.set(stack);
                return true;
            });
            send(installed ? List.of() : List.of(text("failed")), false);
            return;
        }
        send(List.of(Component.translatable("gui.ae2mm.energy_hub.gen.no_machines")), false);
    }

    private void orderMachines(Player player) {
        if (selection.isEmpty() || !player.getAbilities().mayBuild) return;
        var hub = display.energyController();
        if (player.getAbilities().instabuild) {
            if (hub == null || !hub.formed()) { send(List.of(text("inactive")), false); return; }
            installSelectedCreative(hub);
            return;
        }
        var grid = hub == null ? null : hub.energyOrderGrid();
        if (grid == null) { send(List.of(text("inactive")), false); return; }
        var storage = grid.getStorageService().getInventory();
        var source = IActionSource.ofPlayer(player);
        var materials = new FactoryUpgrades.MaterialSources(storage, player.getInventory(), source);
        var required = new LinkedHashMap<AEItemKey, Long>();
        var assemblies = new LinkedHashMap<AEItemKey, Long>();
        var missing = new java.util.ArrayList<AEItemKey>();
        for (var family : EnergyHubGenerators.ALL) {
            if (!selected(family.ordinal())) continue;
            if (family.assembled()) {
                if (!assemblyInstalled(family.ordinal())) family.assemblyBill().forEach((key, amount) -> assemblies.merge(key, amount, Long::sum));
                continue;
            }
            var current = generatorStack(family.ordinal());
            long remaining = machineLimit(family.ordinal()) - current.getCount();
            if (remaining <= 0) continue;
            var eligible = eligible(family, current);
            boolean resolved = false;
            for (var model : eligible) {
                var key = AEItemKey.of(model.item());
                long shortage = materials.fund(Map.of(key, remaining)).missing().getOrDefault(key, 0L);
                if (shortage == 0) { resolved = true; break; }
                if (grid.getCraftingService().isCraftable(key)) {
                    required.put(key, shortage);
                    resolved = true;
                    break;
                }
            }
            if (!resolved && !eligible.isEmpty()) missing.add(AEItemKey.of(eligible.getFirst().item()));
        }
        materials.fund(assemblies).missing().forEach((key, amount) -> {
            if (grid.getCraftingService().isCraftable(key)) required.merge(key, amount, Long::sum);
            else missing.add(key);
        });
        if (!missing.isEmpty()) {
            EnergyHubCrafting.missingPatterns(player, missing);
            return;
        }
        if (required.isEmpty()) { send(List.of(text("enough")), false); return; }
        if (!(player instanceof ServerPlayer serverPlayer) || !EnergyHubCrafting.open(display, serverPlayer, required, false))
            send(List.of(text("failed")), false);
    }

    private void installSelectedCreative(MultiblockDisplayBlockEntity hub) {
        hub.ejectDisabledStructureUpgrades();
        boolean installed = false;
        for (var family : EnergyHubGenerators.ALL) {
            int index = family.ordinal();
            if (!selected(index) || family.available().isEmpty()) continue;
            if (family.assembled()) {
                installed |= display.installEnergyAssembly(family);
                continue;
            }
            var slot = generatorSlot(index);
            var current = slot.getItem();
            int limit = family.limit(hub.energyStacksEnabled());
            if (current.getCount() >= limit) continue;
            var models = eligible(family, current);
            if (models.isEmpty()) continue;
            var stack = current.isEmpty() ? models.getFirst().item().getDefaultInstance() : current;
            slot.set(stack.copyWithCount(limit));
            installed = true;
        }
        send(List.of(text(installed ? "installed" : "enough")), installed);
    }

    @Override public void clicked(int index, int button, net.minecraft.world.inventory.ClickType type, Player player) {
        if (upgrade && index >= 0 && index < MysticProjectionMenu.MATERIAL_SLOTS) {
            var slot = getSlot(index);
            if (!slot.isActive()) return;
            var installed = slot.getItem();
            if (!installed.isEmpty() && installed.getCount() > installed.getMaxStackSize()) {
                if (type == net.minecraft.world.inventory.ClickType.SWAP) {
                    if ((button >= 0 && button < 9 || button == Inventory.SLOT_OFFHAND) && player.getInventory().getItem(button).isEmpty()) {
                        var removed = slot.safeTake(installed.getMaxStackSize(), installed.getMaxStackSize(), player);
                        if (!removed.isEmpty()) player.getInventory().setItem(button, removed);
                    }
                    return;
                }
                if (type == net.minecraft.world.inventory.ClickType.PICKUP && !getCarried().isEmpty()
                        && !ItemStack.isSameItemSameComponents(installed, getCarried())) return;
            }
        }
        super.clicked(index, button, type, player);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = getSlot(index);
        if (!slot.isActive() || !slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var original = stack.copy();
        int start = upgrade ? MysticProjectionMenu.MATERIAL_SLOTS : 0;
        int hotbar = start + 27;
        int end = hotbar + 9;
        boolean moved;
        if (index < start) {
            moved = false;
            while (!stack.isEmpty()) {
                var part = stack.copyWithCount(Math.min(stack.getCount(), stack.getMaxStackSize()));
                int count = part.getCount();
                if (!moveItemStackTo(part, start, end, true)) break;
                stack.shrink(count - part.getCount());
                moved = true;
            }
        }
        else {
            moved = false;
            if (upgrade && mode() == NORMAL) {
                var family = EnergyHubGenerators.ALL.stream().filter(f -> !f.assembled() && f.match(stack) != null).findFirst();
                if (family.isPresent()) {
                    int target = generatorSlots[family.get().ordinal()];
                    int before = stack.getCount();
                    getSlot(target).safeInsert(stack, before);
                    moved = stack.getCount() < before;
                }
            }
            if (!moved) moved = index < hotbar ? moveItemStackTo(stack, hotbar, end, false)
                    : moveItemStackTo(stack, start, hotbar, false);
        }
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }
}
