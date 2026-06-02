package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.network.ScenarioCompletePayload;
import com.dooji.jrm.network.ScenarioEditorHudPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ScenarioWorldController {
    private static final int startScore = 1000;
    private static final long delayGraceMillis = 60_000L;
    private static final long earlyGraceMillis = 30_000L;
    private static final int earlyBonusCap = 25;
    private static final double stopGraceMeters = 2.0;
    private static final double stopPenaltyPerMeter = 4.0;
    private static final int stopPenaltyCap = 80;
    private static final long earlyDepartGraceTicks = 40L;
    private static final int earlyDepartPenaltyCap = 120;
    private static final int emergencyBrakePenalty = 75;
    private static final double overspeedGraceKmh = 3.0;
    private static final double overspeedPenalty = 0.01;
    private static final Set<ResourceKey<Level>> initialized = new HashSet<>();
    private static final Set<UUID> started = new HashSet<>();
    private static final Set<UUID> suppressed = new HashSet<>();
    private static final Set<UUID> startTeleported = new HashSet<>();
    private static final Set<ResourceKey<Level>> completed = new HashSet<>();
    private static final Set<ResourceKey<Level>> deferredPlayMode = new HashSet<>();
    private static final Map<UUID, PlayerState> playerStates = new HashMap<>();
    private static final Map<ResourceKey<Level>, RunStats> runs = new HashMap<>();

    private ScenarioWorldController() {
    }

    public static void clear() {
        initialized.clear();
        started.clear();
        suppressed.clear();
        startTeleported.clear();
        completed.clear();
        deferredPlayMode.clear();
        playerStates.clear();
        runs.clear();
    }

    public static void syncTime(MinecraftServer server) {
        if (!server.isSingleplayer()) {
            return;
        }

        for (ServerLevel level : server.getAllLevels()) {
            ScenarioWorldState state = ScenarioWorldState.get(level);
            loadMetadata(server, level, state);
            if (!state.scenarioWorld()) {
                continue;
            }

            init(level, state);
            setTime(level, state);
        }
    }

    public static void tick(MinecraftServer server) {
        if (!server.isSingleplayer()) {
            return;
        }

        boolean editingRoute = routeMode(server);
        for (ServerLevel level : server.getAllLevels()) {
            ScenarioWorldState state = ScenarioWorldState.get(level);
            loadMetadata(server, level, state);
            if (!state.scenarioWorld()) {
                restoreRules(level);
                editorHud(level, state, editingRoute, editingRoute);
                continue;
            }

            init(level, state);
            setTime(level, state);
            if (completed.contains(level.dimension())) {
                editorHud(level, state, false, false);
                continue;
            }

            if (!state.enabled()) {
                state.setEditMode(true);
                restoreRules(level);
                editorHud(level, state, true, false);
            } else {
                state.setEditMode(false);
                playModeRules(level);
                editorHud(level, state, false, false);
                tickPlayer(level, state);
            }
        }
    }

    private static void init(ServerLevel level, ScenarioWorldState state) {
        if (initialized.add(level.dimension()) || !state.hasSession()) {
            state.resetSession(level);
            stopDrivers(level, state.enabled());
            started.clear();
            startTeleported.clear();
            runs.remove(level.dimension());
        }
    }

    private static void setTime(ServerLevel level, ScenarioWorldState state) {
        if (!state.hasSession()) {
            state.resetSession(level);
        }

        level.setDayTime(state.minecraftDayTime(level));
    }

    private static boolean routeMode(MinecraftServer server) {
        Path worldRoot = server.getWorldPath(LevelResource.ROOT);
        return ScenarioWorldMetadata.read(worldRoot).enabled() && ScenarioWorldMetadata.selectedScenario(worldRoot).isBlank();
    }

    private static void editorHud(ServerLevel level, ScenarioWorldState state, boolean visible, boolean routeMode) {
        ScenarioEditorHudPayload payload = new ScenarioEditorHudPayload(visible, routeMode, state.playerConsistId() != null, state.startSeconds());
        for (ServerPlayer player : level.players()) {
            Services.PLATFORM.sendToPlayer(player, payload);
        }
    }

    public static void editMode(ServerLevel level) {
        ScenarioWorldState state = ScenarioWorldState.get(level);
        if (!state.scenarioWorld()) {
            return;
        }

        deferredPlayMode.remove(level.dimension());
        state.disable();
        state.resetSession(level);
        stopDrivers(level, false);
        started.clear();
        startTeleported.clear();
        runs.remove(level.dimension());
        completed.remove(level.dimension());
        restoreRules(level);
    }

    private static void loadMetadata(MinecraftServer server, ServerLevel level, ScenarioWorldState state) {
        Path worldRoot = server.getWorldPath(LevelResource.ROOT);
        String scenarioId = ScenarioWorldMetadata.selectedScenario(worldRoot);
        if (scenarioId.isBlank()) {
            state.clearScenarioWorld();
            return;
        }

        ScenarioWorldMetadata.Metadata metadata = ScenarioWorldMetadata.readScenario(worldRoot, scenarioId);
        if (!metadata.enabled()) {
            state.clearScenarioWorld();
            return;
        }

        if (metadata.playEnabled() && deferredPlayMode.contains(level.dimension())) {
            metadata = new ScenarioWorldMetadata.Metadata(true, false, metadata.resetPending(), metadata.startSeconds(), metadata.title(), metadata.description());
        }
        if (!metadata.playEnabled() && metadata.resetPending() && state.enabled()) {
            return;
        }

        if (!state.scenarioWorld()
                || state.enabled() != metadata.playEnabled()
                || state.startSeconds() != metadata.startSeconds()
                || !state.title().equals(metadata.title())
                || !state.description().equals(metadata.description())) {
            state.applyMetadata(metadata);
            state.resetSession(level);
        }
    }

    public static void deferPlayMode(ServerLevel level) {
        deferredPlayMode.add(level.dimension());
    }

    public static void playMode(ServerLevel level) {
        ScenarioWorldState state = ScenarioWorldState.get(level);
        if (!state.scenarioWorld()) {
            return;
        }

        deferredPlayMode.remove(level.dimension());
        state.enable(state.startSeconds());
        state.setEditMode(false);
        state.resetSession(level);
        stopDrivers(level, true);
        started.clear();
        startTeleported.clear();
        playerStates.clear();
        runs.remove(level.dimension());
        completed.remove(level.dimension());
        playModeRules(level);
        tickPlayer(level, state);
    }

    private static void stopDrivers(ServerLevel level, boolean resetEnabled) {
        ScenarioTrainDriverRegistry drivers = ScenarioTrainDriverRegistry.get(level);
        for (UUID consist : drivers.consistIds()) {
            ScenarioTrainDriverRegistry.DriverState driver = drivers.state(consist);
            if (driver.manualScheduleActive()) {
                ScenarioTrainAiController.stop(level, consist, true);
                drivers.setManualScheduleActive(consist, false);
            } else if (driver.enabled()) {
                ScenarioTrainAiController.stop(level, consist, resetEnabled);
            } else {
                ScenarioTrainAiController.stop(level, consist, true);
            }
        }

        restoreAi(level);
    }

    public static void saveStartSeatPosition(ServerLevel level) {
        ScenarioWorldState state = ScenarioWorldState.get(level);
        UUID consist = state.playerConsistId();
        if (consist == null) {
            return;
        }

        TrainEntity train = TrainConsistManager.getLead(level, consist);
        if (train == null) {
            train = findTrain(level, consist);
        }

        if (train == null) {
            return;
        }

        TrainSeatEntity seat = driverSeat(train);
        if (seat != null) {
            state.setStartSeatPosition(seat.position());
        }
    }

    static void arrive(ServerLevel level, UUID consist, TrainEntity train, ActiveRoute route, StopPlan stop) {
        if (!stop.isPlatform()) {
            return;
        }

        ScenarioWorldState state = ScenarioWorldState.get(level);
        if (!state.scenarioWorld() || !state.enabled() || state.editMode() || !consist.equals(state.playerConsistId())) {
            return;
        }

        PlatformMarker platform = ScenarioTrainAiRuntime.platformMarkerById(level, stop.markerId);
        String fallback = platform != null ? platform.displayName() : "#" + stop.markerId;
        String station = stationName(level, stop.markerId, fallback);
        long scheduled = scheduledArrival(train, route);
        long actual = ScenarioWorldState.nowMillis(level);
        long delay = scheduled > 0L ? Math.max(0L, actual - scheduled) : 0L;
        long early = scheduled > 0L ? Math.max(0L, scheduled - actual) : 0L;
        double error = stopError(train, route, stop);

        RunStats stats = runs.computeIfAbsent(level.dimension(), key -> new RunStats());
        if (!stats.arrivalKeys.add(stopKey(route, stop))) {
            return;
        }

        stats.arrivals.add(new ScenarioCompletePayload.StopResult(station, scheduled, actual, delay, early, error));
    }

    static void leaveEarly(ServerLevel level, UUID consist, ActiveRoute route, StopPlan stop, long ticksEarly) {
        if (!stop.isPlatform() || ticksEarly <= earlyDepartGraceTicks) {
            return;
        }

        ScenarioWorldState state = ScenarioWorldState.get(level);
        if (!state.scenarioWorld() || !state.enabled() || state.editMode() || !consist.equals(state.playerConsistId())) {
            return;
        }

        RunStats stats = runs.computeIfAbsent(level.dimension(), key -> new RunStats());
        if (!stats.departKeys.add(stopKey(route, stop))) {
            return;
        }

        int penalty = (int) Math.ceil((ticksEarly - earlyDepartGraceTicks) / 20.0 * 2.0);
        stats.earlyPenalty += Math.min(earlyDepartPenaltyCap, Math.max(0, penalty));
    }

    private static String stopKey(ActiveRoute route, StopPlan stop) {
        return route.scheduledTaskStartTimeMillis + ":" + route.scheduledTaskEntryIndex + ":" + route.globalTargetIndex + ":" + stop.markerId;
    }

    private static long scheduledArrival(TrainEntity train, ActiveRoute route) {
        if (route.scheduledTaskStartTimeMillis <= 0L) {
            return -1L;
        }

        long legTicks = ScenarioTrainScheduling.fullLegRunTicks(route.totalLength, ScenarioTrainScheduling.scheduledCruiseKmh(train));
        if (legTicks < 0L) {
            return -1L;
        }

        return route.scheduledTaskStartTimeMillis + (route.plannedElapsedBeforeTargetTicks + legTicks) * 50L;
    }

    private static double stopError(TrainEntity train, ActiveRoute route, StopPlan stop) {
        double anchorError = Math.abs(route.lastProgress - stop.progress);
        double leadEndProgress = route.lastProgress + ScenarioTrainAiRuntime.leadEndOffset(train, route.useRearAnchor);
        double leadEndError = Math.abs(leadEndProgress - stop.progress);
        return Math.min(anchorError, leadEndError);
    }

    private static String stationName(ServerLevel level, int platformId, String fallback) {
        for (ScenarioNetworkRegistry.StationDefinition station : ScenarioNetworkRegistry.get(level).stations()) {
            if (station.platformMarkerIds().contains(platformId)) {
                return station.displayName();
            }
        }

        return fallback.isBlank() ? "#" + platformId : fallback;
    }

    private static void restoreAi(ServerLevel level) {
        if (suppressed.isEmpty()) {
            return;
        }

        ScenarioTrainDriverRegistry drivers = ScenarioTrainDriverRegistry.get(level);
        Iterator<UUID> iterator = suppressed.iterator();
        while (iterator.hasNext()) {
            UUID consist = iterator.next();
            drivers.setEnabled(consist, true);
            iterator.remove();
        }
    }

    private static void tickPlayer(ServerLevel level, ScenarioWorldState state) {
        UUID consist = state.playerConsistId();
        if (consist == null) {
            return;
        }

        ScenarioTrainDriverRegistry drivers = ScenarioTrainDriverRegistry.get(level);
        drivers.setLoopRoute(consist, false);

        ScenarioTrainDriverRegistry.DriverState driver = drivers.state(consist);
        if (!driver.manualScheduleActive()) {
            if (started.contains(consist) && !driver.running() && !ScenarioTrainAiController.isRunning(level, consist)) {
                finish(level);
                return;
            }

            if (driver.enabled()) {
                suppressed.add(consist);
            }

            if (ScenarioTrainDriverController.startSchedule(level, consist)) {
                started.add(consist);
            }
        } else if (driver.running() || ScenarioTrainAiController.isRunning(level, consist)) {
            started.add(consist);
        }

        driver = drivers.state(consist);
        if (returnToDepotTarget(level, consist, driver)) {
            finish(level);
            return;
        }

        if (started.contains(consist) && !driver.manualScheduleActive() && !driver.running() && !ScenarioTrainAiController.isRunning(level, consist)) {
            finish(level);
            return;
        }

        if (started.contains(consist)) {
            tickScore(level, consist);
        }

        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator()) {
                teleportToStartSeat(state, player);
                seat(level, player, consist);
            }
        }
    }

    private static void teleportToStartSeat(ScenarioWorldState state, ServerPlayer player) {
        Vec3 pos = state.startSeatPosition();
        if (pos == null || !startTeleported.add(player.getUUID())) {
            return;
        }

        player.teleportTo(player.serverLevel(), pos.x, pos.y, pos.z, player.getYRot(), player.getXRot());
    }

    private static void tickScore(ServerLevel level, UUID consist) {
        TrainEntity train = TrainConsistManager.getLead(level, consist);
        if (train == null) {
            train = findTrain(level, consist);
        }
        if (train == null) {
            return;
        }

        RunStats stats = runs.computeIfAbsent(level.dimension(), key -> new RunStats());
        double speed = Math.abs(train.getSpeed());
        if (!Double.isFinite(speed)) {
            return;
        }

        double speedKmh = speed * 72.0;
        stats.distance += speed;
        int speedLimitKmh = train.ats().getCurrentSpeedLimit();
        if (speedLimitKmh > 0 && speedKmh > speedLimitKmh + overspeedGraceKmh) {
            stats.overspeedPenalty += (speedKmh - speedLimitKmh - overspeedGraceKmh) * overspeedPenalty;
        }

        boolean emergencyBrake = train.safety().isEmergencyBrakeActive() || train.control().getThrottleNotch() <= train.getEmergencyBrakeNotch();
        if (emergencyBrake && !stats.emergencyBrake) {
            stats.emergencyBrakeEvents++;
        }

        stats.emergencyBrake = emergencyBrake;
    }

    private static boolean returnToDepotTarget(ServerLevel level, UUID consist, ScenarioTrainDriverRegistry.DriverState driver) {
        ActiveRoute route = ScenarioTrainAiRuntime.routes(level).get(consist);
        ScenarioTrainDriverRegistry.DriverRuntime runtime = driver.runtime();
        int index = route != null ? route.globalTargetIndex : (runtime != null ? runtime.globalTargetIndex() : -1);
        if (index < 0) {
            return false;
        }

        List<ScenarioAssignedTrainTargets.AssignedTarget> targets = ScenarioTrainAiRuntime.enabledRouteTargets(level, consist);
        if (index >= targets.size()) {
            return false;
        }

        ScenarioAssignedTrainTargets.AssignedTarget target = targets.get(index);
        List<ScenarioTrainRouteRegistry.TaskEntry> tasks = ScenarioTrainRouteRegistry.get(level).taskEntries(consist);
        int taskIndex = target.taskEntryIndex();
        if (taskIndex < 0 || taskIndex != tasks.size() - 1) {
            return false;
        }

        return tasks.get(taskIndex).type() == ScenarioTrainRouteRegistry.TaskType.RETURN_TO_DEPOT;
    }

    private static void finish(ServerLevel level) {
        ScenarioWorldState state = ScenarioWorldState.get(level);
        if (!state.enabled() || state.editMode()) {
            return;
        }

        completed.add(level.dimension());
        stopDrivers(level, false);
        started.clear();
        ScenarioCompletePayload payload = result(level);
        runs.remove(level.dimension());
        for (ServerPlayer player : level.players()) {
            player.stopRiding();
            Services.PLATFORM.sendToPlayer(player, payload);
        }
    }

    private static ScenarioCompletePayload result(ServerLevel level) {
        RunStats stats = runs.get(level.dimension());
        if (stats == null) {
            return new ScenarioCompletePayload(startScore, 0.0, -1L, -1L, 0, 0, List.of());
        }
        if (stats.arrivals.isEmpty()) {
            int penalty = runPenalty(stats);
            int score = Math.max(0, startScore - penalty);
            return new ScenarioCompletePayload(score, stats.distance, -1L, -1L, 0, penalty, List.of());
        }

        long totalDelay = 0L;
        long worstDelay = 0L;
        int stopPenalty = 0;
        int bonus = 0;
        List<ScenarioCompletePayload.StopResult> stops = new ArrayList<>(stats.arrivals.size());
        for (ScenarioCompletePayload.StopResult stop : stats.arrivals) {
            totalDelay += stop.delayMillis();
            worstDelay = Math.max(worstDelay, stop.delayMillis());
            stopPenalty += Math.max(0, (int) Math.ceil((stop.delayMillis() - delayGraceMillis) / 1000.0));
            stopPenalty += stopErrorPenalty(stop.stopError());
            bonus += earlyBonus(stop.earlyMillis());
            stops.add(stop);
        }

        long averageDelay = Math.round((double) totalDelay / stats.arrivals.size());
        int penalty = stopPenalty + runPenalty(stats);
        int score = Math.max(0, startScore + bonus - penalty);
        return new ScenarioCompletePayload(
                score,
                stats.distance,
                averageDelay,
                worstDelay,
                bonus,
                penalty,
                stops
        );
    }

    private static int runPenalty(RunStats stats) {
        return stats.earlyPenalty + (int) Math.ceil(stats.overspeedPenalty) + stats.emergencyBrakeEvents * emergencyBrakePenalty;
    }

    private static int earlyBonus(long earlyMillis) {
        if (earlyMillis <= earlyGraceMillis) {
            return 0;
        }

        return Math.min(earlyBonusCap, (int) Math.floor((earlyMillis - earlyGraceMillis) / 10_000.0));
    }

    private static int stopErrorPenalty(double stopError) {
        if (!Double.isFinite(stopError) || stopError <= stopGraceMeters) {
            return 0;
        }

        int penalty = (int) Math.ceil((stopError - stopGraceMeters) * stopPenaltyPerMeter);
        return Math.min(stopPenaltyCap, penalty);
    }

    private static void playModeRules(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            playerStates.computeIfAbsent(player.getUUID(), key -> new PlayerState(
                    player.gameMode.getGameModeForPlayer(),
                    player.isInvulnerable(),
                    player.getAbilities().invulnerable,
                    player.getInventory().save(new ListTag()),
                    player.getInventory().selected
            ));

            if (!player.getInventory().isEmpty()) {
                player.getInventory().clearContent();
                syncInventory(player);
            }

            if (player.gameMode.getGameModeForPlayer() != GameType.ADVENTURE) {
                player.setGameMode(GameType.ADVENTURE);
            }

            if (!player.isInvulnerable()) {
                player.setInvulnerable(true);
            }

            if (!player.getAbilities().invulnerable) {
                player.getAbilities().invulnerable = true;
                player.onUpdateAbilities();
            }
        }
    }

    private static void restoreRules(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            PlayerState state = playerStates.remove(player.getUUID());
            if (state == null) {
                continue;
            }

            if (player.gameMode.getGameModeForPlayer() != state.gameMode()) {
                player.setGameMode(state.gameMode());
            }

            player.setInvulnerable(state.entityInvuln());
            if (player.getAbilities().invulnerable != state.abilityInvuln()) {
                player.getAbilities().invulnerable = state.abilityInvuln();
                player.onUpdateAbilities();
            }

            player.getInventory().clearContent();
            player.getInventory().load(state.inventory());
            player.getInventory().selected = state.selectedSlot();
            syncInventory(player);
        }
    }

    private static void syncInventory(ServerPlayer player) {
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        player.containerMenu.broadcastChanges();
    }

    private static void seat(ServerLevel level, ServerPlayer player, UUID consist) {
        if (player.getVehicle() instanceof TrainSeatEntity seat && seat.getSeatType().isDriver()) {
            TrainEntity train = seat.getTrain();
            if (train != null && consist.equals(TrainConsistManager.getConsistId(train))) {
                return;
            }
        }

        if (player.getVehicle() != null) {
            player.stopRiding();
        }

        TrainEntity train = TrainConsistManager.getLead(level, consist);
        if (train == null) {
            train = findTrain(level, consist);
        }

        if (train == null) {
            return;
        }

        TrainSeatEntity seat = driverSeat(train);

        if (seat == null) {
            train.seats().scheduleSpawn();
            return;
        }

        player.startRiding(seat, true);
    }

    private static TrainSeatEntity driverSeat(TrainEntity train) {
        TrainSeatEntity seat = train.seats().findDriverSeat(TrainSeatFacing.FRONT);
        return seat != null ? seat : train.seats().findDriverSeat(TrainSeatFacing.BACK);
    }

    private static TrainEntity findTrain(ServerLevel level, UUID consist) {
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof TrainEntity train && consist.equals(TrainConsistManager.getConsistId(train))) {
                return train;
            }
        }

        return null;
    }

    private record PlayerState(GameType gameMode, boolean entityInvuln, boolean abilityInvuln, ListTag inventory, int selectedSlot) {
    }

    private static final class RunStats {
        private final Set<String> arrivalKeys = new HashSet<>();
        private final Set<String> departKeys = new HashSet<>();
        private final List<ScenarioCompletePayload.StopResult> arrivals = new ArrayList<>();
        private double distance;
        private int earlyPenalty;
        private double overspeedPenalty;
        private int emergencyBrakeEvents;
        private boolean emergencyBrake;
    }
}
