package com.appliedmoremachines.quests;

import appeng.api.config.FuzzyMode;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.crafting.ICraftingPlan;
import com.appliedmoremachines.quests.QuestDetectorHistory.Proof;
import com.appliedmoremachines.quests.QuestDetectorHistory.TaskKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.QuestDetectorBlockEntity;
import dev.architectury.event.EventResult;
import dev.ftb.mods.ftbquests.events.ClearFileCacheEvent;
import dev.ftb.mods.ftbquests.events.ObjectCompletedEvent;
import dev.ftb.mods.ftbquests.integration.item_filtering.ItemMatchingSystem;
import dev.ftb.mods.ftbquests.item.MissingItem;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.event.TeamEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** One server-thread coordinator. An idle block has neither a ticker nor an AE storage watcher. */
public final class FtbQuestDetector implements QuestDetectorSignals.Handler {
    static final int INTERVAL = 40;
    private static final int CLAIMS_PER_TICK = 4;
    private static FtbQuestDetector instance;
    private static final Comparator<QuestDetectorBlockEntity> FIRST = Comparator
            .comparingLong(QuestDetectorBlockEntity::placementOrder)
            .thenComparing(machine -> machine.getLevel().dimension().location())
            .thenComparingLong(machine -> machine.getBlockPos().asLong());
    private static final int GRID_ROUNDS_PER_TICK = 2;
    private static final int TASKS_PER_ROUND = 64;
    private static final int PROGRESS_PER_TICK = 16;
    private static final int CPU_VARIANTS_PER_TASK = 128;
    private static final int TEAM_REFRESHES_PER_TICK = 4;
    private final Map<MEStorage, GridWork> grids = new IdentityHashMap<>();
    private final Map<QuestDetectorBlockEntity, Binding> bindings = new IdentityHashMap<>();
    private final Map<UUID, Set<QuestDetectorBlockEntity>> owners = new HashMap<>();
    private final Set<QuestDetectorBlockEntity> membershipChanges = new LinkedHashSet<>();
    private final Map<QuestDetectorBlockEntity, IGrid> connectedGrids = new IdentityHashMap<>();
    private final Set<IGrid> elect = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<IGrid, QuestDetectorBlockEntity> leaders = new IdentityHashMap<>();
    private final LinkedHashMap<ClaimKey, ClaimJob> claims = new LinkedHashMap<>();
    private final Map<UUID, TeamView> teams = new HashMap<>();
    private final Set<UUID> teamChanges = new LinkedHashSet<>();
    private final TreeMap<Long, LinkedHashSet<GridWork>> scheduled = new TreeMap<>();
    private final LinkedHashMap<ProgressKeyAndGrid, Long> progress = new LinkedHashMap<>();
    private MinecraftServer server;
    private QuestDetectorHistory history;
    private Map<Long, ItemTask> tasksById = Map.of();
    private Map<Item, Long> maximumByItem = Map.of();
    private ServerQuestFile file;
    private long tick;
    private boolean rebuild = true;
    private Map<Item, List<ItemTask>> catalog = Map.of();
    private List<ItemTask> submissionCatalog = List.of();
    private final ArrayDeque<Submission> submissions = new ArrayDeque<>();
    private record Submission(UUID team, QuestDetectorBlockEntity machine, ItemTask task) {}

    private FtbQuestDetector() {}

    public static void register() {
        var detector = new FtbQuestDetector();
        instance = detector;
        QuestDetectorSignals.handler = detector;
        NeoForge.EVENT_BUS.addListener(detector::started);
        NeoForge.EVENT_BUS.addListener(detector::stopped);
        NeoForge.EVENT_BUS.addListener(detector::tick);
        ClearFileCacheEvent.EVENT.register(questFile -> {
            if (questFile.isServerSide()) detector.rebuild = true;
        });
        ObjectCompletedEvent.TASK.register(event -> {
            detector.refreshTeam(event.getData());
            return EventResult.pass();
        });
        ObjectCompletedEvent.QUEST.register(event -> {
            detector.refreshTeam(event.getData());
            detector.completed(event.getData(), event.getObject());
            return EventResult.pass();
        });
        TeamEvent.PLAYER_CHANGED.register(event -> detector.ownerChanged(event.getPlayerId()));
        TeamEvent.PLAYER_LOGGED_IN.register(event -> detector.ownerChanged(event.getPlayer().getUUID()));
    }

    private void started(ServerStartedEvent event) {
        server = event.getServer();
        history = QuestDetectorHistory.get(server);
        rebuild = true;
        owners.values().forEach(membershipChanges::addAll);
    }

    private void stopped(ServerStoppedEvent event) {
        if (server != event.getServer()) return;
        grids.clear();
        bindings.clear();
        owners.clear();
        membershipChanges.clear();
        connectedGrids.clear();
        elect.clear();
        leaders.clear();
        teams.clear();
        teamChanges.clear();
        scheduled.clear();
        progress.clear();
        claims.clear();
        submissions.clear();
        submissionCatalog = List.of();
        file = null;
        server = null;
        tick = 0;
        catalog = Map.of();
        tasksById = Map.of(); maximumByItem = Map.of(); history = null;
        rebuild = true;
    }

    private void refreshTeam(TeamData data) {
        if (server != null && server.isSameThread() && data.getFile().isServerSide() && teams.containsKey(data.getTeamId())) {
            teamChanges.add(data.getTeamId());
        }
    }

    private void ownerChanged(UUID owner) {
        var machines = owners.get(owner);
        if (machines != null) {
            membershipChanges.addAll(machines);
            for (var machine : machines) {
                var old = bindings.get(machine);
                if (old != null) teamChanges.add(old.team);
            }
        }
    }

    @Override public void changed(QuestDetectorBlockEntity machine) {
        if (machine.getLevel() instanceof ServerLevel level && level.getServer().isSameThread() && !machine.isRemoved()) {
            if (machine.placedBy() != null) owners.computeIfAbsent(machine.placedBy(), id -> new HashSet<>()).add(machine);
            membershipChanges.add(machine);
        }
    }

    @Override public void removed(QuestDetectorBlockEntity machine) {
        if (!(machine.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        membershipChanges.remove(machine);
        var grid = connectedGrids.remove(machine);
        if (grid != null) elect.add(grid);
        detach(machine);
        var machines = owners.get(machine.placedBy());
        if (machines != null) {
            machines.remove(machine);
            if (machines.isEmpty()) owners.remove(machine.placedBy());
        }
    }

    @Override public boolean primary(QuestDetectorBlockEntity machine) {
        var grid = machine.connectedGrid();
        return grid != null && chooseLeader(grid) == machine;
    }

    private static QuestDetectorBlockEntity chooseLeader(IGrid grid) {
        QuestDetectorBlockEntity first = null;
        for (var node : grid.getMachineNodes(QuestDetectorBlockEntity.class)) {
            if (node.getOwner() instanceof QuestDetectorBlockEntity machine && machine.connectedGrid() == grid
                    && (first == null || FIRST.compare(machine, first) < 0)) first = machine;
        }
        return first;
    }

    private void updateMembers() {
        var changing = List.copyOf(membershipChanges);
        membershipChanges.clear();
        for (var machine : changing) {
            var old = connectedGrids.remove(machine);
            if (old != null) elect.add(old);
            var grid = machine.connectedGrid();
            if (grid != null) {
                connectedGrids.put(machine, grid);
                elect.add(grid);
            }
        }
        // Detach before binding to preserve evidence only on the same elected machine and team.
        var next = new IdentityHashMap<IGrid, QuestDetectorBlockEntity>();
        for (var grid : elect) {
            var last = leaders.remove(grid);
            var first = chooseLeader(grid);
            if (last != null && last != first) detach(last);
            if (first != null) next.put(grid, first);
        }
        elect.clear();
        next.forEach((grid, machine) -> { leaders.put(grid, machine); bind(machine); });
    }

    private record ClaimKey(UUID team, long quest) {}
    private record ClaimJob(Quest quest, QuestDetectorBlockEntity machine, ArrayDeque<UUID> recipients, int initialSize) {}

    private void completed(TeamData data, Quest quest) {
        if (server == null || !server.isSameThread() || data.getFile() != file || quest.canBeRepeated()) return;
        UUID id = data.getTeamId();
        var view = teams.get(id);
        if (view == null || !FTBTeamsAPI.api().isManagerLoaded()
                || quest.getRewards().stream().noneMatch(QuestDetectorRewards::supports)) return;
        QuestDetectorBlockEntity selected = null;
        for (var grid : view.grids) {
            var first = leaders.get(grid.grid);
            if (first != null && first.autoClaim() && first.activeGrid() == grid.grid
                    && (selected == null || FIRST.compare(first, selected) < 0)) selected = first;
        }
        if (selected == null) return;
        var team = FTBTeamsAPI.api().getManager().getTeamByID(id).orElse(null);
        if (team == null) return;
        var members = new HashSet<>(team.getMembers());
        if (team.getOwner() != null) members.add(team.getOwner());
        var recipients = new ArrayDeque<>(members.stream().filter(player -> id.equals(teamFor(player)))
                .sorted(Comparator.<UUID, Boolean>comparing(player -> server.getPlayerList().getPlayer(player) == null)
                        .thenComparing(Comparator.naturalOrder())).toList());
        if (!recipients.isEmpty()) claims.putIfAbsent(new ClaimKey(id, quest.getId()), new ClaimJob(quest, selected, recipients, recipients.size()));
    }

    public static boolean handlesAutomaticClaim(TeamData data, Reward reward) {
        var detector = instance;
        return detector != null && detector.server != null && detector.server.isSameThread() && data.getFile() == detector.file
                && !reward.getQuest().canBeRepeated() && QuestDetectorRewards.supports(reward)
                && detector.claims.containsKey(new ClaimKey(data.getTeamId(), reward.getQuest().getId()));
    }

    private void claimRewards() {
        for (int i = 0; i < CLAIMS_PER_TICK && !claims.isEmpty(); i++) {
            var it = claims.entrySet().iterator();
            var entry = it.next();
            var key = entry.getKey();
            var job = entry.getValue();
            it.remove();
            if (job.quest().canBeRepeated()) continue;
            var machine = job.machine();
            var binding = bindings.get(machine);
            if (binding == null || !binding.team.equals(key.team()) || !machine.autoClaim()
                    || machine.activeGrid() != binding.work.grid || leaders.get(binding.work.grid) != machine) continue;
            var data = questData(key.team());
            if (data == null || !data.isCompleted(job.quest())) continue;
            UUID player = job.recipients().removeFirst();
            // A shared reward is assigned once, to the first remaining eligible recipient only.
            boolean shared = job.recipients().size() + 1 == job.initialSize();
            if (!job.recipients().isEmpty()) claims.put(key, job);
            if (!key.team().equals(teamFor(player))) continue;
            try {
                QuestDetectorRewards.claim(machine, binding.work.storage, data, job.quest(), player,
                        server.getPlayerList().getPlayer(player), shared);
            } catch (RuntimeException failure) {
                AppliedMoreMachines.LOGGER.warn("Could not automatically claim quest {} for {}", key.quest(), player, failure);
            }
        }
    }

    @Override public void received(MEStorage storage, AEItemKey key, long held) {
        receive(storage, key, held, held == 0);
    }

    @Override public void receivedInStorage(MEStorage storage, AEItemKey key, long amount) {
        receive(storage, key, amount, true);
    }

    private void receive(MEStorage storage, AEItemKey key, long held, boolean warehouse) {
        if (server == null || !server.isSameThread() || rebuild || !catalog.containsKey(key.getItem())) return;
        var work = grids.get(storage);
        if (work == null) return;
        boolean queued = false;
        for (UUID id : work.members.keySet()) {
            var view = teams.get(id);
            var tasks = view == null ? null : view.byItem.get(key.getItem());
            if (tasks == null) continue;
            for (ItemTask task : tasks) {
                var pending = work.pending.computeIfAbsent(new ProgressKey(id, task), ignored -> new Evidence());
                pending.warehouse |= warehouse;
                if (held > 0) pending.hold(key, held);
                queued = true;
            }
        }
        if (queued) schedule(work);
    }

    @Override public void submitted(IGrid grid, ICraftingPlan plan, UUID order) {
        if (server == null || history == null || rebuild || !server.isSameThread() || plan == null || plan.simulation()) return;
        var work = grids.get(grid.getStorageService().getInventory());
        if (work == null || work.grid != grid) return;
        var counts = QuestOrderOutputs.read(plan, key -> maximumByItem.getOrDefault(key.getItem(), 0L));
        if (counts.isEmpty()) return;
        var snapshot = new HashMap<TaskKey, Proof>();
        work.members.keySet().forEach(team -> {
            var view = teams.get(team);
            if (view == null || !online(work, team)) return;
            counts.forEach((item, amount) -> {
                for (var task : view.byItem.getOrDefault(item.getItem(), List.of())) {
                    if (!task.test(item.getReadOnlyStack())) continue;
                    var key = new TaskKey(team, task.getId());
                    var proof = new Proof(item, Math.min(amount, task.getMaxProgress()));
                    snapshot.merge(key, proof, (old, next) -> next.amount() > old.amount() ? next : old);
                }
            });
        });
        history.submit(order, snapshot);
    }

    @Override public void finished(UUID order, boolean success) {
        if (server == null || history == null || !server.isSameThread()) return;
        var proofs = history.finish(order);
        if (!success) return;
        proofs.forEach((key, proof) -> {
            var task = tasksById.get(key.task());
            var data = questData(key.team());
            if (!rebuild && (task == null || data != null && data.isCompleted(task)
                    || !task.test(proof.item().getReadOnlyStack()))) return;
            history.record(key, proof);
            var view = teams.get(key.team());
            if (view != null && task != null && eligible(data, task))
                view.grids.forEach(work -> queueWarehouse(work, key.team(), List.of(task)));
        });
    }

    @Override public void mountsChanged(MEStorage storage) {
        if (server == null || !server.isSameThread()) return;
        var work = grids.get(storage);
        if (work != null && work.members.keySet().stream().anyMatch(team -> !teams.get(team).all.isEmpty())) {
            work.needsBaseline = true;
            schedule(work);
        }
    }

    private void tick(ServerTickEvent.Post event) {
        if (server != event.getServer()) return;
        tick = server.getTickCount();
        boolean checkSubmissions = tick % INTERVAL == 0 && leaders.values().stream().anyMatch(QuestDetectorBlockEntity::autoSubmit);
        if (!rebuild && membershipChanges.isEmpty() && elect.isEmpty() && teamChanges.isEmpty() && scheduled.isEmpty()
                && progress.isEmpty() && claims.isEmpty() && submissions.isEmpty() && !checkSubmissions) return;
        var current = ServerQuestFile.getInstance().orElse(null);
        if (current != file || rebuild) {
            if (current == null || current.isLoading()) return;
            rebuildCatalog(current);
        }
        if (!membershipChanges.isEmpty() || !elect.isEmpty()) updateMembers();
        for (int i = 0; i < TEAM_REFRESHES_PER_TICK && !teamChanges.isEmpty(); i++) {
            var it = teamChanges.iterator();
            UUID team = it.next();
            it.remove();
            updateTeam(team);
        }
        for (int i = 0; i < GRID_ROUNDS_PER_TICK && !scheduled.isEmpty() && scheduled.firstKey() <= tick; i++) {
            var entry = scheduled.firstEntry();
            var it = entry.getValue().iterator();
            GridWork work = it.next();
            it.remove();
            if (entry.getValue().isEmpty()) scheduled.pollFirstEntry();
            work.due = -1;
            work.next = tick + INTERVAL;
            scan(work);
            if (!work.pending.isEmpty()) schedule(work);
        }
        commit();
        if (!rebuild) {
            if (checkSubmissions && submissions.isEmpty()) queueSubmissions();
            submitAutomatically();
        }
        if (!rebuild) claimRewards();
    }

    private void queueSubmissions() {
        for (var entry : teams.entrySet()) {
            for (var machine : submissionMachines(entry.getKey(), null, true))
                for (var task : entry.getValue().submitTasks) submissions.addLast(new Submission(entry.getKey(), machine, task));
        }
    }

    private List<QuestDetectorBlockEntity> submissionMachines(UUID team, UUID preferredOwner, boolean automatic) {
        var view = teams.get(team);
        if (view == null) return List.of();
        var machines = new ArrayList<QuestDetectorBlockEntity>();
        for (var work : view.grids) {
            var machine = leaders.get(work.grid);
            var binding = machine == null ? null : bindings.get(machine);
            if (binding == null || !team.equals(binding.team) || machine.activeGrid() != work.grid
                    || !team.equals(teamFor(machine.placedBy())) || automatic && !machine.autoSubmit()) continue;
            machines.add(machine);
        }
        machines.sort(preferredOwner == null ? FIRST : Comparator.<QuestDetectorBlockEntity, Boolean>comparing(
                machine -> !preferredOwner.equals(machine.placedBy())).thenComparing(FIRST));
        return machines;
    }

    private void submitAutomatically() {
        for (int budget = PROGRESS_PER_TICK; budget > 0 && !submissions.isEmpty(); budget--) {
            var job = submissions.removeFirst();
            var machine = job.machine();
            var binding = bindings.get(machine);
            var data = questData(job.team());
            if (binding == null || !job.team().equals(binding.team) || !machine.autoSubmit()
                    || !job.team().equals(teamFor(machine.placedBy()))
                    || machine.activeGrid() != binding.work.grid || leaders.get(binding.work.grid) != machine
                    || !QuestDetectorSubmission.eligible(data, job.task())) continue;
            var player = server.getPlayerList().getPlayer(machine.placedBy());
            if (player != null && (!job.team().equals(teamFor(player.getUUID())) || player.isSpectator())) player = null;
            final var owner = player;
            try {
                Runnable action = () -> QuestDetectorSubmission.submit(data, job.task(), binding.work.storage,
                        binding.work.grid.getStorageService().getCachedInventory(), owner == null ? null : owner.getInventory(),
                        owner == null ? IActionSource.ofMachine(machine) : IActionSource.ofPlayer(owner), true);
                if (owner != null) file.withPlayerContext(owner, action);
                else action.run();
            } catch (RuntimeException failure) {
                AppliedMoreMachines.LOGGER.warn("Could not automatically submit FTB task {}", job.task().getId(), failure);
            }
        }
    }

    public static void submitFromNetwork(TeamData data, ItemTask task, ServerPlayer player) {
        var detector = instance;
        if (detector == null || detector.server == null || !detector.server.isSameThread() || detector.rebuild
                || data.getFile() != detector.file || player.isSpectator() || !data.getTeamId().equals(teamFor(player.getUUID()))
                || !QuestDetectorSubmission.eligible(data, task)) return;
        try {
            for (var machine : detector.submissionMachines(data.getTeamId(), player.getUUID(), false)) {
                if (!QuestDetectorSubmission.eligible(data, task)) break;
                var binding = detector.bindings.get(machine);
                if (binding == null || machine.activeGrid() != binding.work.grid) continue;
                var work = binding.work;
                QuestDetectorSubmission.submit(data, task, work.storage, work.storage.getAvailableStacks(), null,
                        IActionSource.ofPlayer(player), false);
            }
        } catch (RuntimeException failure) {
            AppliedMoreMachines.LOGGER.warn("Could not submit FTB task {} from ME", task.getId(), failure);
        }
    }

    private void rebuildCatalog(ServerQuestFile current) {
        var index = new HashMap<Item, List<ItemTask>>();
        var consuming = new ArrayList<ItemTask>();
        // FTB's inventory-change task list excludes tasks that consume resources.
        for (var task : current.getAllTasks()) {
            if (task instanceof ItemTask item && QuestDetectorSubmission.supported(item)) consuming.add(item);
        }
        for (var task : current.getSubmitTasks()) {
            if (!(task instanceof ItemTask item) || item.consumesResources() || item.isOnlyFromCrafting()
                    || item.isTaskScreenOnly() || item.getQuest().canBeRepeated()) continue;
            var template = item.getItemStack();
            if (template.isEmpty() || template.getItem() instanceof MissingItem || ItemMatchingSystem.INSTANCE.isItemFilter(template)) continue;
            index.computeIfAbsent(template.getItem(), ignored -> new ArrayList<>()).add(item);
        }
        var frozen = new HashMap<Item, List<ItemTask>>();
        index.forEach((item, tasks) -> frozen.put(item, List.copyOf(tasks)));
        catalog = Map.copyOf(frozen);
        submissionCatalog = List.copyOf(consuming);
        submissions.clear();
        var ids = new HashMap<Long, ItemTask>();
        var limits = new HashMap<Item, Long>();
        catalog.forEach((item, tasks) -> tasks.forEach(task -> {
            ids.put(task.getId(), task);
            limits.merge(item, task.getMaxProgress(), Math::max);
        }));
        tasksById = Map.copyOf(ids);
        maximumByItem = Map.copyOf(limits);
        file = current;
        rebuild = false;
        progress.clear();
        claims.clear();
        grids.values().forEach(work -> work.pending.clear());
        teams.keySet().forEach(teamChanges::add);
        // Discard old task objects immediately, even if a team must wait its turn to rebuild.
        teams.values().forEach(view -> { view.all = Set.of(); view.byItem = Map.of(); view.submitTasks = List.of(); });
    }

    private void bind(QuestDetectorBlockEntity machine) {
        var grid = machine.activeGrid();
        UUID team = grid == null ? null : teamFor(machine.placedBy());
        var old = bindings.get(machine);
        if (old != null && old.work.grid == grid && old.team.equals(team)) return;
        detach(machine);
        if (team == null) return;
        var storage = grid.getStorageService().getInventory();
        var work = grids.computeIfAbsent(storage, ignored -> new GridWork(grid, storage));
        var members = work.members.computeIfAbsent(team, ignored -> new LinkedHashSet<>());
        members.add(machine);
        bindings.put(machine, new Binding(work, team));
        var view = teams.get(team);
        if (view == null) {
            view = new TeamView();
            teams.put(team, view);
            teamChanges.add(team);
        }
        if (view.grids.add(work)) queueWarehouse(work, team, view.all);
    }

    private void detach(QuestDetectorBlockEntity machine) {
        var old = bindings.remove(machine);
        if (old == null) return;
        var work = old.work;
        var members = work.members.get(old.team);
        members.remove(machine);
        if (!members.isEmpty()) return;
        work.members.remove(old.team);
        work.pending.keySet().removeIf(key -> key.team.equals(old.team));
        progress.keySet().removeIf(key -> key.work == work && key.key.team.equals(old.team));
        if (work.members.isEmpty()) {
            grids.remove(work.storage);
            if (work.due >= 0) {
                var list = scheduled.get(work.due);
                list.remove(work);
                if (list.isEmpty()) scheduled.remove(work.due);
            }
        }
        var view = teams.get(old.team);
        view.grids.remove(work);
        if (view.grids.isEmpty()) {
            teams.remove(old.team);
            teamChanges.remove(old.team);
        }
    }

    private static UUID teamFor(UUID owner) {
        if (owner == null || !FTBTeamsAPI.api().isManagerLoaded()) return null;
        return FTBTeamsAPI.api().getManager().getTeamForPlayerID(owner).filter(Team::isValid).map(Team::getId).orElse(null);
    }
    private TeamData questData(UUID team) {
        return file == null ? null : file.getNullableTeamData(team);
    }

    private void updateTeam(UUID team) {
        var view = teams.get(team);
        if (view == null) return;
        var data = questData(team);
        var previous = view.all;
        var byItem = new HashMap<Item, List<ItemTask>>();
        var active = new HashSet<ItemTask>();
        if (data != null && !data.isLocked()) catalog.forEach((item, tasks) -> {
            var relevant = tasks.stream().filter(task -> !data.isCompleted(task)).toList();
            if (!relevant.isEmpty()) {
                byItem.put(item, relevant);
                relevant.stream().filter(task -> eligible(data, task)).forEach(active::add);
            }
        });
        view.byItem = byItem;
        view.all = active;
        view.submitTasks = submissionCatalog.stream().filter(task -> QuestDetectorSubmission.eligible(data, task)).toList();
        if (history != null && data != null) history.prune(team, id -> {
            var task = tasksById.get(id);
            return task != null && !data.isCompleted(task);
        });
        var newlyActive = active.stream().filter(task -> !previous.contains(task)).toList();
        view.grids.forEach(work -> queueWarehouse(work, team, newlyActive));
    }

    static boolean eligible(TeamData data, ItemTask task) {
        if (data == null || data.isLocked() || data.isCompleted(task) || !data.canStartTasks(task.getQuest())
                || task.consumesResources() || task.isOnlyFromCrafting() || task.isTaskScreenOnly()
                || task.getQuest().canBeRepeated()) return false;
        if (!task.getQuest().getRequireSequentialTasks()) return true;
        var order = task.getQuest().getTasksAsList();
        int index = order.indexOf(task);
        return index == 0 || index > 0 && data.isCompleted(order.get(index - 1));
    }

    private void queueWarehouse(GridWork work, UUID team, Iterable<ItemTask> tasks) {
        if (enqueueWarehouse(work, team, tasks)) schedule(work);
    }

    private static boolean enqueueWarehouse(GridWork work, UUID team, Iterable<ItemTask> tasks) {
        boolean queued = false;
        for (var task : tasks) {
            work.pending.computeIfAbsent(new ProgressKey(team, task), ignored -> new Evidence()).warehouse = true;
            queued = true;
        }
        return queued;
    }

    private void schedule(GridWork work) {
        if (work.due >= 0) return;
        // A receipt from this tick must not read the AE cache until the next real tick.
        work.due = Math.max((long) server.getTickCount() + 1, work.next);
        scheduled.computeIfAbsent(work.due, ignored -> new LinkedHashSet<>()).add(work);
    }

    private static boolean online(GridWork work, UUID team) {
        var members = work.members.get(team);
        if (members == null) return false;
        for (var machine : members) {
            if (machine.activeGrid() == work.grid) return true;
        }
        return false;
    }

    private void scan(GridWork work) {
        if (work.needsBaseline) {
            work.needsBaseline = false;
            work.members.keySet().forEach(team -> enqueueWarehouse(work, team, teams.get(team).all));
        }
        KeyCounter inventory = null;
        var it = work.pending.entrySet().iterator();
        for (int budget = TASKS_PER_ROUND; budget > 0 && it.hasNext(); budget--) {
            var entry = it.next();
            var key = entry.getKey();
            Evidence evidence = entry.getValue();
            it.remove();
            var task = key.task;
            var data = questData(key.team);
            if (data == null || task.getQuest().canBeRepeated() || data.isCompleted(task) || !online(work, key.team)) continue;
            try {
                long maximum = task.getMaxProgress();
                var id = new TaskKey(key.team, task.getId());
                var observed = evidence.proof(task, maximum);
                if (observed != null && history != null) history.record(id, observed);
                var stored = history == null ? null : history.get(id);
                long amount = observed == null ? 0 : observed.amount();
                if (stored != null && task.test(stored.item().getReadOnlyStack())) amount = Math.max(amount, Math.min(maximum, stored.amount()));
                if (evidence.warehouse && amount < maximum) {
                    if (inventory == null) inventory = work.grid.getStorageService().getCachedInventory();
                    long warehouse = warehouseAmount(inventory, task, maximum);
                    if (warehouse > amount && history != null) history.record(id, new Proof(AEItemKey.of(task.getItemStack()), warehouse));
                    amount = Math.max(amount, warehouse);
                }
                if (!eligible(data, task)) continue;
                if (amount > data.getProgress(task)) progress.merge(new ProgressKeyAndGrid(work, key), amount, Math::max);
            } catch (RuntimeException e) {
                AppliedMoreMachines.LOGGER.warn("Could not evaluate FTB task {} for AE quest detection", task.getId(), e);
            }
        }
    }

    static long warehouseAmount(KeyCounter inventory, ItemTask task, long maximum) {
        var template = AEItemKey.of(task.getItemStack());
        if (template == null) return 0;
        long total = 0;
        for (var variant : inventory.findFuzzy(template, FuzzyMode.IGNORE_ALL)) {
            if (variant.getLongValue() > 0 && variant.getKey() instanceof AEItemKey item && task.test(item.getReadOnlyStack())) {
                long quantity = variant.getLongValue();
                if (quantity >= maximum - total) return maximum;
                total += quantity;
            }
        }
        return total;
    }

    private void commit() {
        for (int i = 0; i < PROGRESS_PER_TICK && !progress.isEmpty() && !rebuild; i++) {
            var it = progress.entrySet().iterator();
            var entry = it.next();
            var destination = entry.getKey();
            long amount = entry.getValue();
            it.remove();
            var key = destination.key;
            var data = questData(key.team);
            if (!online(destination.work, key.team) || !eligible(data, key.task)) continue;
            if (amount > data.getProgress(key.task)) data.setProgress(key.task, Math.min(amount, key.task.getMaxProgress()));
            if (history != null && data.isCompleted(key.task)) history.forget(new TaskKey(key.team, key.task.getId()));
        }
    }

    static final class Evidence {
        boolean warehouse;
        private Map<AEItemKey, Long> peaks;
        void hold(AEItemKey key, long amount) {
            if (peaks == null) peaks = new HashMap<>();
            if (peaks.size() < CPU_VARIANTS_PER_TASK || peaks.containsKey(key)) peaks.merge(key, amount, Math::max);
        }
        long cpuAmount(ItemTask task, long maximum) {
            var proof = proof(task, maximum);
            return proof == null ? 0 : proof.amount();
        }
        Proof proof(ItemTask task, long maximum) {
            if (peaks == null || maximum <= 0) return null;
            Proof best = null;
            for (var entry : peaks.entrySet()) {
                if ((best == null || entry.getValue() > best.amount()) && task.test(entry.getKey().getReadOnlyStack())) {
                    best = new Proof(entry.getKey(), Math.min(maximum, entry.getValue()));
                    if (best.amount() >= maximum) break;
                }
            }
            return best;
        }
    }

    private record ProgressKey(UUID team, ItemTask task) {}
    private record ProgressKeyAndGrid(GridWork work, ProgressKey key) {}
    private record Binding(GridWork work, UUID team) {}
    private static final class TeamView {
        List<ItemTask> submitTasks = List.of();
        Map<Item, List<ItemTask>> byItem = Map.of();
        Set<ItemTask> all = Set.of();
        final Set<GridWork> grids = Collections.newSetFromMap(new IdentityHashMap<>());
    }
    private static final class GridWork {
        final IGrid grid;
        final MEStorage storage;
        final Map<UUID, Set<QuestDetectorBlockEntity>> members = new HashMap<>();
        final LinkedHashMap<ProgressKey, Evidence> pending = new LinkedHashMap<>();
        long due = -1;
        long next;
        boolean needsBaseline;
        GridWork(IGrid grid, MEStorage storage) { this.grid = grid; this.storage = storage; }
    }
}
